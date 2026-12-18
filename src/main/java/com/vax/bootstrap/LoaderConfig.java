package com.vax.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class LoaderConfig {
	public static final String REMOTE_JAR = "vaxmaxrax-remote.jar";
	public static final String LOADER_JAR = "vaxmaxraxclient.jar";
	static final long REPEAT_WINDOW_MS = 20_000L;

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

	public static LoaderConfig load(Path gameDir) {
		Path file = gameDir.resolve("config").resolve("vaxmaxraxclient").resolve("loader.json");
		LoaderConfig config = new LoaderConfig(file);
		config.applyBundledDefaults();

		if (!Files.isRegularFile(file)) {
			config.applySystemPropertyFallbacks();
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
			String repo = object.string("repository").trim();
			if (!repo.isEmpty()) {
				config.repository = repo;
			}
			String asset = object.string("assetName").trim();
			if (!asset.isEmpty()) {
				config.assetName = asset;
			}
			String tag = object.string("releaseTag").trim();
			if (!tag.isEmpty()) {
				config.releaseTag = tag;
			}
			if (object.get("updatesEnabled") != null) {
				config.updatesEnabled = object.bool("updatesEnabled", true);
			}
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
		config.applySystemPropertyFallbacks();
		return config;
	}

	private void applyBundledDefaults() {
		try (InputStream stream = LoaderConfig.class.getResourceAsStream("/vaxmaxrax-defaults.json")) {
			if (stream == null) {
				return;
			}
			String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
			Json.ObjectValue defaults = Json.parse(text).object();
			String repo = defaults.string("repository").trim();
			if (!repo.isEmpty()) {
				this.repository = repo;
			}
			String asset = defaults.string("assetName").trim();
			if (!asset.isEmpty()) {
				this.assetName = asset;
			}
			String tag = defaults.string("releaseTag").trim();
			if (!tag.isEmpty()) {
				this.releaseTag = tag;
			}
			if (defaults.get("updatesEnabled") != null) {
				this.updatesEnabled = defaults.bool("updatesEnabled", true);
			}
		} catch (RuntimeException | IOException exception) {
			Log.warn("Standardkonfiguration konnte nicht gelesen werden: " + exception.getMessage());
		}
	}

	private void applySystemPropertyFallbacks() {
		if (repository.isBlank()) {
			String propRepo = System.getProperty("vaxmaxrax.repository", "").trim();
			if (!propRepo.isEmpty()) {
				repository = propRepo;
			}
		}
		if (assetName.isBlank()) {
			String propAsset = System.getProperty("vaxmaxrax.assetName", "").trim();
			if (!propAsset.isEmpty()) {
				assetName = propAsset;
			}
		}
		if (releaseTag.isBlank()) {
			String propTag = System.getProperty("vaxmaxrax.releaseTag", "").trim();
			if (!propTag.isEmpty()) {
				releaseTag = propTag;
			}
		}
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
		return repository;
	}

	public void repository(String repository) {
		this.repository = repository == null ? "" : repository.trim();
	}

	public String assetName() {
		return assetName;
	}

	public void assetName(String assetName) {
		this.assetName = assetName == null ? "" : assetName.trim();
	}

	public String releaseTag() {
		return releaseTag;
	}

	public void releaseTag(String releaseTag) {
		this.releaseTag = releaseTag == null ? "" : releaseTag.trim();
	}

	public boolean updatesEnabled() {
		return updatesEnabled;
	}

	public void updatesEnabled(boolean updatesEnabled) {
		this.updatesEnabled = updatesEnabled;
	}

	public String githubToken() {
		String fromEnv = System.getenv("VAXMAXRAX_GITHUB_TOKEN");
		if (fromEnv != null && !fromEnv.isBlank()) {
			return fromEnv.trim();
		}
		return githubToken;
	}

	public String installedVersion() {
		return installedVersion;
	}

	public String installedSha256() {
		return installedSha256;
	}

	public String installedRepository() {
		return installedRepository;
	}

	public String installedModId() {
		return installedModId;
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

	public String pendingModId() {
		return pendingModId;
	}

	public boolean checkedRecently(long nowMillis) {
		return lastCheckEpochMs > 0 && nowMillis >= lastCheckEpochMs && nowMillis - lastCheckEpochMs < REPEAT_WINDOW_MS;
	}

	public void rememberInstall(String version, String sha256, String repository, String modId, long nowMillis) {
		this.installedVersion = version;
		this.installedSha256 = sha256;
		this.installedRepository = repository;
		this.installedModId = modId;
		this.lastCheckEpochMs = nowMillis;
		this.pendingVersion = "";
		this.pendingSha256 = "";
		this.pendingModId = "";
	}

	public void rememberPending(String version, String sha256, String modId, long nowMillis) {
		this.pendingVersion = version;
		this.pendingSha256 = sha256;
		this.pendingModId = modId;
		this.lastCheckEpochMs = nowMillis;
	}

	public void rememberCheck(long nowMillis) {
		this.lastCheckEpochMs = nowMillis;
	}

	public void clearPending() {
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
