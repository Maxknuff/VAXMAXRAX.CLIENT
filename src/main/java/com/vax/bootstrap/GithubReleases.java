package com.vax.bootstrap;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

final class GithubReleases {
	private GithubReleases() {
	}

	record Asset(long id, String name, URI browserUrl, String digest) {
	}

	record Release(String tagName, String version, String body, List<Asset> assets) {
	}

	static Release parse(String json) {
		Json.ObjectValue root = Json.parse(json).object();
		String tagName = root.string("tag_name").trim();
		String version = VersionComparator.normalize(tagName);
		if (version.isEmpty()) {
			throw new IllegalArgumentException("Das GitHub-Release enthält kein tag_name.");
		}
		List<Asset> assets = new ArrayList<>();
		Json.Value rawAssets = root.get("assets");
		if (rawAssets != null) {
			for (Json.Value value : rawAssets.array().values()) {
				Json.ObjectValue asset = value.object();
				String name = asset.string("name").trim();
				if (name.isEmpty() || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) {
					continue;
				}
				String urlText = asset.string("browser_download_url").trim();
				URI uri = urlText.isEmpty() ? null : URI.create(urlText);
				String digest = asset.string("digest").trim();
				assets.add(new Asset(asset.number("id", 0L), name, uri, digest));
			}
		}
		return new Release(tagName, version, root.string("body"), List.copyOf(assets));
	}

	static Asset selectVeylorSkyJar(Release release) {
		List<Asset> candidates = new ArrayList<>();
		String expectedExact = VeylorSkySpec.ASSET_PREFIX + release.version() + VeylorSkySpec.ASSET_SUFFIX;
		for (Asset asset : release.assets()) {
			if (!VeylorSkySpec.isValidReleaseAssetName(asset.name())) {
				continue;
			}
			if (expectedExact.equals(asset.name())) {
				return asset;
			}
			candidates.add(asset);
		}
		if (candidates.size() == 1) {
			return candidates.getFirst();
		}
		if (candidates.isEmpty()) {
			throw new IllegalArgumentException(
					"Im Release " + release.tagName() + " wurde keine passende VeylorSky-JAR ("
							+ VeylorSkySpec.ASSET_PREFIX + "<version>.jar ohne -sources.jar) gefunden.");
		}
		throw new IllegalArgumentException(
				"Mehrere passende VeylorSky-JARs im Release " + release.tagName() + " gefunden.");
	}

	static String hashFromRelease(Release release, Asset jar, String shaFileText) {
		String fromDigest = hashFromDigest(jar.digest());
		String fromFile = shaFileText == null ? "" : hashFromText(shaFileText, jar.name());
		String fromBody = hashFromText(release.body(), jar.name());
		if (!fromFile.isEmpty() && !fromDigest.isEmpty() && !fromFile.equals(fromDigest)) {
			throw new IllegalArgumentException("SHA-256 der Begleitdatei und der Release-Digest widersprechen sich.");
		}
		if (!fromDigest.isEmpty()) {
			return fromDigest;
		}
		if (!fromFile.isEmpty()) {
			return fromFile;
		}
		return fromBody;
	}

	static Asset shaCompanion(Release release, Asset jar) {
		String exact = jar.name() + ".sha256";
		String exactTxt = exact + ".txt";
		Asset sums = null;
		for (Asset asset : release.assets()) {
			if (asset.name().equals(exact) || asset.name().equals(exactTxt)) {
				return asset;
			}
			if (asset.name().equalsIgnoreCase("SHA256SUMS") || asset.name().equalsIgnoreCase("sha256sums.txt")) {
				sums = asset;
			}
		}
		return sums;
	}

	private static String hashFromDigest(String digest) {
		String normalized = Sha256.normalize(digest);
		return Sha256.isHex(normalized) ? normalized : "";
	}

	private static String hashFromText(String text, String fileName) {
		if (text == null || text.isBlank()) {
			return "";
		}
		String named = "";
		String lone = "";
		for (String rawLine : text.split("\\R")) {
			String line = rawLine.trim();
			if (line.isEmpty() || line.charAt(0) == '#') {
				continue;
			}
			String[] parts = line.split("\\s+");
			if (parts.length == 0) {
				continue;
			}
			String hash = Sha256.normalize(stripBackticks(parts[0]));
			if (!Sha256.isHex(hash)) {
				continue;
			}
			if (parts.length == 1) {
				lone = hash;
				continue;
			}
			String label = stripBackticks(parts[parts.length - 1]);
			if (label.startsWith("*")) {
				label = label.substring(1);
			}
			if (label.equals(fileName) || label.endsWith("/" + fileName) || label.endsWith("\\" + fileName)) {
				named = hash;
			}
		}
		return named.isEmpty() ? lone : named;
	}

	private static String stripBackticks(String value) {
		if (value.length() >= 2 && value.startsWith("`") && value.endsWith("`")) {
			return value.substring(1, value.length() - 1);
		}
		return value;
	}
}
