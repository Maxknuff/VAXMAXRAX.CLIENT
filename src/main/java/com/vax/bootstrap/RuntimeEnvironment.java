package com.vax.bootstrap;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

record RuntimeEnvironment(
		String minecraftVersion,
		String fabricLoaderVersion,
		int javaFeatureVersion,
		String fabricApiVersion,
		String modMenuVersion,
		boolean insideFabricLoader
) {
	static RuntimeEnvironment fromStandalone(Path gameDir) {
		Map<String, String> discovered = new LinkedHashMap<>();
		scanDirectory(GameDirs.modsDir(gameDir), discovered);
		scanAddModsProperty(discovered);
		scanClasspath(discovered);

		String mc = discovered.getOrDefault("minecraft", VeylorSkySpec.REQUIRED_MIN_MC);
		String fl = discovered.getOrDefault("fabricloader", detectLoaderVersion(discovered));
		String fabricApi = discovered.getOrDefault("fabric-api", discovered.getOrDefault("fabric", ""));
		String modMenu = discovered.getOrDefault("modmenu", "");
		return new RuntimeEnvironment(
				mc,
				fl,
				Runtime.version().feature(),
				fabricApi,
				modMenu,
				false
		);
	}

	private static void scanDirectory(Path dir, Map<String, String> out) {
		if (dir == null || !Files.isDirectory(dir)) {
			return;
		}
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.jar")) {
			for (Path jar : stream) {
				if (!Files.isRegularFile(jar)) {
					continue;
				}
				inspectJarSafely(jar, out);
			}
		} catch (IOException ignored) {
		}
	}

	private static void scanAddModsProperty(Map<String, String> out) {
		String prop = System.getProperty("fabric.addMods");
		if (prop == null || prop.isBlank()) {
			return;
		}
		for (String entry : prop.split(File.pathSeparator)) {
			if (entry.isBlank()) {
				continue;
			}
			Path path = Path.of(entry.trim());
			if (Files.isDirectory(path)) {
				scanDirectory(path, out);
			} else if (Files.isRegularFile(path) && entry.endsWith(".jar")) {
				inspectJarSafely(path, out);
			}
		}
	}

	private static void scanClasspath(Map<String, String> out) {
		String cp = System.getProperty("java.class.path", "");
		if (cp == null || cp.isBlank()) {
			return;
		}
		for (String entry : cp.split(File.pathSeparator)) {
			if (!entry.endsWith(".jar")) {
				continue;
			}
			Path jar = Path.of(entry);
			if (Files.isRegularFile(jar)) {
				inspectJarSafely(jar, out);
			}
		}
	}

	private static void inspectJarSafely(Path jar, Map<String, String> out) {
		try {
			FabricModFiles.ModMetadata meta = FabricModFiles.inspect(jar);
			out.putIfAbsent(meta.id(), meta.version());
		} catch (IOException | RuntimeException ignored) {
		}
	}

	private static String detectLoaderVersion(Map<String, String> discovered) {
		String fromProp = System.getProperty("vaxmaxrax.fabricLoaderVersion", "").trim();
		if (!fromProp.isEmpty()) {
			return fromProp;
		}
		String cp = System.getProperty("java.class.path", "");
		for (String entry : cp.split(File.pathSeparator)) {
			String fileName = Path.of(entry).getFileName() == null ? "" : Path.of(entry).getFileName().toString();
			if (fileName.startsWith("fabric-loader-") && fileName.endsWith(".jar")) {
				String ver = fileName.substring("fabric-loader-".length(), fileName.length() - ".jar".length());
				if (!ver.isBlank()) {
					return ver;
				}
			}
		}
		return discovered.getOrDefault("fabricloader", VeylorSkySpec.REQUIRED_MIN_LOADER);
	}
}
