package com.vax.bootstrap;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.Objects;

public final class ModUpdater {
	public enum Status {
		NOT_CONFIGURED,
		SKIPPED_RECENT,
		UPDATES_DISABLED,
		UP_TO_DATE,
		INSTALLED_NEW,
		UPDATED_IN_PLACE,
		STAGED_PENDING,
		FAILED_USING_EXISTING,
		FAILED_NO_EXISTING
	}

	public record UpdateResult(
			Status status,
			boolean targetChanged,
			String modId,
			String version,
			Path targetJar,
			Path pendingJar,
			String message
	) {
	}

	private ModUpdater() {
	}

	public static UpdateResult synchronize(Path gameDir) {
		return synchronize(gameDir, new GithubRemoteModSource(), Clock.systemUTC(), false);
	}

	static UpdateResult synchronize(Path gameDir, RemoteModSource source, Clock clock, boolean ignoreRecentWindow) {
		Objects.requireNonNull(gameDir, "gameDir");
		Objects.requireNonNull(source, "source");
		Objects.requireNonNull(clock, "clock");

		long now = clock.millis();
		LoaderConfig config = LoaderConfig.load(gameDir);
		Path modsDir = GameDirs.modsDir(gameDir);
		Path targetJar = modsDir.resolve(LoaderConfig.REMOTE_JAR);
		Path pendingDir = config.configDir().resolve("pending");
		Path pendingJar = pendingDir.resolve(LoaderConfig.REMOTE_JAR);
		Path stagingDir = config.configDir().resolve("staging");

		boolean appliedPending = applyPendingIfPossible(config, targetJar, pendingJar, now);
		String existingModId = resolveExistingModId(config, targetJar);

		if (config.repository().isBlank()) {
			return new UpdateResult(
					Status.NOT_CONFIGURED,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					"Kein GitHub-Repository in " + config.file() + " eingetragen."
			);
		}

		boolean targetExists = Files.isRegularFile(targetJar);
		if (!ignoreRecentWindow && config.checkedRecently(now) && targetExists) {
			return new UpdateResult(
					appliedPending ? Status.UPDATED_IN_PLACE : Status.SKIPPED_RECENT,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					"Update-Check erst kürzlich durchgeführt."
			);
		}

		if (!config.updatesEnabled()) {
			return new UpdateResult(
					appliedPending ? Status.UPDATED_IN_PLACE : Status.UPDATES_DISABLED,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					"Automatische Updates sind deaktiviert."
			);
		}

		RemoteMod remote;
		try {
			remote = source.fetch(config);
		} catch (Exception exception) {
			Log.error("GitHub-Updateprüfung fehlgeschlagen; letzte lokale Version bleibt unverändert.", exception);
			Status status = appliedPending
					? Status.UPDATED_IN_PLACE
					: (targetExists && !existingModId.isBlank() ? Status.FAILED_USING_EXISTING : Status.FAILED_NO_EXISTING);
			return new UpdateResult(
					status,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()
			);
		}

		String localSha = "";
		if (targetExists) {
			try {
				localSha = Sha256.ofFile(targetJar);
			} catch (IOException exception) {
				Log.warn("Lokale JAR konnte nicht gelesen werden: " + exception.getMessage());
			}
		}

		boolean sameRepo = config.repository().equalsIgnoreCase(config.installedRepository());
		VersionComparator.Relation relation = sameRepo && !config.installedVersion().isBlank()
				? VersionComparator.compare(remote.version(), config.installedVersion())
				: VersionComparator.Relation.NEWER;

		boolean alreadyCurrent = targetExists
				&& !existingModId.isBlank()
				&& sameRepo
				&& localSha.equals(remote.sha256())
				&& (relation == VersionComparator.Relation.SAME
						|| (relation == VersionComparator.Relation.OLDER && config.releaseTag().isBlank()));

		if (alreadyCurrent) {
			config.rememberCheck(now);
			saveQuietly(config);
			return new UpdateResult(
					appliedPending ? Status.UPDATED_IN_PLACE : Status.UP_TO_DATE,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					"Externe Mod ist aktuell (" + config.installedVersion() + ")."
			);
		}

		if (relation == VersionComparator.Relation.OLDER && config.releaseTag().isBlank() && targetExists && !existingModId.isBlank()) {
			config.rememberCheck(now);
			saveQuietly(config);
			Log.info("Installierte Version " + config.installedVersion() + " ist neuer als Release " + remote.version() + "; kein Downgrade.");
			return new UpdateResult(
					appliedPending ? Status.UPDATED_IN_PLACE : Status.UP_TO_DATE,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					"Installierte Version ist neuer als das neueste Release."
			);
		}

		if (Files.isRegularFile(pendingJar) && remote.sha256().equals(config.pendingSha256())) {
			try {
				String pendingSha = Sha256.ofFile(pendingJar);
				if (pendingSha.equals(remote.sha256())) {
					String pendingModId = FabricModFiles.modId(pendingJar);
					return installVerifiedJar(pendingJar, targetJar, pendingJar, config, remote, pendingModId, now, targetExists);
				}
			} catch (IOException exception) {
				Log.warn("Vorgemerkte JAR wird neu geladen: " + exception.getMessage());
			}
		}

		Path stagedJar = stagingDir.resolve(LoaderConfig.REMOTE_JAR + ".download");
		try {
			Files.createDirectories(stagingDir);
			Files.deleteIfExists(stagedJar);
			Log.info("Lade " + remote.assetName() + " (" + remote.version() + ") aus " + config.repository() + " ...");
			source.download(remote, config, stagedJar);
			String actualSha = Sha256.ofFile(stagedJar);
			if (!actualSha.equals(remote.sha256())) {
				throw new IOException("SHA-256-Prüfsumme stimmt nicht überein (erwartet " + remote.sha256() + ", erhalten " + actualSha + ").");
			}
			String modId = FabricModFiles.modId(stagedJar);
			return installVerifiedJar(stagedJar, targetJar, pendingJar, config, remote, modId, now, targetExists);
		} catch (Exception exception) {
			Log.error("Download oder Verifizierung fehlgeschlagen; letzte lokale Version bleibt erhalten.", exception);
			Status status = appliedPending
					? Status.UPDATED_IN_PLACE
					: (targetExists && !existingModId.isBlank() ? Status.FAILED_USING_EXISTING : Status.FAILED_NO_EXISTING);
			return new UpdateResult(
					status,
					appliedPending,
					existingModId,
					config.installedVersion(),
					targetJar,
					pendingJar,
					exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()
			);
		} finally {
			try {
				Files.deleteIfExists(stagedJar);
			} catch (IOException ignored) {
			}
		}
	}

