package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VeylorSkySpecTest {
	@Test
	void acceptsOnlyValidVeylorSkyModJarsAndRejectsSources() {
		assertTrue(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.0.0.jar"));
		assertTrue(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.2.3+26.3.jar"));
		assertTrue(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-2.0.0-beta.1.jar"));

		assertFalse(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.0.0-sources.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.0.0-javadoc.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.0.0-dev.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-1.0.0-shadow.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("other-mod-1.0.0.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("../veylor-skyblock-mod-1.0.0.jar"));
		assertFalse(VeylorSkySpec.isValidReleaseAssetName("veylor-skyblock-mod-.jar"));
	}
}
