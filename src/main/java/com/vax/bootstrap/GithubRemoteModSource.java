package com.vax.bootstrap;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

final class GithubRemoteModSource implements RemoteModSource {
	private final HttpTransfers http;

	GithubRemoteModSource() {
		this(new HttpTransfers());
	}

	GithubRemoteModSource(HttpTransfers http) {
		this.http = http;
	}

	@Override
	public RemoteMod fetch(LoaderConfig config) throws IOException {
		UrlPolicy.Repository repository = UrlPolicy.Repository.parse(config.repository());
		UrlPolicy policy = UrlPolicy.github(config.repository());
		String tag = config.releaseTag();
		String path = tag.isEmpty()
				? "/repos/" + repository.owner() + "/" + repository.name() + "/releases/latest"
				: "/repos/" + repository.owner() + "/" + repository.name() + "/releases/tags/" + encodeTag(tag);
		URI api = URI.create("https://api.github.com" + path);
		GithubReleases.Release release = GithubReleases.parse(http.getText(api, policy, apiHeaders(config), Duration.ofSeconds(20)));
		GithubReleases.Asset jar = GithubReleases.selectJar(release, config.assetName());
		String companionText = "";
		GithubReleases.Asset companion = GithubReleases.shaCompanion(release, jar);
		if (companion != null && companion.browserUrl() != null) {
			companionText = http.getText(companion.browserUrl(), policy, downloadHeaders(config, false), Duration.ofSeconds(20));
		}
		String hash = GithubReleases.hashFromRelease(release, jar, companionText);
		if (!Sha256.isHex(hash)) {
			throw new IOException("Das Release enthält keinen SHA-256-Hash. Lege eine " + jar.name() + ".sha256-Datei oder einen sha256-Digest bei.");
		}
		URI download = downloadUri(repository, jar, config);
		policy.check(download, false);
		return new RemoteMod(release.version(), jar.name(), download, hash);
	}

	@Override
	public void download(RemoteMod mod, Path destination) throws IOException {
		UrlPolicy policy = UrlPolicy.github(repositoryOf(mod.downloadUri()));
		boolean api = "api.github.com".equalsIgnoreCase(mod.downloadUri().getHost());
		http.download(mod.downloadUri(), destination, policy, downloadHeaders(tokenFromEnv(), api), Duration.ofMinutes(2));
	}

	private static URI downloadUri(UrlPolicy.Repository repository, GithubReleases.Asset jar, LoaderConfig config) {
		boolean token = !config.githubToken().isBlank();
		if (token && jar.id() > 0) {
			return URI.create("https://api.github.com/repos/" + repository.owner() + "/" + repository.name() + "/releases/assets/" + jar.id());
		}
		if (jar.browserUrl() == null) {
			throw new IllegalArgumentException("Die Release-Datei hat keine Download-Adresse.");
		}
		return jar.browserUrl();
	}

	private static Map<String, String> apiHeaders(LoaderConfig config) {
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "application/vnd.github+json");
		headers.put("X-GitHub-Api-Version", "2022-11-28");
		if (!config.githubToken().isBlank()) {
			headers.put("Authorization", "Bearer " + config.githubToken());
		}
		return headers;
	}

	private static Map<String, String> downloadHeaders(LoaderConfig config, boolean apiAsset) {
		return downloadHeaders(config.githubToken(), apiAsset);
	}

	private static Map<String, String> downloadHeaders(String token, boolean apiAsset) {
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", apiAsset ? "application/octet-stream" : "application/octet-stream");
		if (token != null && !token.isBlank() && apiAsset) {
			headers.put("Authorization", "Bearer " + token);
		}
		return headers;
	}

	private static String tokenFromEnv() {
		String token = System.getenv("VAXMAXRAX_GITHUB_TOKEN");
		return token == null ? "" : token.trim();
	}

	private static String repositoryOf(URI uri) {
		String path = uri.getRawPath() == null ? "" : uri.getRawPath();
		String[] parts = path.split("/");
		if ("api.github.com".equalsIgnoreCase(uri.getHost()) && parts.length >= 4 && "repos".equals(parts[1])) {
			return parts[2] + "/" + parts[3];
		}
		if ("github.com".equalsIgnoreCase(uri.getHost()) && parts.length >= 3) {
			return parts[1] + "/" + parts[2];
		}
		throw new IllegalArgumentException("Download-Adresse gehört zu keinem GitHub-Repository.");
	}

	private static String encodeTag(String tag) {
		if (!tag.matches("[A-Za-z0-9._+-]+")) {
			throw new IllegalArgumentException("releaseTag enthält ungültige Zeichen.");
		}
		return tag.replace("+", "%2B");
	}
}
