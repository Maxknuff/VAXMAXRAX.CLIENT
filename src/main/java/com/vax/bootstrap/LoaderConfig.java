package com.vax.bootstrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class LoaderConfig {
	static final String REMOTE_JAR = "vaxmaxrax-remote.jar";
	static final String LOADER_JAR = "vaxmaxraxclient.jar";
	private static final long REPEAT_WINDOW_MS = 20_000L;

	private final Path file;
	private String repository = "";
	private String assetName = "";
	private String releaseTag = "";
	private boolean updatesEnabled = true;
	private String githubToken = "";
	private String installedVersion = "";
	private String installedSha256 = "";
	private String installedRepository = "";
	private String installedModId = "";
	private long lastCheckEpochMs;
	private String pendingVersion = "";
	private String pendingSha256 = "";
	private String pendingModId = "";

	private LoaderConfig(Path file) {
		this.file = file;
	}

	static LoaderConfig load(Path gameDir) {
		Path file = gameDir.resolve("config").resolve("vaxmaxraxclient").resolve("loader.json");
		LoaderConfig config = new LoaderConfig(file);
		if (!Files.isRegularFile(file)) {
			try {
				config.save();
			} catch (IOException exception) {
				Log.warn("Konfiguration konnte nicht angelegt werden: " + exception.getMessage());
			}
			return config;
		}

		try {
			String text = Files.readString(file, StandardCharsets.UTF_8);
			Json.ObjectValue object = Json.parse(text).object();
			config.repository = object.string("repository").trim();
			config.assetName = object.string("assetName").trim();
			config.releaseTag = object.string("releaseTag").trim();
			config.updatesEnabled = object.bool("updatesEnabled", true);
			config.githubToken = object.string("githubToken").trim();
			config.installedVersion = object.string("installedVersion").trim();
			config.installedSha256 = Sha256.normalize(object.string("installedSha256"));
			config.installedRepository = object.string("installedRepository").trim();
			config.installedModId = object.string("installedModId").trim();
			config.lastCheckEpochMs = object.number("lastCheckEpochMs", 0L);
			config.pendingVersion = object.string("pendingVersion").trim();
			config.pendingSha256 = Sha256.normalize(object.string("pendingSha256"));
			config.pendingModId = object.string("pendingModId").trim();
		} catch (RuntimeException | IOException exception) {
			Log.error("Konfiguration ist beschädigt und wird nicht überschrieben.", exception);
		}
		return config;
	}

	void save() throws IOException {
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temp, toJson(), StandardCharsets.UTF_8);
		try {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException exception) {
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	Path file() {
		return file;
	}

	Path configDir() {
		return file.getParent();
	}

	String repository() {
		return repository;
	}

	void repository(String repository) {
		this.repository = repository == null ? "" : repository.trim();
	}

	String assetName() {
		return assetName;
	}

	void assetName(String assetName) {
		this.assetName = assetName == null ? "" : assetName.trim();
	}

	String releaseTag() {
		return releaseTag;
	}

	void releaseTag(String releaseTag) {
		this.releaseTag = releaseTag == null ? "" : releaseTag.trim();
	}

	boolean updatesEnabled() {
		return updatesEnabled;
	}

	void updatesEnabled(boolean updatesEnabled) {
		this.updatesEnabled = updatesEnabled;
	}

	String githubToken() {
		String fromEnv = System.getenv("VAXMAXRAX_GITHUB_TOKEN");
		if (fromEnv != null && !fromEnv.isBlank()) {
			return fromEnv.trim();
		}
		return githubToken;
	}

	String installedVersion() {
		return installedVersion;
	}

	String installedSha256() {
		return installedSha256;
	}

	String installedRepository() {
		return installedRepository;
	}

	String installedModId() {
		return installedModId;
	}

	long lastCheckEpochMs() {
		return lastCheckEpochMs;
	}

	String pendingVersion() {
		return pendingVersion;
	}

	String pendingSha256() {
		return pendingSha256;
	}

	String pendingModId() {
		return pendingModId;
	}

	boolean checkedRecently(long nowMillis) {
		return lastCheckEpochMs > 0 && nowMillis >= lastCheckEpochMs && nowMillis - lastCheckEpochMs < REPEAT_WINDOW_MS;
	}

	void rememberInstall(String version, String sha256, String repository, String modId, long nowMillis) {
		this.installedVersion = version;
		this.installedSha256 = sha256;
		this.installedRepository = repository;
		this.installedModId = modId;
		this.lastCheckEpochMs = nowMillis;
		this.pendingVersion = "";
		this.pendingSha256 = "";
		this.pendingModId = "";
	}

	void rememberPending(String version, String sha256, String modId, long nowMillis) {
		this.pendingVersion = version;
		this.pendingSha256 = sha256;
		this.pendingModId = modId;
		this.lastCheckEpochMs = nowMillis;
	}

	void rememberCheck(long nowMillis) {
		this.lastCheckEpochMs = nowMillis;
	}

	void clearPending() {
		this.pendingVersion = "";
		this.pendingSha256 = "";
		this.pendingModId = "";
	}

	private String toJson() {
		StringBuilder out = new StringBuilder();
		out.append("{\n");
		field(out, "repository", repository, true);
		field(out, "assetName", assetName, true);
		field(out, "releaseTag", releaseTag, true);
		out.append("  \"updatesEnabled\": ").append(updatesEnabled).append(",\n");
		if (!githubToken.isEmpty()) {
			field(out, "githubToken", githubToken, true);
		}
		field(out, "installedVersion", installedVersion, true);
		field(out, "installedSha256", installedSha256, true);
		field(out, "installedRepository", installedRepository, true);
		field(out, "installedModId", installedModId, true);
		out.append("  \"lastCheckEpochMs\": ").append(lastCheckEpochMs).append(",\n");
		field(out, "pendingVersion", pendingVersion, true);
		field(out, "pendingSha256", pendingSha256, true);
		field(out, "pendingModId", pendingModId, false);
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