	static boolean applyPendingOnly(Path gameDir) {
		LoaderConfig config = LoaderConfig.load(gameDir);
		Path targetJar = GameDirs.modsDir(gameDir).resolve(LoaderConfig.REMOTE_JAR);
		Path pendingJar = config.configDir().resolve("pending").resolve(LoaderConfig.REMOTE_JAR);
		return applyPendingIfPossible(config, targetJar, pendingJar, System.currentTimeMillis());
	}

	private static UpdateResult installVerifiedJar(
			Path verifiedJar,
			Path targetJar,
			Path pendingJar,
			LoaderConfig config,
			RemoteMod remote,
			String modId,
			long now,
			boolean targetExisted
	) throws IOException {
		try {
			moveReplacing(verifiedJar, targetJar);
			if (!verifiedJar.equals(pendingJar)) {
				Files.deleteIfExists(pendingJar);
			}
			config.rememberInstall(remote.version(), remote.sha256(), config.repository(), modId, now);
			config.save();
			Status status = targetExisted ? Status.UPDATED_IN_PLACE : Status.INSTALLED_NEW;
			Log.info("Externe Mod " + modId + " " + remote.version() + " erfolgreich installiert.");
			return new UpdateResult(
					status,
					true,
					modId,
					remote.version(),
					targetJar,
					pendingJar,
					"Installiert: " + modId + " " + remote.version()
			);
		} catch (IOException moveError) {
			if (!targetExisted) {
				throw moveError;
			}
			if (!verifiedJar.equals(pendingJar)) {
				moveReplacing(verifiedJar, pendingJar);
			}
			config.rememberPending(remote.version(), remote.sha256(), modId, now);
			config.save();
			Log.warn("Aktive Mod-JAR ist gesperrt; Update " + remote.version() + " wurde für die Übernahme nach Spielende vorgemerkt.");
			return new UpdateResult(
					Status.STAGED_PENDING,
					false,
					modId,
					remote.version(),
					targetJar,
					pendingJar,
					"Update " + remote.version() + " vorgemerkt (Datei aktuell gesperrt)."
			);
		}
	}

	private static boolean applyPendingIfPossible(LoaderConfig config, Path targetJar, Path pendingJar, long now) {
		if (!Files.isRegularFile(pendingJar) || config.pendingSha256().isBlank()) {
			return false;
		}
		try {
			String sha = Sha256.ofFile(pendingJar);
			if (!sha.equals(config.pendingSha256())) {
				Log.warn("Vorgemerkte JAR hat eine ungültige Prüfsumme und wird entfernt.");
				Files.deleteIfExists(pendingJar);
				config.clearPending();
				saveQuietly(config);
				return false;
			}
			String modId = FabricModFiles.modId(pendingJar);
			moveReplacing(pendingJar, targetJar);
			String version = config.pendingVersion().isBlank() ? config.installedVersion() : config.pendingVersion();
			config.rememberInstall(version, sha, config.repository(), modId, now);
			config.save();
			Log.info("Vorgemerktes Update " + modId + " " + version + " übernommen.");
			return true;
		} catch (IOException exception) {
			Log.warn("Vorgemerkte JAR konnte noch nicht verschoben werden: " + exception.getMessage());
			return false;
		}
	}

	private static String resolveExistingModId(LoaderConfig config, Path targetJar) {
		if (!Files.isRegularFile(targetJar)) {
			return "";
		}
		if (!config.installedModId().isBlank()) {
			return config.installedModId();
		}
		try {
			return FabricModFiles.modId(targetJar);
		} catch (IOException exception) {
			Log.warn("Vorhandene lokale JAR ist ungültig: " + exception.getMessage());
			return "";
		}
	}

	private static void moveReplacing(Path source, Path target) throws IOException {
		Files.createDirectories(target.getParent());
		try {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ignored) {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void saveQuietly(LoaderConfig config) {
		try {
			config.save();
		} catch (IOException exception) {
			Log.warn("Konfiguration konnte nicht gespeichert werden: " + exception.getMessage());
		}
	}
}
