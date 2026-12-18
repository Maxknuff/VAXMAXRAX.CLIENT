package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GithubReleasesTest {
	@Test
	void selectsVeylorSkyJarAndExcludesSourcesJar() {
		String json = """
				{
				  "tag_name": "v1.0.0",
				  "body": "Veylor Skyblock Mod v1.0.0",
				  "assets": [
				    {
				      "id": 901025922,
				      "name": "veylor-skyblock-mod-1.0.0-sources.jar",
				      "browser_download_url": "https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0-sources.jar",
				      "digest": "sha256:ddf32b5411d56b764f009130e89fcac1a0461a93f69a51bad75417896c578e44"
				    },
				    {
				      "id": 901025920,
				      "name": "veylor-skyblock-mod-1.0.0.jar",
				      "browser_download_url": "https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar",
				      "digest": "sha256:a7dc8c9d5584a2209558905350ff8533b11ff6253103e45c19179c72904176e5"
				    }
				  ]
				}
				""";

		GithubReleases.Release release = GithubReleases.parse(json);
		assertEquals("1.0.0", release.version());

		GithubReleases.Asset jar = GithubReleases.selectVeylorSkyJar(release);
		assertEquals("veylor-skyblock-mod-1.0.0.jar", jar.name());
		assertEquals(
				"a7dc8c9d5584a2209558905350ff8533b11ff6253103e45c19179c72904176e5",
				GithubReleases.hashFromRelease(release, jar, "")
		);
	}

	@Test
	void rejectsReleaseContainingOnlySourcesJar() {
		String json = """
				{
				  "tag_name": "v1.0.1",
				  "body": "Only sources uploaded by mistake",
				  "assets": [
				    {
				      "id": 1,
				      "name": "veylor-skyblock-mod-1.0.1-sources.jar",
				      "browser_download_url": "https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.1/veylor-skyblock-mod-1.0.1-sources.jar",
				      "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
				    }
				  ]
				}
				""";

		GithubReleases.Release release = GithubReleases.parse(json);
		assertThrows(IllegalArgumentException.class, () -> GithubReleases.selectVeylorSkyJar(release));
	}
}
