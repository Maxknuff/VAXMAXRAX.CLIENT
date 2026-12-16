package com.vax.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

final class FabricModFiles {
	private static final int MAX_METADATA = 1024 * 1024;

	private FabricModFiles() {
	}

	static String modId(Path jarPath) throws IOException {
		try (JarFile jar = new JarFile(jarPath.toFile(), true)) {
			JarEntry entry = jar.getJarEntry("fabric.mod.json");
			if (entry == null || entry.isDirectory()) {
				throw new IOException("Die JAR enthält kein fabric.mod.json und wird nicht verwendet.");
			}
			if (entry.getSize() > MAX_METADATA) {
				throw new IOException("fabric.mod.json ist zu groß.");
			}
			byte[] data;
			try (InputStream input = jar.getInputStream(entry)) {
				data = input.readNBytes(MAX_METADATA + 1);
			}
			if (data.length == 0 || data.length > MAX_METADATA) {
				throw new IOException("fabric.mod.json ist leer oder zu groß.");
			}
			String id = Json.parse(new String(data, StandardCharsets.UTF_8)).object().string("id").trim();
			if (!id.matches("[a-z][a-z0-9_-]{0,63}") || "vaxmaxraxclient".equals(id)) {
				throw new IOException("Die Mod-ID in fabric.mod.json ist ungültig oder kollidiert mit dem Loader.");
			}
			return id;
		}
	}
}
