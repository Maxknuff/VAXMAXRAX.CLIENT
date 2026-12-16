package com.vax.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

final class HttpTransfers {
	private static final int MAX_REDIRECTS = 5;
	private static final int MAX_TEXT_BYTES = 2 * 1024 * 1024;

	private final HttpClient client;

	HttpTransfers() {
		this(HttpClient.newBuilder()
				.followRedirects(HttpClient.Redirect.NEVER)
				.connectTimeout(Duration.ofSeconds(10))
				.build());
	}

	HttpTransfers(HttpClient client) {
		this.client = client;
	}

	String getText(URI uri, UrlPolicy policy, Map<String, String> headers, Duration timeout) throws IOException {
		HttpResponse<InputStream> response = send(uri, policy, headers, timeout);
		try (InputStream input = response.body()) {
			byte[] data = input.readNBytes(MAX_TEXT_BYTES + 1);
			if (data.length > MAX_TEXT_BYTES) {
				throw new IOException("Antwort von " + uri.getHost() + " ist zu groß.");
			}
			if (response.statusCode() / 100 != 2) {
				throw new IOException("HTTP " + response.statusCode() + " von " + uri.getHost());
			}
			return new String(data, java.nio.charset.StandardCharsets.UTF_8);
		}
	}

	void download(URI uri, Path destination, UrlPolicy policy, Map<String, String> headers, Duration timeout) throws IOException {
		Files.createDirectories(destination.getParent());
		Path partial = destination.resolveSibling(destination.getFileName() + ".partial");
		HttpResponse<InputStream> response = send(uri, policy, headers, timeout);
		try (InputStream input = response.body()) {
			if (response.statusCode() / 100 != 2) {
				throw new IOException("HTTP " + response.statusCode() + " beim Download von " + uri.getHost());
			}
			try (OutputStream output = Files.newOutputStream(partial)) {
				byte[] buffer = new byte[8192];
				long total = 0;
				int read;
				while ((read = input.read(buffer)) >= 0) {
					total += read;
					if (total > Sha256.MAX_BYTES) {
						throw new IOException("Download ist größer als 256 MiB und wird verworfen.");
					}
					output.write(buffer, 0, read);
				}
			}
			try {
				Files.move(partial, destination, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException move) {
				Files.deleteIfExists(partial);
				throw move;
			}
		} catch (IOException exception) {
			Files.deleteIfExists(partial);
			Files.deleteIfExists(destination);
			throw exception;
		}
	}

	private HttpResponse<InputStream> send(URI uri, UrlPolicy policy, Map<String, String> headers, Duration timeout) throws IOException {
		URI current = uri;
		for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
			policy.check(current, hop > 0);
			HttpRequest.Builder builder = HttpRequest.newBuilder(current)
					.timeout(timeout)
					.GET()
					.header("User-Agent", "VAXMAXRAX.CLIENT");
			if (headers != null) {
				for (Map.Entry<String, String> entry : headers.entrySet()) {
					if (hop > 0 && "Authorization".equalsIgnoreCase(entry.getKey())) {
						continue;
					}
					builder.header(entry.getKey(), entry.getValue());
				}
			}
			try {
				HttpResponse<InputStream> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
				int status = response.statusCode();
				if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
					String location = response.headers().firstValue("location").orElse("");
					response.body().close();
					if (location.isBlank()) {
						throw new IOException("Weiterleitung ohne Zieladresse.");
					}
					if (hop == MAX_REDIRECTS) {
						throw new IOException("Zu viele Weiterleitungen.");
					}
					URI next = current.resolve(location);
					policy.check(next, true);
					current = next;
					continue;
				}
				return response;
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
				throw new IOException("Download wurde unterbrochen.", exception);
			}
		}
		throw new IOException("Zu viele Weiterleitungen.");
	}
}
