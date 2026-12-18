package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlPolicyTest {
	@Test
	void enforcesConfiguredRepositoryAndHttpsRedirects() {
		UrlPolicy policy = UrlPolicy.github("maxknuff/example-mod");

		assertDoesNotThrow(() -> policy.check(URI.create("https://api.github.com/repos/maxknuff/example-mod/releases/latest"), false));
		assertDoesNotThrow(() -> policy.check(URI.create("https://github.com/maxknuff/example-mod/releases/download/v1.0.0/mod.jar"), false));
		assertDoesNotThrow(() -> policy.check(URI.create("https://objects.githubusercontent.com/github-production-release-asset-123/mod.jar"), true));
		assertDoesNotThrow(() -> policy.check(URI.create("https://release-assets.githubusercontent.com/asset.jar"), true));

		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("http://github.com/maxknuff/example-mod/releases/download/v1.0.0/mod.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://github.com/other/repo/releases/download/v1.0.0/mod.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://user@github.com/maxknuff/example-mod/releases/download/v1.0.0/mod.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://evil.example.com/mod.jar"), true));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://objects.githubusercontent.com/asset.jar"), false));
	}
}
