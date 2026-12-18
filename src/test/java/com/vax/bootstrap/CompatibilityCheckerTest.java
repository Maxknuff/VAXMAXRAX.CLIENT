package com.vax.bootstrap;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CompatibilityCheckerTest {
	@Test
	void acceptsCompatibleVeylorSkyAndRejectsIncompatibleEnvironments() {
		FabricModFiles.ModMetadata mod = new FabricModFiles.ModMetadata(
				"veylorsky",
				"1.0.0",
				"client",
				Map.of(
						"fabricloader", List.of(">=0.20.1"),
						"minecraft", List.of("~26.3"),
						"java", List.of(">=25"),
						"fabric-api", List.of("*")
				),
				Map.of(),
				Map.of("modmenu", List.of("*")),
				List.of("veylorsky.mixins.json"),
				true
		);

		RuntimeEnvironment validEnv = new RuntimeEnvironment("26.3", "0.20.1", 25, "0.169.4+26.3", "", true);
		assertDoesNotThrow(() -> CompatibilityChecker.verify(mod, validEnv));

		RuntimeEnvironment newerFabricApi = new RuntimeEnvironment("26.3.1", "0.21.0", 25, "0.172.0+26.3.1", "12.0.0", true);
		assertDoesNotThrow(() -> CompatibilityChecker.verify(mod, newerFabricApi));

		RuntimeEnvironment missingFabricApi = new RuntimeEnvironment("26.3", "0.20.1", 25, "", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, missingFabricApi));

		RuntimeEnvironment oldFabricApi = new RuntimeEnvironment("26.3", "0.20.1", 25, "0.160.0+26.3", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, oldFabricApi));

		RuntimeEnvironment wrongMcSuffixFabricApi = new RuntimeEnvironment("26.3", "0.20.1", 25, "0.170.0+26.1", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, wrongMcSuffixFabricApi));

		RuntimeEnvironment wrongMc = new RuntimeEnvironment("26.2", "0.20.1", 25, "0.169.4+26.3", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, wrongMc));

		RuntimeEnvironment oldLoader = new RuntimeEnvironment("26.3", "0.19.9", 25, "0.169.4+26.3", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, oldLoader));

		RuntimeEnvironment oldJava = new RuntimeEnvironment("26.3", "0.20.1", 21, "0.169.4+26.3", "", true);
		assertThrows(CompatibilityChecker.IncompatibleModException.class, () -> CompatibilityChecker.verify(mod, oldJava));

		FabricModFiles.ModMetadata modRequiringFutureApi = new FabricModFiles.ModMetadata(
				"veylorsky",
				"2.0.0",
				"client",
				Map.of(
						"fabricloader", List.of(">=0.20.1"),
						"minecraft", List.of("~26.3"),
						"java", List.of(">=25"),
						"fabric-api", List.of(">=0.200.0+26.3")
				),
				Map.of(),
				Map.of(),
				List.of("veylorsky.mixins.json"),
				true
		);
		assertThrows(CompatibilityChecker.IncompatibleModException.class,
				() -> CompatibilityChecker.verify(modRequiringFutureApi, validEnv));
	}
}
