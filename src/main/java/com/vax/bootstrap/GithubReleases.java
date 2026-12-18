package com.vax.bootstrap;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class GithubReleases {
	private GithubReleases() {
	}

	record Asset(long id, String name, URI browserUrl, String digest) {
	}

	record Release(String version, String body, List<Asset> assets) {
	}

	static Release parse(String json) {
		Json.ObjectValue root = Json.parse(json).object();
		String version = VersionComparator.normalize(root.string("tag_name"));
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
		return new Release(version, root.string("body"), List.copyOf(assets));
	}

	static Asset selectJar(Release release, String assetName) {
		List<Asset> jars = new ArrayList<>();
		for (Asset asset : release.assets()) {
			if (!asset.name().toLowerCase(Locale.ROOT).endsWith(".jar")) {
				continue;
			}
			if (!matches(assetName, asset.name())) {
				continue;
			}
			if (assetName.isEmpty() && ignoredJar(asset.name())) {
				continue;
			}
			jars.add(asset);
		}
		if (jars.isEmpty()) {
			throw new IllegalArgumentException("Im Release liegt keine passende JAR. Setze assetName in der Konfiguration.");
		}
		if (jars.size() == 1) {
			return jars.getFirst();
		}
		if (assetName.isEmpty()) {
			List<Asset> fabric = new ArrayList<>();
			for (Asset asset : jars) {
				if (asset.name().toLowerCase(Locale.ROOT).contains("fabric")) {
					fabric.add(asset);
				}
			}
			if (fabric.size() == 1) {
				return fabric.getFirst();
			}
		}
		throw new IllegalArgumentException("Mehrere JAR-Dateien passen. Setze assetName in der Konfiguration.");
	}

	static String hashFromRelease(Release release, Asset jar, String shaFileText) {
		String fromFile = shaFileText == null ? "" : hashFromText(shaFileText, jar.name());
		String fromDigest = hashFromDigest(jar.digest());
		String fromBody = hashFromText(release.body(), jar.name());
		if (!fromFile.isEmpty() && !fromDigest.isEmpty() && !fromFile.equals(fromDigest)) {
			throw new IllegalArgumentException("SHA-256 der Begleitdatei und der Release-Digest widersprechen sich.");
		}
		if (!fromFile.isEmpty()) {
			return fromFile;
		}
		if (!fromDigest.isEmpty()) {
			return fromDigest;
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

	static boolean matches(String pattern, String name) {
		if (pattern == null || pattern.isEmpty()) {
			return true;
		}
		int star = pattern.indexOf('*');
		if (star < 0) {
			return pattern.equals(name);
		}
		if (pattern.indexOf('*', star + 1) >= 0) {
			throw new IllegalArgumentException("assetName darf höchstens ein * enthalten.");
		}
		String prefix = pattern.substring(0, star);
		String suffix = pattern.substring(star + 1);
		return name.startsWith(prefix) && name.endsWith(suffix) && name.length() >= prefix.length() + suffix.length();
	}

	private static boolean ignoredJar(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith("-sources.jar")
				|| lower.endsWith("-javadoc.jar")
				|| lower.endsWith("-javadocs.jar")
				|| lower.endsWith("-dev.jar")
				|| lower.endsWith("-shadow.jar");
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
