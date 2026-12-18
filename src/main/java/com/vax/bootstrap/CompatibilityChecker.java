package com.vax.bootstrap;

import java.util.List;
import java.util.Map;

final class CompatibilityChecker {
	private CompatibilityChecker() {
	}

	static void verify(FabricModFiles.ModMetadata mod, RuntimeEnvironment env) throws IncompatibleModException {
		if (!VeylorSkySpec.MOD_ID.equals(mod.id())) {
			throw new IncompatibleModException("Unerwartete Mod-ID: " + mod.id());
		}

		// 1. Java >= 25 + mod.depends["java"]
		if (env.javaFeatureVersion() < VeylorSkySpec.REQUIRED_MIN_JAVA) {
			throw new IncompatibleModException("Java " + env.javaFeatureVersion() + " wird verwendet, benötigt wird mindestens Java " + VeylorSkySpec.REQUIRED_MIN_JAVA + ".");
		}
		checkPredicate(mod.depends().get("java"), Integer.toString(env.javaFeatureVersion()), "Java");

		// 2. Minecraft 26.3 + mod.depends["minecraft"]
		if (!FabricVersionPredicate.matches("~" + VeylorSkySpec.REQUIRED_MIN_MC, env.minecraftVersion())) {
			throw new IncompatibleModException("Minecraft-Version " + env.minecraftVersion() + " ist nicht kompatibel mit ~" + VeylorSkySpec.REQUIRED_MIN_MC + ".");
		}
		checkPredicate(mod.depends().get("minecraft"), env.minecraftVersion(), "Minecraft");

		// 3. Fabric Loader >= 0.20.1 + mod.depends["fabricloader"]
		if (env.fabricLoaderVersion().isBlank() || !FabricVersionPredicate.matches(">=" + VeylorSkySpec.REQUIRED_MIN_LOADER, env.fabricLoaderVersion())) {
			throw new IncompatibleModException("Fabric Loader " + env.fabricLoaderVersion() + " erfüllt nicht >=" + VeylorSkySpec.REQUIRED_MIN_LOADER + ".");
		}
		checkPredicate(mod.depends().get("fabricloader"), env.fabricLoaderVersion(), "Fabric Loader");

		// 4. Fabric API >= 0.169.4+26.3 + mod.depends["fabric-api"] / ["fabric"]
		List<String> fabricApiDep = mod.depends().containsKey("fabric-api")
				? mod.depends().get("fabric-api")
				: mod.depends().get("fabric");

		if (env.fabricApiVersion().isBlank()) {
			if (env.insideFabricLoader() || (fabricApiDep != null && !fabricApiDep.isEmpty())) {
				throw new IncompatibleModException(
						"Fabric API (>= " + VeylorSkySpec.REQUIRED_MIN_FABRIC_API + ") wurde in der Instanz nicht gefunden."
				);
			}
		} else {
			if (!isCompatibleFabricApi(env.fabricApiVersion(), env.minecraftVersion())) {
				throw new IncompatibleModException(
						"Installierte Fabric API (" + env.fabricApiVersion() + ") ist inkompatibel; benötigt wird mindestens "
								+ VeylorSkySpec.REQUIRED_MIN_FABRIC_API + " für Minecraft " + VeylorSkySpec.REQUIRED_MIN_MC + "."
				);
			}
			checkPredicate(fabricApiDep, env.fabricApiVersion(), "Fabric API");
		}

		// 5. Optional Mod Menu: prüfen falls installiert
		if (!env.modMenuVersion().isBlank()) {
			checkPredicate(mod.depends().get("modmenu"), env.modMenuVersion(), "Mod Menu");
		}

		// 6. Breaks-Prüfung gegen bekannte Laufzeitkomponenten
		checkBreaks(mod.breaks(), env);
	}

	private static boolean isCompatibleFabricApi(String fabricApiVersion, String minecraftVersion) {
		if (!FabricVersionPredicate.matches(">=" + VeylorSkySpec.REQUIRED_MIN_FABRIC_API, fabricApiVersion)) {
			return false;
		}
		int plus = fabricApiVersion.indexOf('+');
		if (plus >= 0) {
			String mcSuffix = fabricApiVersion.substring(plus + 1).trim();
			if (!mcSuffix.isEmpty() && !FabricVersionPredicate.matches("~" + VeylorSkySpec.REQUIRED_MIN_MC, mcSuffix)) {
				return false;
			}
		}
		return FabricVersionPredicate.matches("~" + VeylorSkySpec.REQUIRED_MIN_MC, minecraftVersion);
	}

	private static void checkPredicate(List<String> predicates, String actualVersion, String componentName) throws IncompatibleModException {
		if (predicates == null || predicates.isEmpty()) {
			return;
		}
		if (!FabricVersionPredicate.matchesAny(predicates, actualVersion)) {
			throw new IncompatibleModException(
					"Inkompatible " + componentName + "-Version: installiert ist '" + actualVersion
							+ "', VeylorSky verlangt " + String.join(" oder ", predicates) + "."
			);
		}
	}

	private static void checkBreaks(Map<String, List<String>> breaks, RuntimeEnvironment env) throws IncompatibleModException {
		if (breaks == null || breaks.isEmpty()) {
			return;
		}
		checkNotBreaking(breaks.get("minecraft"), env.minecraftVersion(), "Minecraft");
		checkNotBreaking(breaks.get("fabricloader"), env.fabricLoaderVersion(), "Fabric Loader");
		if (!env.fabricApiVersion().isBlank()) {
			checkNotBreaking(breaks.get("fabric-api"), env.fabricApiVersion(), "Fabric API");
		}
		if (!env.modMenuVersion().isBlank()) {
			checkNotBreaking(breaks.get("modmenu"), env.modMenuVersion(), "Mod Menu");
		}
	}

	private static void checkNotBreaking(List<String> predicates, String actualVersion, String componentName) throws IncompatibleModException {
		if (predicates != null && !predicates.isEmpty() && FabricVersionPredicate.matchesAny(predicates, actualVersion)) {
			throw new IncompatibleModException(
					"VeylorSky markiert installierte " + componentName + "-Version (" + actualVersion + ") als inkompatibel (breaks)."
			);
		}
	}

	static final class IncompatibleModException extends Exception {
		IncompatibleModException(String message) {
			super(message);
		}
	}
}
