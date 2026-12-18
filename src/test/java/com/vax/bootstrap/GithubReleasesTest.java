package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GithubReleasesTest {
	@Test
	void selectsJarAndExtractsSha256() {
		String json = """
				{
				  "tag_name": "v1.2.3",
				  "body": "Release notes",
				  "assets": [
				    {
				      "id": 10,
				      "name": "example-1.2.3-sources.jar",
				      "browser_download_url": "https://github.com/owner/repo/releases/download/v1.2.3/example-1.2.3-sources.jar"
				    },
				    {
				      "id": 11,
				      "name": "example-1.2.3.jar",
				      "browser_download_url": "https://github.com/owner/repo/releases/download/v1.2.3/example-1.2.3.jar",
				      "digest": "sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
				    },
				    {
				      "id": 12,
				      "name": "example-1.2.3.jar.sha256",
				      "browser_download_url": "https://github.com/owner/repo/releases/download/v1.2.3/example-1.2.3.jar.sha256"
				    }
				  ]
				}
				""";

		GithubReleases.Release release = GithubReleases.parse(json);
		GithubReleases.Asset jar = GithubReleases.selectJar(release, "");
		assertEquals("example-1.2.3.jar", jar.name());
		assertEquals("example-1.2.3.jar.sha256", GithubReleases.shaCompanion(release, jar).name());

		String hash = GithubReleases.hashFromRelease(
				release,
				jar,
				"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef  example-1.2.3.jar"
		);
		assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", hash);

		assertThrows(IllegalArgumentException.class, () -> GithubReleases.hashFromRelease(
				release,
				jar,
				"ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff  example-1.2.3.jar"
		));
	}

	@Test
	void supportsWildcardAssetNameAndBodyHash() {
		String hash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
		String json = """
				{
				  "tag_name": "v2.0.0",
				  "body": "`%s`  `my-mod-2.0.0-fabric.jar`",
				  "assets": [
				    {
				      "id": 1,
				      "name": "my-mod-2.0.0-neoforge.jar",
				      "browser_download_url": "https://github.com/o/r/releases/download/v2.0.0/my-mod-2.0.0-neoforge.jar"
				    },
				    {
				      "id": 2,
				      "name": "my-mod-2.0.0-fabric.jar",
				      "browser_download_url": "https://github.com/o/r/releases/download/v2.0.0/my-mod-2.0.0-fabric.jar"
				    }
				  ]
				}
				""".formatted(hash);

		GithubReleases.Release release = GithubReleases.parse(json);
		GithubReleases.Asset jar = GithubReleases.selectJar(release, "my-mod-*-fabric.jar");
		assertEquals("my-mod-2.0.0-fabric.jar", jar.name());
		assertEquals(hash, GithubReleases.hashFromRelease(release, jar, ""));
	}
}
