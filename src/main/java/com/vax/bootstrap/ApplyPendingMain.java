package com.vax.bootstrap;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

public final class ApplyPendingMain {
	private ApplyPendingMain() {
	}

	public static void main(String[] args) {
		if (args.length < 2) {
			return;
		}
		long parentPid;
		try {
			parentPid = Long.parseLong(args[0]);
		} catch (NumberFormatException exception) {
			return;
		}
		Path gameDir = Path.of(args[1]).toAbsolutePath().normalize();
		RuntimeEnvironment env = RuntimeEnvironment.fromStandalone(gameDir);

		waitForParentExit(parentPid);
		for (int attempt = 0; attempt < 20; attempt++) {
			if (ModUpdater.applyPendingOnly(gameDir, env)) {
				return;
			}
			try {
				Thread.sleep(250L);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}

	static void registerShutdownHook(Path gameDir) {
		long pid = ProcessHandle.current().pid();
		Path selfJar = resolveSelfCodeSource();
		if (selfJar == null || !Files.exists(selfJar)) {
			return;
		}
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try {
				new ProcessBuilder(
						JvmRelauncher.resolveJavaExecutable(),
						"-cp",
						selfJar.toAbsolutePath().toString(),
						ApplyPendingMain.class.getName(),
						Long.toString(pid),
						gameDir.toAbsolutePath().toString()
				).start();
			} catch (IOException exception) {
				Log.warn("Nachlaufender Update-Helfer konnte nicht gestartet werden: " + exception.getMessage());
			}
		}, "vaxmaxrax-apply-pending"));
	}

	private static Path resolveSelfCodeSource() {
		try {
			var codeSource = ApplyPendingMain.class.getProtectionDomain().getCodeSource();
			if (codeSource == null || codeSource.getLocation() == null) {
				return null;
			}
			return Path.of(codeSource.getLocation().toURI());
		} catch (URISyntaxException | IllegalArgumentException exception) {
			return null;
		}
	}

	private static void waitForParentExit(long parentPid) {
		long deadline = System.currentTimeMillis() + 15_000L;
		while (System.currentTimeMillis() < deadline) {
			Optional<ProcessHandle> handle = ProcessHandle.of(parentPid);
			if (handle.isEmpty() || !handle.get().isAlive()) {
				return;
			}
			try {
				Thread.sleep(150L);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				return;
			}
		}
	}
}
