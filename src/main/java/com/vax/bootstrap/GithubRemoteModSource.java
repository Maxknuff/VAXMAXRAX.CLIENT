package com.vax.bootstrap;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

final class GithubRemoteModSource implements RemoteModSource {
	static final URI LATEST_RELEASE_API = URI.create(
			"https://api.github.com/repos/" + VeylorSkySpec.REPOSITORY + "/releases/latest"
	);

	private final HttpTransfers http;

	GithubRemoteModSource() {
		this(new HttpTransfers());
	}

	GithubRemoteModSource(HttpTransfers http) {
		this.http = http;
	}

	@Override
	public RemoteMod fetch(LoaderConfig config) throws IOException {
		UrlPolicy.Repository repository = UrlPolicy.Repository.parse(VeylorSkySpec.REPOSITORY);
		UrlPolicy policy = UrlPolicy.github(VeylorSkySpec.REPOSITORY);
		GithubReleases.Release release = GithubReleases.parse(
				http.getText(LATEST_RELEASE_API, policy, apiHeaders(config), Duration.ofSeconds(20))
		);
		GithubReleases.Asset jar = GithubReleases.selectVeylorSkyJar(release);
		String companionText = "";
		GithubReleases.Asset companion = GithubReleases.shaCompanion(release, jar);
		if (companion != null) {
			URI companionUri = downloadUri(repository, companion, config);
			boolean apiCompanion = "api.github.com".equalsIgnoreCase(companionUri.getHost());
			companionText = http.getText(companionUri, policy, downloadHeaders(config, apiCompanion), Duration.ofSeconds(20));
		}
		String hash = GithubReleases.hashFromRelease(release, jar, companionText);
		if (!Sha256.isHex(hash)) {
			throw new IOException("Das Release enthält keinen gültigen SHA-256-Digest für " + jar.name() + ".");
		}
		URI download = downloadUri(repository, jar, config);
		policy.check(download, false);
		return new RemoteMod(release.version(), jar.name(), download, hash);
	}

	@Override
	public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
		UrlPolicy policy = UrlPolicy.github(VeylorSkySpec.REPOSITORY);
		boolean api = "api.github.com".equalsIgnoreCase(mod.downloadUri().getHost());
		http.download(mod.downloadUri(), destination, policy, downloadHeaders(config, api), Duration.ofMinutes(2));
	}

	private static URI downloadUri(UrlPolicy.Repository repository, GithubReleases.Asset asset, LoaderConfig config) {
		boolean token = !config.githubToken().isBlank();
		if (token && asset.id() > 0) {
			return URI.create("https://api.github.com/repos/" + repository.owner() + "/" + repository.name() + "/releases/assets/" + asset.id());
		}
		if (asset.browserUrl() == null) {
			throw new IllegalArgumentException("Die Release-Datei hat keine Download-Adresse.");
		}
		return asset.browserUrl();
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
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("Accept", "application/octet-stream");
		String token = config.githubToken();
		if (token != null && !token.isBlank() && apiAsset) {
			headers.put("Authorization", "Bearer " + token);
		}
		return headers;
	}
}
