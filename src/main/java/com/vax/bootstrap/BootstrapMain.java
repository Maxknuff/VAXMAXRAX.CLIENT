package com.vax.bootstrap;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class BootstrapMain {
	private BootstrapMain() {
	}

	public static void main(String[] args) {
		Path gameDir = GameDirs.fromArgs(args);
		if (GameDirs.has(args, "--status")) {
			printStatus(gameDir);
			return;
		}

		boolean strict = GameDirs.has(args, "--strict");
		boolean launch = GameDirs.has(args, "--launch");
		boolean server = GameDirs.has(args, "--server");

		RuntimeEnvironment env = RuntimeEnvironment.fromStandalone(gameDir);
		ModUpdater.UpdateResult result = ModUpdater.synchronize(gameDir, env);
		Log.info("VeylorSky-Bootstrap: " + result.status() + " - " + result.message());

		if (strict && result.status() == ModUpdater.Status.FAILED_NO_EXISTING) {
			System.exit(1);
			return;
		}

		if (launch) {
			String[] forwardedArgs = stripWrapperFlags(args);
			String targetClass = server
					? "net.fabricmc.loader.impl.launch.knot.KnotServer"
					: "net.fabricmc.loader.impl.launch.knot.KnotClient";
			launchKnot(targetClass, forwardedArgs);
		}
	}

	private static void printStatus(Path gameDir) {
		LoaderConfig config = LoaderConfig.load(gameDir);
		Log.info("Zustandsdatei: " + config.file());
		Log.info("Repository: " + VeylorSkySpec.REPOSITORY + " (Mod-ID: " + VeylorSkySpec.MOD_ID + ")");
		Log.info("Installierte Version: " + (config.installedVersion().isBlank()
				? "(noch nicht installiert)"
				: config.installedVersion() + " (" + config.installedFileName() + ")"));
		if (!config.backupVersion().isBlank()) {
			Log.info("Backup-Version: " + config.backupVersion() + " (" + config.backupFileName() + ")");
		}
		if (!config.pendingVersion().isBlank()) {
			Log.info("Vorgemerktes Update: " + config.pendingVersion() + " (" + config.pendingFileName() + ")");
		}
	}

	private static String[] stripWrapperFlags(String[] args) {
		List<String> filtered = new ArrayList<>(args.length);
		for (String arg : args) {
			if ("--launch".equals(arg) || "--server".equals(arg) || "--strict".equals(arg)) {
				continue;
			}
			filtered.add(arg);
		}
		return filtered.toArray(String[]::new);
	}

	private static void launchKnot(String className, String[] args) {
		try {
			Class<?> knotClass = Class.forName(className);
			Method main = knotClass.getMethod("main", String[].class);
			main.invoke(null, (Object) args);
		} catch (ReflectiveOperationException exception) {
			Throwable cause = exception.getCause() != null ? exception.getCause() : exception;
			Log.error("Fabric Knot (" + className + ") konnte nicht gestartet werden.", cause);
			System.exit(1);
		}
	}
}
