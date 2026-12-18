package com.vax.bootstrap;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class ModUpdater {
	public enum Status {
		SKIPPED_RECENT,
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

	public static UpdateResult synchronize(Path gameDir, RuntimeEnvironment env) {
		return synchronize(gameDir, new GithubRemoteModSource(), env, Clock.systemUTC(), false);
	}

	static UpdateResult synchronize(
			Path gameDir,
			RemoteModSource source,
			RuntimeEnvironment env,
			Clock clock,
			boolean ignoreRecentWindow
	) {
		Objects.requireNonNull(gameDir, "gameDir");
		Objects.requireNonNull(source, "source");
		Objects.requireNonNull(env, "env");
		Objects.requireNonNull(clock, "clock");

		long now = clock.millis();
		LoaderConfig config = LoaderConfig.load(gameDir);
		Path modsDir = GameDirs.modsDir(gameDir);
		Path pendingDir = config.configDir().resolve("pending");
		Path stagingDir = config.configDir().resolve("staging");
		Path backupDir = config.configDir().resolve("backup");

		cleanupLegacyRemoteJar(modsDir);

		boolean appliedPending = applyPendingIfPossible(config, modsDir, pendingDir, backupDir, env);
		ActiveJar active = resolveActiveJar(modsDir, config);
		boolean restoredBackup = false;
		if (active == null) {
			active = restoreBackupIfPossible(config, modsDir, backupDir, env);
			restoredBackup = active != null;
		}
		boolean localChanged = appliedPending || restoredBackup;

		if (!ignoreRecentWindow && config.checkedRecently(now) && active != null) {
			return new UpdateResult(
					localChanged ? Status.UPDATED_IN_PLACE : Status.SKIPPED_RECENT,
					localChanged,
					VeylorSkySpec.MOD_ID,
					active.meta().version(),
					active.path(),
					pendingPath(pendingDir, config.pendingFileName()),
					"Update-Check erst kürzlich durchgeführt."
			);
		}

		RemoteMod remote;
		try {
			remote = source.fetch(config);
		} catch (Exception exception) {
			Log.error("GitHub-Updateprüfung für VeylorSky fehlgeschlagen; letzte lokale Version bleibt erhalten.", exception);
			Status status = appliedPending
					? Status.UPDATED_IN_PLACE
					: (active != null ? Status.FAILED_USING_EXISTING : Status.FAILED_NO_EXISTING);
			return new UpdateResult(
					status,
					localChanged,
					VeylorSkySpec.MOD_ID,
					active != null ? active.meta().version() : "",
					active != null ? active.path() : modsDir.resolve(VeylorSkySpec.ASSET_PREFIX + "latest.jar"),
					pendingPath(pendingDir, config.pendingFileName()),
					errorMessage(exception)
			);
		}

		if (active != null) {
			VersionComparator.Relation relation = VersionComparator.compare(remote.version(), active.meta().version());
			boolean sameFile = active.path().getFileName().toString().equals(remote.assetName());
			boolean sameSha = active.sha256().equals(remote.sha256());

			if (relation == VersionComparator.Relation.SAME && sameSha && sameFile) {
				config.rememberInstall(active.meta().version(), active.sha256(), active.path().getFileName().toString(), now);
				saveQuietly(config);
				return new UpdateResult(
						appliedPending ? Status.UPDATED_IN_PLACE : Status.UP_TO_DATE,
						appliedPending,
						VeylorSkySpec.MOD_ID,
						active.meta().version(),
						active.path(),
						pendingPath(pendingDir, config.pendingFileName()),
						"VeylorSky ist aktuell (" + active.meta().version() + ")."
				);
			}

			if (relation == VersionComparator.Relation.OLDER) {
				config.rememberCheck(now);
				saveQuietly(config);
				Log.info("Installierte VeylorSky-Version " + active.meta().version()
						+ " ist neuer als Release " + remote.version() + "; kein Downgrade.");
				return new UpdateResult(
						appliedPending ? Status.UPDATED_IN_PLACE : Status.UP_TO_DATE,
						appliedPending,
						VeylorSkySpec.MOD_ID,
						active.meta().version(),
						active.path(),
						pendingPath(pendingDir, config.pendingFileName()),
						"Lokale Version ist neuer als das neueste Release."
				);
			}
		}

		if (!config.pendingFileName().isBlank() && remote.sha256().equals(config.pendingSha256())) {
			Path pendingFile = pendingDir.resolve(config.pendingFileName());
			if (Files.isRegularFile(pendingFile)) {
				try {
					String sha = Sha256.ofFile(pendingFile);
					if (sha.equals(remote.sha256())) {
						FabricModFiles.ModMetadata pendingMeta = FabricModFiles.inspectVeylorSky(pendingFile);
						CompatibilityChecker.verify(pendingMeta, env);
						return installVerifiedJar(pendingFile, modsDir, pendingDir, backupDir, active, config, remote, pendingMeta, now);
					}
				} catch (Exception exception) {
					Log.warn("Vorgemerkte VeylorSky-JAR wird verworfen und neu geladen: " + errorMessage(exception));
					deleteQuietly(pendingFile);
					config.clearPending();
					saveQuietly(config);
				}
			}
		}

		Path stagedJar = stagingDir.resolve(remote.assetName() + ".download");
		try {
			Files.createDirectories(stagingDir);
			Files.deleteIfExists(stagedJar);
			Log.info("Lade " + remote.assetName() + " (" + remote.version() + ") aus " + VeylorSkySpec.REPOSITORY + " ...");
			source.download(remote, config, stagedJar);

			String actualSha = Sha256.ofFile(stagedJar);
			if (!actualSha.equals(remote.sha256())) {
				throw new IOException("SHA-256-Prüfsumme stimmt nicht überein (erwartet " + remote.sha256() + ", erhalten " + actualSha + ").");
			}

			FabricModFiles.ModMetadata meta = FabricModFiles.inspectVeylorSky(stagedJar);
			CompatibilityChecker.verify(meta, env);

			return installVerifiedJar(stagedJar, modsDir, pendingDir, backupDir, active, config, remote, meta, now);
		} catch (Exception exception) {
			Log.error("Download, SHA-256-Prüfung oder Kompatibilitätsprüfung fehlgeschlagen; letzte funktionierende Version bleibt erhalten.", exception);
			Status status = appliedPending
					? Status.UPDATED_IN_PLACE
					: (active != null ? Status.FAILED_USING_EXISTING : Status.FAILED_NO_EXISTING);
			return new UpdateResult(
					status,
					appliedPending,
					VeylorSkySpec.MOD_ID,
					active != null ? active.meta().version() : "",
					active != null ? active.path() : modsDir.resolve(remote.assetName()),
					pendingPath(pendingDir, config.pendingFileName()),
					errorMessage(exception)
			);
		} finally {
			deleteQuietly(stagedJar);
		}
	}

	static boolean applyPendingOnly(Path gameDir, RuntimeEnvironment env) {
		LoaderConfig config = LoaderConfig.load(gameDir);
		Path modsDir = GameDirs.modsDir(gameDir);
		Path pendingDir = config.configDir().resolve("pending");
		Path backupDir = config.configDir().resolve("backup");
		return applyPendingIfPossible(config, modsDir, pendingDir, backupDir, env);
	}

	private static UpdateResult installVerifiedJar(
			Path verifiedJar,
			Path modsDir,
			Path pendingDir,
			Path backupDir,
			ActiveJar active,
			LoaderConfig config,
			RemoteMod remote,
			FabricModFiles.ModMetadata meta,
			long now
	) throws IOException {
		Files.createDirectories(modsDir);
		Path targetJar = modsDir.resolve(remote.assetName());
		Path pendingJar = pendingDir.resolve(remote.assetName());

		if (active != null) {
			createBackup(active, backupDir, config);
		}

		try {
			if (active != null && !active.path().equals(targetJar)) {
				Files.deleteIfExists(active.path());
			}
			moveReplacing(verifiedJar, targetJar);
			if (!verifiedJar.equals(pendingJar)) {
				Files.deleteIfExists(pendingJar);
			}
			cleanupOtherVeylorJars(modsDir, targetJar);
			config.rememberInstall(remote.version(), remote.sha256(), remote.assetName(), now);
			config.save();

			Status status = active != null ? Status.UPDATED_IN_PLACE : Status.INSTALLED_NEW;
			Log.info("VeylorSky " + meta.version() + " (" + remote.assetName() + ") erfolgreich installiert.");
			return new UpdateResult(
					status,
					true,
					VeylorSkySpec.MOD_ID,
					remote.version(),
					targetJar,
					pendingJar,
					"Installiert: " + VeylorSkySpec.MOD_ID + " " + remote.version()
			);
		} catch (IOException lockError) {
			if (active == null) {
				throw lockError;
			}
			if (!verifiedJar.equals(pendingJar)) {
				moveReplacing(verifiedJar, pendingJar);
			}
			config.rememberPending(remote.version(), remote.sha256(), remote.assetName(), now);
			config.save();
			Log.warn("Aktive VeylorSky-JAR ist gesperrt; Update " + remote.version()
					+ " wurde zur Übernahme nach Spielende vorgemerkt.");
			return new UpdateResult(
					Status.STAGED_PENDING,
					false,
					VeylorSkySpec.MOD_ID,
					remote.version(),
					active.path(),
					pendingJar,
					"Update " + remote.version() + " vorgemerkt (aktive JAR aktuell gesperrt)."
			);
		}
	}

	private static boolean applyPendingIfPossible(
			LoaderConfig config,
			Path modsDir,
			Path pendingDir,
			Path backupDir,
			RuntimeEnvironment env
	) {
		if (config.pendingFileName().isBlank() || config.pendingSha256().isBlank()) {
			return false;
		}
		Path pendingJar = pendingDir.resolve(config.pendingFileName());
		if (!Files.isRegularFile(pendingJar)) {
			config.clearPending();
			saveQuietly(config);
			return false;
		}
		try {
			String sha = Sha256.ofFile(pendingJar);
			if (!sha.equals(config.pendingSha256())) {
				Log.warn("Vorgemerkte VeylorSky-JAR hat eine ungültige Prüfsumme und wird entfernt.");
				Files.deleteIfExists(pendingJar);
				config.clearPending();
				saveQuietly(config);
				return false;
			}
			FabricModFiles.ModMetadata meta = FabricModFiles.inspectVeylorSky(pendingJar);
			CompatibilityChecker.verify(meta, env);

			ActiveJar active = resolveActiveJar(modsDir, config);
			if (active != null) {
				createBackup(active, backupDir, config);
			}
			Path targetJar = modsDir.resolve(config.pendingFileName());
			if (active != null && !active.path().equals(targetJar)) {
				Files.deleteIfExists(active.path());
			}
			moveReplacing(pendingJar, targetJar);
			cleanupOtherVeylorJars(modsDir, targetJar);

			String version = config.pendingVersion().isBlank() ? meta.version() : config.pendingVersion();
			config.rememberLocalInstall(version, sha, config.pendingFileName());
			config.save();
			Log.info("Vorgemerktes VeylorSky-Update " + version + " übernommen.");
			return true;
		} catch (Exception exception) {
			Log.warn("Vorgemerkte VeylorSky-JAR konnte noch nicht übernommen werden: " + errorMessage(exception));
			return false;
		}
	}

	private static ActiveJar restoreBackupIfPossible(
			LoaderConfig config,
			Path modsDir,
			Path backupDir,
			RuntimeEnvironment env
	) {
		if (config.backupFileName().isBlank() || config.backupSha256().isBlank()) {
			return null;
		}
		Path backupJar = backupDir.resolve(config.backupFileName());
		if (!Files.isRegularFile(backupJar)) {
			return null;
		}
		try {
			String sha = Sha256.ofFile(backupJar);
			if (!sha.equals(config.backupSha256())) {
				return null;
			}
			FabricModFiles.ModMetadata meta = FabricModFiles.inspectVeylorSky(backupJar);
			CompatibilityChecker.verify(meta, env);
			Files.createDirectories(modsDir);
			Path restored = modsDir.resolve(config.backupFileName());
			Files.copy(backupJar, restored, StandardCopyOption.REPLACE_EXISTING);
			config.rememberLocalInstall(meta.version(), sha, config.backupFileName());
			saveQuietly(config);
			Log.warn("Aktive VeylorSky-JAR fehlte; Backup-Version " + meta.version() + " wurde wiederhergestellt.");
			return new ActiveJar(restored, meta, sha);
		} catch (Exception exception) {
			Log.warn("Backup-Wiederherstellung fehlgeschlagen: " + errorMessage(exception));
			return null;
		}
	}

	private static void createBackup(ActiveJar active, Path backupDir, LoaderConfig config) throws IOException {
		Files.createDirectories(backupDir);
		String fileName = active.path().getFileName().toString();
		Path backupTarget = backupDir.resolve(fileName);
		Files.copy(active.path(), backupTarget, StandardCopyOption.REPLACE_EXISTING);
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(backupDir, "*.jar")) {
			for (Path file : stream) {
				if (!file.equals(backupTarget)) {
					deleteQuietly(file);
				}
			}
		}
		config.rememberBackup(active.meta().version(), active.sha256(), fileName);
	}

	private static ActiveJar resolveActiveJar(Path modsDir, LoaderConfig config) {
		if (!Files.isDirectory(modsDir)) {
			return null;
		}
		List<ActiveJar> found = new ArrayList<>();
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(modsDir, VeylorSkySpec.ASSET_PREFIX + "*.jar")) {
			for (Path jar : stream) {
				if (!Files.isRegularFile(jar)) {
					continue;
				}
				String name = jar.getFileName().toString();
				if (!VeylorSkySpec.isValidReleaseAssetName(name)) {
					if (VeylorSkySpec.isExcludedArtifact(name)) {
						deleteQuietly(jar);
					}
					continue;
				}
				try {
					String sha = Sha256.ofFile(jar);
					FabricModFiles.ModMetadata meta = FabricModFiles.inspectVeylorSky(jar);
					found.add(new ActiveJar(jar, meta, sha));
				} catch (Exception invalid) {
					Log.warn("Ungültige oder beschädigte lokale VeylorSky-JAR wird entfernt (" + name + "): " + errorMessage(invalid));
					deleteQuietly(jar);
				}
			}
		} catch (IOException exception) {
			Log.warn("Mods-Verzeichnis konnte nicht gescannt werden: " + exception.getMessage());
			return null;
		}

		if (found.isEmpty()) {
			return null;
		}
		found.sort(Comparator.comparing((ActiveJar jar) -> jar.meta().version(), (a, b) -> switch (VersionComparator.compare(a, b)) {
			case NEWER -> -1;
			case OLDER -> 1;
			case SAME -> 0;
		}));

		ActiveJar best = found.getFirst();
		for (int i = 1; i < found.size(); i++) {
			deleteQuietly(found.get(i).path());
		}
		return best;
	}

	private static void cleanupOtherVeylorJars(Path modsDir, Path keepJar) {
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(modsDir, VeylorSkySpec.ASSET_PREFIX + "*.jar")) {
			for (Path jar : stream) {
				if (!jar.equals(keepJar)) {
					deleteQuietly(jar);
				}
			}
		} catch (IOException ignored) {
		}
	}

	private static void cleanupLegacyRemoteJar(Path modsDir) {
		deleteQuietly(modsDir.resolve("vaxmaxrax-remote.jar"));
	}

	private static Path pendingPath(Path pendingDir, String pendingFileName) {
		String name = (pendingFileName == null || pendingFileName.isBlank())
				? VeylorSkySpec.ASSET_PREFIX + "pending.jar"
				: pendingFileName;
		return pendingDir.resolve(name);
	}

	private static void moveReplacing(Path source, Path target) throws IOException {
		Files.createDirectories(target.getParent());
		try {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException ignored) {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	private static void deleteQuietly(Path file) {
		if (file != null) {
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
			}
		}
	}

	private static void saveQuietly(LoaderConfig config) {
		try {
			config.save();
		} catch (IOException exception) {
			Log.warn("Zustandsdatei konnte nicht gespeichert werden: " + exception.getMessage());
		}
	}

	private static String errorMessage(Exception exception) {
		return exception.getMessage() == null || exception.getMessage().isBlank()
				? exception.getClass().getSimpleName()
				: exception.getMessage();
	}

	private record ActiveJar(Path path, FabricModFiles.ModMetadata meta, String sha256) {
	}
}
