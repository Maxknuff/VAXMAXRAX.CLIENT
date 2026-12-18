package com.vax.bootstrap;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.util.Optional;

final class FabricLoaderBridge {
	private FabricLoaderBridge() {
	}

	static RuntimeEnvironment currentEnvironment(FabricLoader loader) {
		String mc = versionOf(loader, "minecraft").orElse(loader.getRawGameVersion());
		String fl = versionOf(loader, "fabricloader").orElse("");
		String fabricApi = versionOf(loader, "fabric-api")
				.or(() -> versionOf(loader, "fabric"))
				.orElse("");
		String modMenu = versionOf(loader, "modmenu").orElse("");
		return new RuntimeEnvironment(
				mc,
				fl,
				Runtime.version().feature(),
				fabricApi,
				modMenu,
				true
		);
	}

	private static Optional<String> versionOf(FabricLoader loader, String modId) {
		return loader.getModContainer(modId)
				.map(ModContainer::getMetadata)
				.map(meta -> meta.getVersion().getFriendlyString());
	}
}
