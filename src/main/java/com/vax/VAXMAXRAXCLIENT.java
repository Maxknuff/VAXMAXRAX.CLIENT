package com.vax;

import com.vax.bootstrap.LoaderConfig;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VAXMAXRAXCLIENT implements ModInitializer {
	public static final String MOD_ID = "vaxmaxraxclient";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LoaderConfig config = LoaderConfig.load(FabricLoader.getInstance().getGameDir());
		String modId = config.installedModId();
		if (modId.isBlank()) {
			LOGGER.info("GitHub-Mod-Loader ist aktiv. Konfiguration: {}", config.file());
			return;
		}

		if (FabricLoader.getInstance().isModLoaded(modId)) {
			LOGGER.info("Externe Mod {} {} ist regulär durch Fabric geladen.", modId, config.installedVersion());
		} else {
			LOGGER.warn("Externe Mod {} liegt bereit, ist in dieser Sitzung aber nicht geladen. Ein Neustart oder Start über den Bootstrapper lädt sie mit Mixins und Entrypoints.", modId);
		}

		if (!config.pendingVersion().isBlank()) {
			LOGGER.info("Update {} für {} ist heruntergeladen und wird nach Beenden des Spiels aktiviert.", config.pendingVersion(), modId);
		}
	}
}
