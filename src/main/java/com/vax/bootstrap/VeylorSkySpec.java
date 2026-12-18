package com.vax.bootstrap;

import java.util.Locale;
import java.util.regex.Pattern;

public final class VeylorSkySpec {
	public static final String REPOSITORY = "Maxknuff/VAXMAXRAX.MOD";
	public static final String MOD_ID = "veylorsky";
	public static final String MOD_NAME = "Veylor Skyblock Mod";
	public static final String ASSET_PREFIX = "veylor-skyblock-mod-";
	public static final String ASSET_SUFFIX = ".jar";
	public static final String REQUIRED_MIN_MC = "26.3";
	public static final String REQUIRED_MIN_LOADER = "0.20.1";
	public static final int REQUIRED_MIN_JAVA = 25;
	public static final String REQUIRED_MIN_FABRIC_API = "0.169.4+26.3";

	private static final Pattern VERSION_PART = Pattern.compile("^[0-9][A-Za-z0-9.+_-]*$");

	private VeylorSkySpec() {
	}

	public static boolean isValidReleaseAssetName(String name) {
		if (name == null || name.isBlank()) {
			return false;
		}
		if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) {
			return false;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		if (!lower.startsWith(ASSET_PREFIX) || !lower.endsWith(ASSET_SUFFIX)) {
			return false;
		}
		if (isExcludedArtifact(lower)) {
			return false;
		}
		String versionPart = name.substring(ASSET_PREFIX.length(), name.length() - ASSET_SUFFIX.length());
		return VERSION_PART.matcher(versionPart).matches();
	}

	public static boolean isExcludedArtifact(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith("-sources.jar")
				|| lower.endsWith("-source.jar")
				|| lower.endsWith("-javadoc.jar")
				|| lower.endsWith("-javadocs.jar")
				|| lower.endsWith("-dev.jar")
				|| lower.endsWith("-shadow.jar")
				|| lower.endsWith("-all.jar");
	}
}
