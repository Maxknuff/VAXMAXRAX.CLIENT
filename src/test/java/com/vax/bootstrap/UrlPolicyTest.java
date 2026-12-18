package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlPolicyTest {
	@Test
	void enforcesVeylorSkyRepositoryAndHttpsRedirects() {
		UrlPolicy policy = UrlPolicy.github(VeylorSkySpec.REPOSITORY);

		assertDoesNotThrow(() -> policy.check(URI.create("https://api.github.com/repos/Maxknuff/VAXMAXRAX.MOD/releases/latest"), false));
		assertDoesNotThrow(() -> policy.check(URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"), false));
		assertDoesNotThrow(() -> policy.check(URI.create("https://objects.githubusercontent.com/github-production-release-asset-123/veylor-skyblock-mod-1.0.0.jar"), true));
		assertDoesNotThrow(() -> policy.check(URI.create("https://release-assets.githubusercontent.com/asset.jar"), true));

		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("http://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://github.com/other/repo/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://user@github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"), false));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://evil.example.com/veylor-skyblock-mod-1.0.0.jar"), true));
		assertThrows(IllegalArgumentException.class, () ->
				policy.check(URI.create("https://objects.githubusercontent.com/asset.jar"), false));
	}
}
