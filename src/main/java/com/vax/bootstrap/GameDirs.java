package com.vax.bootstrap;

import java.nio.file.Path;

final class GameDirs {
	private GameDirs() {
	}

	static Path fromArgs(String[] args) {
		for (int i = 0; i < args.length - 1; i++) {
			if ("--gameDir".equals(args[i]) || "--game-directory".equals(args[i])) {
				return Path.of(args[i + 1]).toAbsolutePath().normalize();
			}
		}
		return Path.of("").toAbsolutePath().normalize();
	}

	static boolean has(String[] args, String flag) {
		for (String arg : args) {
			if (flag.equals(arg)) {
				return true;
			}
		}
		return false;
	}
}
