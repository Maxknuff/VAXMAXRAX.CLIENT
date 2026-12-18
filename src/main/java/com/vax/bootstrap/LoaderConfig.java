package com.vax.bootstrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class LoaderConfig {
	static final long REPEAT_WINDOW_MS = 20_000L;

	private final Path file;
	private String installedVersion = "";
	private String installedSha256 = "";
	private String installedFileName = "";
	private String backupVersion = "";
	private String backupSha256 = "";
	private String backupFileName = "";
	private long lastCheckEpochMs;
	private String pendingVersion = "";
	private String pendingSha256 = "";
	private String pendingFileName = "";

	private LoaderConfig(Path file) {
		this.file = file;
	}

	public static LoaderConfig load(Path gameDir) {
		Path configDir = gameDir.resolve("config").resolve("vaxmaxraxclient");
		Path file = configDir.resolve("veylorsky-state.json");
		LoaderConfig config = new LoaderConfig(file);

		if (!Files.isRegularFile(file)) {
			try {
				config.save();
			} catch (IOException exception) {
				Log.warn("Zustandsdatei konnte nicht angelegt werden: " + exception.getMessage());
			}
			return config;
		}

		try {
			String text = Files.readString(file, StandardCharsets.UTF_8);
			Json.ObjectValue object = Json.parse(text).object();
			config.installedVersion = object.string("installedVersion").trim();
			config.installedSha256 = Sha256.normalize(object.string("installedSha256"));
			config.installedFileName = sanitizeFileName(object.string("installedFileName"));
			config.backupVersion = object.string("backupVersion").trim();
			config.backupSha256 = Sha256.normalize(object.string("backupSha256"));
			config.backupFileName = sanitizeFileName(object.string("backupFileName"));
			config.lastCheckEpochMs = object.number("lastCheckEpochMs", 0L);
			config.pendingVersion = object.string("pendingVersion").trim();
			config.pendingSha256 = Sha256.normalize(object.string("pendingSha256"));
			config.pendingFileName = sanitizeFileName(object.string("pendingFileName"));
		} catch (RuntimeException | IOException exception) {
			Log.error("Zustandsdatei ist beschädigt und wird nicht überschrieben.", exception);
		}
		return config;
	}

	public void save() throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, toJson(), StandardCharsets.UTF_8);
		try {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException exception) {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	public Path file() {
		return file;
	}

	public Path configDir() {
		return file.getParent();
	}

	public String repository() {
		return VeylorSkySpec.REPOSITORY;
	}

	public String modId() {
		return VeylorSkySpec.MOD_ID;
	}

	public String githubToken() {
		String fromEnv = System.getenv("VAXMAXRAX_GITHUB_TOKEN");
		return fromEnv == null ? "" : fromEnv.trim();
	}

	public String installedVersion() {
		return installedVersion;
	}

	public String installedSha256() {
		return installedSha256;
	}

	public String installedFileName() {
		return installedFileName;
	}

	public String backupVersion() {
		return backupVersion;
	}

	public String backupSha256() {
		return backupSha256;
	}

	public String backupFileName() {
		return backupFileName;
	}

	public long lastCheckEpochMs() {
		return lastCheckEpochMs;
	}

	public String pendingVersion() {
		return pendingVersion;
	}

	public String pendingSha256() {
		return pendingSha256;
	}

	public String pendingFileName() {
		return pendingFileName;
	}

	public boolean checkedRecently(long nowMillis) {
		return lastCheckEpochMs > 0 && nowMillis >= lastCheckEpochMs && nowMillis - lastCheckEpochMs < REPEAT_WINDOW_MS;
	}

	public void rememberInstall(String version, String sha256, String fileName, long nowMillis) {
		this.installedVersion = version;
		this.installedSha256 = sha256;
		this.installedFileName = sanitizeFileName(fileName);
		this.lastCheckEpochMs = nowMillis;
		clearPending();
	}

	public void rememberLocalInstall(String version, String sha256, String fileName) {
		this.installedVersion = version;
		this.installedSha256 = sha256;
		this.installedFileName = sanitizeFileName(fileName);
		clearPending();
	}

	public void rememberBackup(String version, String sha256, String fileName) {
		this.backupVersion = version == null ? "" : version.trim();
		this.backupSha256 = Sha256.normalize(sha256);
		this.backupFileName = sanitizeFileName(fileName);
	}

	public void rememberPending(String version, String sha256, String fileName, long nowMillis) {
		this.pendingVersion = version;
		this.pendingSha256 = sha256;
		this.pendingFileName = sanitizeFileName(fileName);
		this.lastCheckEpochMs = nowMillis;
	}

	public void rememberCheck(long nowMillis) {
		this.lastCheckEpochMs = nowMillis;
	}

	public void clearPending() {
		this.pendingVersion = "";
		this.pendingSha256 = "";
		this.pendingFileName = "";
	}

	private static String sanitizeFileName(String raw) {
		if (raw == null) {
			return "";
		}
		String trimmed = raw.trim();
		if (trimmed.indexOf('/') >= 0 || trimmed.indexOf('\\') >= 0) {
			return "";
		}
		return trimmed;
	}

	private String toJson() {
		StringBuilder out = new StringBuilder();
		out.append("{\n");
		field(out, "repository", VeylorSkySpec.REPOSITORY, true);
		field(out, "modId", VeylorSkySpec.MOD_ID, true);
		field(out, "installedVersion", installedVersion, true);
		field(out, "installedSha256", installedSha256, true);
		field(out, "installedFileName", installedFileName, true);
		field(out, "backupVersion", backupVersion, true);
		field(out, "backupSha256", backupSha256, true);
		field(out, "backupFileName", backupFileName, true);
		out.append("  \"lastCheckEpochMs\": ").append(lastCheckEpochMs).append(",\n");
		field(out, "pendingVersion", pendingVersion, true);
		field(out, "pendingSha256", pendingSha256, true);
		field(out, "pendingFileName", pendingFileName, false);
		out.append("}\n");
		return out.toString();
	}

	private static void field(StringBuilder out, String key, String value, boolean comma) {
		out.append("  \"").append(key).append("\": \"").append(Json.escape(value)).append('"');
		if (comma) {
			out.append(',');
		}
		out.append('\n');
	}
}
