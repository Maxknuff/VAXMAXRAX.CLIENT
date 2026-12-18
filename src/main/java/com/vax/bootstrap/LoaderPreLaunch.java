package com.vax.bootstrap;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

import java.nio.file.Files;
import java.nio.file.Path;

public final class LoaderPreLaunch implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		if (Boolean.getBoolean("vaxmaxrax.skipPreLaunch")) {
			return;
		}

		FabricLoader loader = FabricLoader.getInstance();
		Path gameDir = loader.getGameDir();
		ModUpdater.UpdateResult result = ModUpdater.synchronize(gameDir);

		switch (result.status()) {
			case NOT_CONFIGURED -> Log.info(result.message());
			case SKIPPED_RECENT, UP_TO_DATE, UPDATES_DISABLED -> {
				if (result.targetChanged() || needsReloadForUnloadedMod(loader, result)) {
					JvmRelauncher.relaunchAndExit();
				}
			}
			case INSTALLED_NEW, UPDATED_IN_PLACE -> JvmRelauncher.relaunchAndExit();
			case STAGED_PENDING -> ApplyPendingMain.registerShutdownHook(gameDir);
			case FAILED_USING_EXISTING -> Log.warn("Starte mit zuletzt funktionierender lokaler Mod-Version (" + result.version() + ").");
			case FAILED_NO_EXISTING -> Log.warn("Keine lokale Fallback-Mod vorhanden: " + result.message());
		}
	}

	private static boolean needsReloadForUnloadedMod(FabricLoader loader, ModUpdater.UpdateResult result) {
		return !JvmRelauncher.isRelaunched()
				&& Files.isRegularFile(result.targetJar())
				&& !result.modId().isBlank()
				&& !loader.isModLoaded(result.modId());
	}
}
