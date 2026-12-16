package com.vax.bootstrap;

final class Log {
	private static final String PREFIX = "[VAXMAXRAX] ";

	private Log() {
	}

	static void info(String message) {
		System.out.println(PREFIX + message);
	}

	static void warn(String message) {
		System.err.println(PREFIX + message);
	}

	static void error(String message) {
		System.err.println(PREFIX + message);
	}

	static void error(String message, Throwable failure) {
		System.err.println(PREFIX + message);
		if (failure != null && failure.getMessage() != null && !failure.getMessage().isBlank()) {
			System.err.println(PREFIX + failure.getMessage());
		}
	}
}
