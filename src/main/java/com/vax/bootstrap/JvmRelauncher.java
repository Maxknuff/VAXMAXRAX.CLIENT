package com.vax.bootstrap;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class JvmRelauncher {
	static final String RELAUNCHED_PROPERTY = "vaxmaxrax.relaunched";

	private JvmRelauncher() {
	}

	static boolean isRelaunched() {
		return Boolean.getBoolean(RELAUNCHED_PROPERTY);
	}

	static void relaunchAndExit() {
		if (isRelaunched()) {
			return;
		}
		Path argFile = null;
		try {
			String javaExe = resolveJavaExecutable();
			List<String> argFileLines = buildArgFileTokens();
			argFile = Files.createTempFile("vaxmaxrax-relaunch-", ".args");
			Files.writeString(argFile, String.join(System.lineSeparator(), argFileLines), StandardCharsets.UTF_8);

			Log.info("Starte Minecraft-Prozess neu, damit Fabric die aktualisierte Mod regulär mit Mixins und Entrypoints lädt...");
			Process process = new ProcessBuilder(javaExe, "@" + argFile.toAbsolutePath())
					.inheritIO()
					.start();
			int exitCode = process.waitFor();
			deleteQuietly(argFile);
			System.exit(exitCode);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			deleteQuietly(argFile);
			Log.error("Neustart des Bootstrapper-Prozesses wurde unterbrochen.", exception);
		} catch (IOException exception) {
			deleteQuietly(argFile);
			Log.error("Automatischer Neustart fehlgeschlagen. Bitte Minecraft einmal neu starten.", exception);
		}
	}

	static String quoteArgFileToken(String token) {
		StringBuilder out = new StringBuilder(token.length() + 4);
		out.append('"');
		for (int i = 0; i < token.length(); i++) {
			char c = token.charAt(i);
			if (c == '\\' || c == '"') {
				out.append('\\');
			}
			out.append(c);
		}
		out.append('"');
		return out.toString();
	}

	private static List<String> buildArgFileTokens() {
		List<String> raw = new ArrayList<>();
		for (String arg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
			if (arg.startsWith("-D" + RELAUNCHED_PROPERTY)) {
				continue;
			}
			if (arg.startsWith("-agentlib:jdwp=") && arg.contains("suspend=y")) {
				raw.add(arg.replace("suspend=y", "suspend=n"));
				continue;
			}
			raw.add(arg);
		}
		raw.add("-D" + RELAUNCHED_PROPERTY + "=true");

		String classpath = System.getProperty("java.class.path", "");
		if (!classpath.isBlank()) {
			raw.add("-cp");
			raw.add(classpath);
		}

		String mainClass = resolveMainClass();
		raw.add(mainClass);

		if (!"net.fabricmc.devlaunchinjector.Main".equals(mainClass)) {
			for (String gameArg : FabricLoader.getInstance().getLaunchArguments(false)) {
				raw.add(gameArg);
			}
		}

		List<String> quoted = new ArrayList<>(raw.size());
		for (String token : raw) {
			quoted.add(quoteArgFileToken(token));
		}
		return quoted;
	}

	private static String resolveMainClass() {
		String cmd = System.getProperty("sun.java.command", "").trim();
		if (!cmd.isEmpty()) {
			int space = cmd.indexOf(' ');
			String first = space < 0 ? cmd : cmd.substring(0, space);
			if (!first.isEmpty() && !first.toLowerCase(Locale.ROOT).endsWith(".jar")) {
				return first;
			}
		}
		return FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER
				? "net.fabricmc.loader.impl.launch.knot.KnotServer"
				: "net.fabricmc.loader.impl.launch.knot.KnotClient";
	}

	static String resolveJavaExecutable() {
		return ProcessHandle.current().info().command()
				.filter(path -> !path.isBlank())
				.orElseGet(() -> {
					boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
					return Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java").toString();
				});
	}

	private static void deleteQuietly(Path file) {
		if (file != null) {
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
			}
		}
	}
}
