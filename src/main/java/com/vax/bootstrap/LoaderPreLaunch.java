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
		RuntimeEnvironment env = FabricLoaderBridge.currentEnvironment(loader);
		ModUpdater.UpdateResult result = ModUpdater.synchronize(gameDir, env);

		switch (result.status()) {
			case SKIPPED_RECENT, UP_TO_DATE -> {
				if (result.targetChanged() || needsReloadForUnloadedMod(loader, result)) {
					JvmRelauncher.relaunchAndExit();
				}
			}
			case INSTALLED_NEW, UPDATED_IN_PLACE -> JvmRelauncher.relaunchAndExit();
			case STAGED_PENDING -> ApplyPendingMain.registerShutdownHook(gameDir);
			case FAILED_USING_EXISTING -> {
				if (result.targetChanged() || needsReloadForUnloadedMod(loader, result)) {
					JvmRelauncher.relaunchAndExit();
				}
				Log.warn("Starte mit zuletzt funktionierender lokaler VeylorSky-Version (" + result.version() + ").");
			}
			case FAILED_NO_EXISTING -> Log.warn("Keine lokale VeylorSky-Version vorhanden: " + result.message());
		}
	}

	private static boolean needsReloadForUnloadedMod(FabricLoader loader, ModUpdater.UpdateResult result) {
		return !JvmRelauncher.isRelaunched()
				&& Files.isRegularFile(result.targetJar())
				&& !loader.isModLoaded(VeylorSkySpec.MOD_ID);
	}
}
