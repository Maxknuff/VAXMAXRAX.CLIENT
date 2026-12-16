package com.vax.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

final class Sha256 {
	static final long MAX_BYTES = 256L * 1024L * 1024L;

	private Sha256() {
	}

	static String ofFile(Path path) throws IOException {
		MessageDigest digest = newDigest();
		try (InputStream input = Files.newInputStream(path)) {
			byte[] buffer = new byte[8192];
			long total = 0;
			int read;
			while ((read = input.read(buffer)) >= 0) {
				total += read;
				if (total > MAX_BYTES) {
					throw new IOException("Datei ist größer als 256 MiB und wird verworfen.");
				}
				digest.update(buffer, 0, read);
			}
		}
		return hex(digest.digest());
	}

	static String normalize(String value) {
		if (value == null) {
			return "";
		}
		String trimmed = value.trim().toLowerCase();
		if (trimmed.startsWith("sha256:")) {
			trimmed = trimmed.substring("sha256:".length()).trim();
		}
		int space = indexOfWhitespace(trimmed);
		if (space > 0) {
			trimmed = trimmed.substring(0, space);
		}
		return trimmed;
	}

	static boolean isHex(String value) {
		if (value == null || value.length() != 64) {
			return false;
		}
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			boolean digit = c >= '0' && c <= '9';
			boolean lower = c >= 'a' && c <= 'f';
			if (!digit && !lower) {
				return false;
			}
		}
		return true;
	}

	private static MessageDigest newDigest() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 ist nicht verfügbar", exception);
		}
	}

	private static String hex(byte[] hash) {
		StringBuilder out = new StringBuilder(hash.length * 2);
		for (byte b : hash) {
			out.append(Character.forDigit((b >> 4) & 0xF, 16));
			out.append(Character.forDigit(b & 0xF, 16));
		}
		return out.toString();
	}

	private static int indexOfWhitespace(String value) {
		for (int i = 0; i < value.length(); i++) {
			if (Character.isWhitespace(value.charAt(i))) {
				return i;
			}
		}
		return -1;
	}
}
