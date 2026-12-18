package com.vax.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class FabricModFiles {
	private static final int MAX_METADATA = 1024 * 1024;

	record ModMetadata(
			String id,
			String version,
			String environment,
			Map<String, List<String>> depends,
			Map<String, List<String>> breaks,
			Map<String, List<String>> suggests,
			List<String> mixinConfigs,
			boolean hasEntrypoints
	) {
	}

	private FabricModFiles() {
	}

	static ModMetadata inspect(Path jarPath) throws IOException {
		try (JarFile jar = new JarFile(jarPath.toFile(), true)) {
			JarEntry entry = jar.getJarEntry("fabric.mod.json");
			if (entry == null || entry.isDirectory()) {
				throw new IOException("Die JAR enthält kein fabric.mod.json und wird nicht verwendet.");
			}
			byte[] data = readEntryBytes(jar, entry, "fabric.mod.json");
			Json.ObjectValue root = Json.parse(new String(data, StandardCharsets.UTF_8)).object();

			String id = root.string("id").trim();
			if (!id.matches("[a-z][a-z0-9_-]{0,63}")) {
				throw new IOException("Die Mod-ID in fabric.mod.json ist ungültig: " + id);
			}
			String version = root.string("version").trim();
			if (version.isEmpty()) {
				throw new IOException("fabric.mod.json enthält keine Versionsnummer.");
			}
			String environment = root.string("environment").trim();

			Map<String, List<String>> depends = parseDependencyMap(root.get("depends"));
			Map<String, List<String>> breaks = parseDependencyMap(root.get("breaks"));
			Map<String, List<String>> suggests = parseDependencyMap(root.get("suggests"));
			List<String> mixinConfigs = parseMixinConfigs(root.get("mixins"));
			boolean hasEntrypoints = hasAnyEntrypoint(root.get("entrypoints"));

			return new ModMetadata(id, version, environment, depends, breaks, suggests, mixinConfigs, hasEntrypoints);
		}
	}

	static ModMetadata inspectVeylorSky(Path jarPath) throws IOException {
		try (JarFile jar = new JarFile(jarPath.toFile(), true)) {
			JarEntry entry = jar.getJarEntry("fabric.mod.json");
			if (entry == null || entry.isDirectory()) {
				throw new IOException("Die JAR enthält kein fabric.mod.json.");
			}
			byte[] data = readEntryBytes(jar, entry, "fabric.mod.json");
			Json.ObjectValue root = Json.parse(new String(data, StandardCharsets.UTF_8)).object();

			String id = root.string("id").trim();
			if (!VeylorSkySpec.MOD_ID.equals(id)) {
				throw new IOException("Erwartete Mod-ID '" + VeylorSkySpec.MOD_ID + "', gefunden: '" + id + "'.");
			}
			String version = root.string("version").trim();
			if (version.isEmpty()) {
				throw new IOException("VeylorSky fabric.mod.json enthält keine Versionsnummer.");
			}

			List<String> mixinConfigs = parseMixinConfigs(root.get("mixins"));
			for (String mixinConfig : mixinConfigs) {
				JarEntry mixinEntry = jar.getJarEntry(mixinConfig);
				if (mixinEntry == null || mixinEntry.isDirectory() || mixinEntry.getSize() == 0) {
					throw new IOException("Referenzierte Mixin-Konfiguration fehlt oder ist leer: " + mixinConfig);
				}
			}

			boolean hasEntrypoints = hasAnyEntrypoint(root.get("entrypoints"));
			if (!hasEntrypoints && mixinConfigs.isEmpty()) {
				throw new IOException("Die JAR enthält weder Entrypoints noch Mixins (vermutlich keine echte Mod-JAR).");
			}

			return new ModMetadata(
					id,
					version,
					root.string("environment").trim(),
					parseDependencyMap(root.get("depends")),
					parseDependencyMap(root.get("breaks")),
					parseDependencyMap(root.get("suggests")),
					mixinConfigs,
					hasEntrypoints
			);
		}
	}

	private static byte[] readEntryBytes(JarFile jar, JarEntry entry, String name) throws IOException {
		if (entry.getSize() > MAX_METADATA) {
			throw new IOException(name + " ist zu groß.");
		}
		byte[] data;
		try (InputStream input = jar.getInputStream(entry)) {
			data = input.readNBytes(MAX_METADATA + 1);
		}
		if (data.length == 0 || data.length > MAX_METADATA) {
			throw new IOException(name + " ist leer oder zu groß.");
		}
		return data;
	}

	private static Map<String, List<String>> parseDependencyMap(Json.Value raw) {
		Map<String, List<String>> result = new LinkedHashMap<>();
		if (raw == null || raw == Json.NullValue.INSTANCE) {
			return Map.of();
		}
		for (Map.Entry<String, Json.Value> entry : raw.object().fields().entrySet()) {
			Json.Value val = entry.getValue();
			List<String> predicates = new ArrayList<>();
			if (val instanceof Json.StringValue s) {
				predicates.add(s.string());
			} else if (val instanceof Json.ArrayValue arr) {
				for (Json.Value item : arr.values()) {
					predicates.add(item.string());
				}
			}
			result.put(entry.getKey(), List.copyOf(predicates));
		}
		return Map.copyOf(result);
	}

	private static List<String> parseMixinConfigs(Json.Value raw) {
		if (raw == null || raw == Json.NullValue.INSTANCE) {
			return List.of();
		}
		List<String> configs = new ArrayList<>();
		for (Json.Value item : raw.array().values()) {
			if (item instanceof Json.StringValue s) {
				String config = s.string().trim();
				if (!config.isEmpty()) {
					configs.add(config);
				}
			} else if (item instanceof Json.ObjectValue obj) {
				String config = obj.string("config").trim();
				if (!config.isEmpty()) {
					configs.add(config);
				}
			}
		}
		return List.copyOf(configs);
	}

	private static boolean hasAnyEntrypoint(Json.Value raw) {
		if (raw == null || raw == Json.NullValue.INSTANCE) {
			return false;
		}
		for (Json.Value val : raw.object().fields().values()) {
			if (val instanceof Json.ArrayValue arr && !arr.values().isEmpty()) {
				return true;
			}
		}
		return false;
	}
}
