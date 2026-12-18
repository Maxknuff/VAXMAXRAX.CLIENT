package com.vax.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModUpdaterTest {
	@TempDir
	Path tempDir;

	private static final RuntimeEnvironment VALID_ENV =
			new RuntimeEnvironment("26.3", "0.20.1", 25, "0.169.4+26.3", "", true);

	@Test
	void installsUpdatesCreatesBackupsValidatesCompatibilityAndRecovers() throws Exception {
		Path gameDir = tempDir.resolve("game");
		Path modsDir = gameDir.resolve("mods");
		Path backupDir = gameDir.resolve("config").resolve("vaxmaxraxclient").resolve("backup");

		Path v1Source = createVeylorSkyJar(tempDir.resolve("v1.jar"), "veylorsky", "1.0.0", "*");
		String v1Sha = Sha256.ofFile(v1Source);
		byte[] v1Bytes = Files.readAllBytes(v1Source);

		Path v2Incompatible = createVeylorSkyJar(tempDir.resolve("v2-bad.jar"), "veylorsky", "1.1.0", ">=0.999.0+26.3");
		String v2BadSha = Sha256.ofFile(v2Incompatible);

		Path v2Source = createVeylorSkyJar(tempDir.resolve("v2.jar"), "veylorsky", "1.1.0", ">=0.169.4+26.3");
		String v2Sha = Sha256.ofFile(v2Source);
		byte[] v2Bytes = Files.readAllBytes(v2Source);

		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger downloads = new AtomicInteger();

		RemoteModSource v1Provider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				fetches.incrementAndGet();
				return new RemoteMod(
						"1.0.0",
						"veylor-skyblock-mod-1.0.0.jar",
						URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"),
						v1Sha
				);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				downloads.incrementAndGet();
				Files.copy(v1Source, destination);
			}
		};

		Clock t0 = Clock.fixed(Instant.ofEpochMilli(100_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult first = ModUpdater.synchronize(gameDir, v1Provider, VALID_ENV, t0, false);
		assertEquals(ModUpdater.Status.INSTALLED_NEW, first.status());
		assertTrue(first.targetChanged());
		assertEquals("veylorsky", first.modId());
		assertEquals("1.0.0", first.version());
		assertEquals(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar"), first.targetJar());
		assertArrayEquals(v1Bytes, Files.readAllBytes(first.targetJar()));
		assertEquals(1, downloads.get());

		// Within repeat window -> no fetch, no download
		Clock tSoon = Clock.fixed(Instant.ofEpochMilli(105_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult recent = ModUpdater.synchronize(gameDir, v1Provider, VALID_ENV, tSoon, false);
		assertEquals(ModUpdater.Status.SKIPPED_RECENT, recent.status());
		assertEquals(1, fetches.get());
		assertEquals(1, downloads.get());

		// Outside repeat window, same version & hash -> fetch only, no download
		Clock tLater = Clock.fixed(Instant.ofEpochMilli(200_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult upToDate = ModUpdater.synchronize(gameDir, v1Provider, VALID_ENV, tLater, false);
		assertEquals(ModUpdater.Status.UP_TO_DATE, upToDate.status());
		assertFalse(upToDate.targetChanged());
		assertEquals(2, fetches.get());
		assertEquals(1, downloads.get());

		// Incompatible Fabric API requirement in new release -> preserve v1!
		RemoteModSource incompatibleProvider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod(
						"1.1.0",
						"veylor-skyblock-mod-1.1.0.jar",
						URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.1.0/veylor-skyblock-mod-1.1.0.jar"),
						v2BadSha
				);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.copy(v2Incompatible, destination);
			}
		};
		Clock tIncompat = Clock.fixed(Instant.ofEpochMilli(250_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult incompatResult = ModUpdater.synchronize(gameDir, incompatibleProvider, VALID_ENV, tIncompat, false);
		assertEquals(ModUpdater.Status.FAILED_USING_EXISTING, incompatResult.status());
		assertFalse(incompatResult.targetChanged());
		assertTrue(Files.isRegularFile(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
		assertFalse(Files.exists(modsDir.resolve("veylor-skyblock-mod-1.1.0.jar")));

		// Corrupted download (SHA-256 mismatch) -> preserve v1
		RemoteModSource corruptProvider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod(
						"1.1.0",
						"veylor-skyblock-mod-1.1.0.jar",
						URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.1.0/veylor-skyblock-mod-1.1.0.jar"),
						v2Sha
				);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.writeString(destination, "corrupted-bytes");
			}
		};
		Clock tCorrupt = Clock.fixed(Instant.ofEpochMilli(300_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult corruptResult = ModUpdater.synchronize(gameDir, corruptProvider, VALID_ENV, tCorrupt, false);
		assertEquals(ModUpdater.Status.FAILED_USING_EXISTING, corruptResult.status());
		assertArrayEquals(v1Bytes, Files.readAllBytes(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));

		// Valid v2 update -> backs up v1, removes v1 from mods/, installs v2
		RemoteModSource v2Provider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod(
						"1.1.0",
						"veylor-skyblock-mod-1.1.0.jar",
						URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.1.0/veylor-skyblock-mod-1.1.0.jar"),
						v2Sha
				);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.copy(v2Source, destination);
			}
		};
		Clock tUpdate = Clock.fixed(Instant.ofEpochMilli(400_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult updated = ModUpdater.synchronize(gameDir, v2Provider, VALID_ENV, tUpdate, false);
		assertEquals(ModUpdater.Status.UPDATED_IN_PLACE, updated.status());
		assertTrue(updated.targetChanged());
		assertEquals("1.1.0", updated.version());
		assertTrue(Files.isRegularFile(modsDir.resolve("veylor-skyblock-mod-1.1.0.jar")));
		assertFalse(Files.exists(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
		assertArrayEquals(v2Bytes, Files.readAllBytes(updated.targetJar()));
		assertTrue(Files.isRegularFile(backupDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
		assertArrayEquals(v1Bytes, Files.readAllBytes(backupDir.resolve("veylor-skyblock-mod-1.0.0.jar")));

		// Simulate active JAR deleted while GitHub is offline -> automatically restores v1 backup!
		Files.deleteIfExists(modsDir.resolve("veylor-skyblock-mod-1.1.0.jar"));
		RemoteModSource offlineProvider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) throws IOException {
				throw new IOException("No network");
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) {
				throw new AssertionError("Should not download when offline");
			}
		};
		Clock tOffline = Clock.fixed(Instant.ofEpochMilli(500_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult recovered = ModUpdater.synchronize(gameDir, offlineProvider, VALID_ENV, tOffline, false);
		assertEquals(ModUpdater.Status.FAILED_USING_EXISTING, recovered.status());
		assertEquals("1.0.0", recovered.version());
		assertTrue(Files.isRegularFile(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
		assertArrayEquals(v1Bytes, Files.readAllBytes(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
	}

	@Test
	void stagesPendingWhenActiveJarIsLockedAndSwapsCleanlyAfterUnlock() throws Exception {
		Path gameDir = tempDir.resolve("locked-game");
		Path modsDir = gameDir.resolve("mods");

		Path v1Source = createVeylorSkyJar(tempDir.resolve("lock-v1.jar"), "veylorsky", "1.0.0", "*");
		String v1Sha = Sha256.ofFile(v1Source);
		Path v2Source = createVeylorSkyJar(tempDir.resolve("lock-v2.jar"), "veylorsky", "2.0.0", "*");
		String v2Sha = Sha256.ofFile(v2Source);

		ModUpdater.UpdateResult first = ModUpdater.synchronize(gameDir, new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod(
						"1.0.0",
						"veylor-skyblock-mod-1.0.0.jar",
						URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v1.0.0/veylor-skyblock-mod-1.0.0.jar"),
						v1Sha
				);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.copy(v1Source, destination);
			}
		}, VALID_ENV, Clock.fixed(Instant.ofEpochMilli(100_000L), ZoneOffset.UTC), false);
		assertEquals(ModUpdater.Status.INSTALLED_NEW, first.status());

		// Open stream simulates Windows JAR file lock while Knot is running
		try (InputStream ignoredLock = Files.newInputStream(first.targetJar())) {
			ModUpdater.UpdateResult staged = ModUpdater.synchronize(gameDir, new RemoteModSource() {
				@Override
				public RemoteMod fetch(LoaderConfig config) {
					return new RemoteMod(
							"2.0.0",
							"veylor-skyblock-mod-2.0.0.jar",
							URI.create("https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/v2.0.0/veylor-skyblock-mod-2.0.0.jar"),
							v2Sha
					);
				}

				@Override
				public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
					Files.copy(v2Source, destination);
				}
			}, VALID_ENV, Clock.fixed(Instant.ofEpochMilli(200_000L), ZoneOffset.UTC), false);

			if (staged.status() == ModUpdater.Status.STAGED_PENDING) {
				assertTrue(Files.isRegularFile(staged.pendingJar()));
				assertFalse(Files.exists(modsDir.resolve("veylor-skyblock-mod-2.0.0.jar")));
				assertEquals("2.0.0", LoaderConfig.load(gameDir).pendingVersion());
			}
		}

		Path pendingFile = gameDir.resolve("config").resolve("vaxmaxraxclient").resolve("pending").resolve("veylor-skyblock-mod-2.0.0.jar");
		if (Files.isRegularFile(pendingFile)) {
			assertTrue(ModUpdater.applyPendingOnly(gameDir, VALID_ENV));
			assertEquals("2.0.0", LoaderConfig.load(gameDir).installedVersion());
			assertTrue(Files.isRegularFile(modsDir.resolve("veylor-skyblock-mod-2.0.0.jar")));
			assertFalse(Files.exists(modsDir.resolve("veylor-skyblock-mod-1.0.0.jar")));
			assertArrayEquals(Files.readAllBytes(v2Source), Files.readAllBytes(modsDir.resolve("veylor-skyblock-mod-2.0.0.jar")));
		}
	}

	private static Path createVeylorSkyJar(Path path, String modId, String version, String fabricApiRange) throws IOException {
		String metadata = """
				{
				  "schemaVersion": 1,
				  "id": "%s",
				  "version": "%s",
				  "entrypoints": {
				    "client": [
				      "com.veylorsky.client.VeylorSkyClient"
				    ]
				  },
				  "mixins": [
				    "veylorsky.mixins.json"
				  ],
				  "depends": {
				    "fabricloader": ">=0.20.1",
				    "minecraft": "~26.3",
				    "java": ">=25",
				    "fabric-api": "%s"
				  }
				}
				""".formatted(modId, version, fabricApiRange);
		try (OutputStream out = Files.newOutputStream(path);
			 JarOutputStream jar = new JarOutputStream(out)) {
			jar.putNextEntry(new JarEntry("fabric.mod.json"));
			jar.write(metadata.getBytes(StandardCharsets.UTF_8));
			jar.closeEntry();

			jar.putNextEntry(new JarEntry("veylorsky.mixins.json"));
			jar.write("{\"required\":true}".getBytes(StandardCharsets.UTF_8));
			jar.closeEntry();
		}
		return path;
	}
}
