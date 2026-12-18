package com.vax;

import com.vax.bootstrap.LoaderConfig;
import com.vax.bootstrap.VeylorSkySpec;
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
		FabricLoader loader = FabricLoader.getInstance();

		if (loader.isModLoaded(VeylorSkySpec.MOD_ID)) {
			String loadedVersion = loader.getModContainer(VeylorSkySpec.MOD_ID)
					.map(mod -> mod.getMetadata().getVersion().getFriendlyString())
					.orElse(config.installedVersion());
			LOGGER.info("{} ({}) {} ist regulär durch Fabric geladen.",
					VeylorSkySpec.MOD_NAME, VeylorSkySpec.MOD_ID, loadedVersion);
		} else {
			LOGGER.warn("{} ({}) ist in dieser Sitzung noch nicht geladen. Prüfe Internetverbindung und Fabric API (>= {}).",
					VeylorSkySpec.MOD_NAME, VeylorSkySpec.MOD_ID, VeylorSkySpec.REQUIRED_MIN_FABRIC_API);
		}

		if (!config.pendingVersion().isBlank()) {
			LOGGER.info("VeylorSky-Update {} ({}) liegt bereit und wird beim Beenden von Minecraft übernommen.",
					config.pendingVersion(), config.pendingFileName());
		}
	}
}
