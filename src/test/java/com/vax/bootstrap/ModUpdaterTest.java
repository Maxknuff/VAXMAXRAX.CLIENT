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

	@Test
	void installsUpdatesSkipsRedundantDownloadsAndPreservesFallbackOnErrors() throws Exception {
		Path gameDir = tempDir.resolve("game");
		LoaderConfig initial = LoaderConfig.load(gameDir);
		initial.repository("owner/my-mod");
		initial.save();

		Path v1Source = createModJar(tempDir.resolve("v1.jar"), "examplemod", "1.0.0");
		String v1Sha = Sha256.ofFile(v1Source);
		byte[] v1Bytes = Files.readAllBytes(v1Source);

		Path v2Source = createModJar(tempDir.resolve("v2.jar"), "examplemod", "1.1.0");
		String v2Sha = Sha256.ofFile(v2Source);

		AtomicInteger fetches = new AtomicInteger();
		AtomicInteger downloads = new AtomicInteger();

		RemoteModSource v1Provider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				fetches.incrementAndGet();
				return new RemoteMod("1.0.0", "example-1.0.0.jar", URI.create("https://github.com/owner/my-mod/releases/download/v1.0.0/example-1.0.0.jar"), v1Sha);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				downloads.incrementAndGet();
				Files.copy(v1Source, destination);
			}
		};

		Clock t0 = Clock.fixed(Instant.ofEpochMilli(100_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult first = ModUpdater.synchronize(gameDir, v1Provider, t0, false);
		assertEquals(ModUpdater.Status.INSTALLED_NEW, first.status());
		assertTrue(first.targetChanged());
		assertEquals("examplemod", first.modId());
		assertEquals("1.0.0", first.version());
		assertArrayEquals(v1Bytes, Files.readAllBytes(first.targetJar()));
		assertEquals(1, downloads.get());

		// Within repeat window -> no fetch, no download
		Clock tSoon = Clock.fixed(Instant.ofEpochMilli(105_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult recent = ModUpdater.synchronize(gameDir, v1Provider, tSoon, false);
		assertEquals(ModUpdater.Status.SKIPPED_RECENT, recent.status());
		assertEquals(1, fetches.get());
		assertEquals(1, downloads.get());

		// Outside repeat window, same version & hash -> fetch only, no download
		Clock tLater = Clock.fixed(Instant.ofEpochMilli(200_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult upToDate = ModUpdater.synchronize(gameDir, v1Provider, tLater, false);
		assertEquals(ModUpdater.Status.UP_TO_DATE, upToDate.status());
		assertFalse(upToDate.targetChanged());
		assertEquals(2, fetches.get());
		assertEquals(1, downloads.get());

		// Corrupted download (hash mismatch) -> must NOT overwrite v1
		RemoteModSource corruptProvider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod("1.1.0", "example-1.1.0.jar", URI.create("https://github.com/owner/my-mod/releases/download/v1.1.0/example-1.1.0.jar"), v2Sha);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.writeString(destination, "corrupted-bytes");
			}
		};

		Clock tCorrupt = Clock.fixed(Instant.ofEpochMilli(300_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult corruptResult = ModUpdater.synchronize(gameDir, corruptProvider, tCorrupt, false);
		assertEquals(ModUpdater.Status.FAILED_USING_EXISTING, corruptResult.status());
		assertFalse(corruptResult.targetChanged());
		assertArrayEquals(v1Bytes, Files.readAllBytes(first.targetJar()));

		// Offline error -> must preserve v1
		RemoteModSource offlineProvider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) throws IOException {
				throw new IOException("No network");
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) {
				throw new AssertionError("Should not download when fetch fails");
			}
		};
		Clock tOffline = Clock.fixed(Instant.ofEpochMilli(400_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult offlineResult = ModUpdater.synchronize(gameDir, offlineProvider, tOffline, false);
		assertEquals(ModUpdater.Status.FAILED_USING_EXISTING, offlineResult.status());
		assertArrayEquals(v1Bytes, Files.readAllBytes(first.targetJar()));

		// Valid v2 update -> replaces v1
		RemoteModSource v2Provider = new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod("1.1.0", "example-1.1.0.jar", URI.create("https://github.com/owner/my-mod/releases/download/v1.1.0/example-1.1.0.jar"), v2Sha);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.copy(v2Source, destination);
			}
		};
		Clock tUpdate = Clock.fixed(Instant.ofEpochMilli(500_000L), ZoneOffset.UTC);
		ModUpdater.UpdateResult updated = ModUpdater.synchronize(gameDir, v2Provider, tUpdate, false);
		assertEquals(ModUpdater.Status.UPDATED_IN_PLACE, updated.status());
		assertTrue(updated.targetChanged());
		assertEquals("1.1.0", updated.version());
		assertArrayEquals(Files.readAllBytes(v2Source), Files.readAllBytes(updated.targetJar()));
	}

	@Test
	void stagesPendingWhenTargetJarIsLockedAndAppliesAfterUnlock() throws Exception {
		Path gameDir = tempDir.resolve("locked-game");
		LoaderConfig initial = LoaderConfig.load(gameDir);
		initial.repository("owner/my-mod");
		initial.save();

		Path v1Source = createModJar(tempDir.resolve("lock-v1.jar"), "examplemod", "1.0.0");
		String v1Sha = Sha256.ofFile(v1Source);
		Path v2Source = createModJar(tempDir.resolve("lock-v2.jar"), "examplemod", "2.0.0");
		String v2Sha = Sha256.ofFile(v2Source);

		ModUpdater.UpdateResult first = ModUpdater.synchronize(gameDir, new RemoteModSource() {
			@Override
			public RemoteMod fetch(LoaderConfig config) {
				return new RemoteMod("1.0.0", "example-1.0.0.jar", URI.create("https://github.com/owner/my-mod/releases/download/v1.0.0/example-1.0.0.jar"), v1Sha);
			}

			@Override
			public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
				Files.copy(v1Source, destination);
			}
		}, Clock.fixed(Instant.ofEpochMilli(100_000L), ZoneOffset.UTC), false);
		assertEquals(ModUpdater.Status.INSTALLED_NEW, first.status());

		// Hold file open to simulate Windows JAR lock during active JVM
		try (InputStream lock = Files.newInputStream(first.targetJar())) {
			ModUpdater.UpdateResult staged = ModUpdater.synchronize(gameDir, new RemoteModSource() {
				@Override
				public RemoteMod fetch(LoaderConfig config) {
					return new RemoteMod("2.0.0", "example-2.0.0.jar", URI.create("https://github.com/owner/my-mod/releases/download/v2.0.0/example-2.0.0.jar"), v2Sha);
				}

				@Override
				public void download(RemoteMod mod, LoaderConfig config, Path destination) throws IOException {
					Files.copy(v2Source, destination);
				}
			}, Clock.fixed(Instant.ofEpochMilli(200_000L), ZoneOffset.UTC), false);

			// On Windows the open handle blocks replace -> STAGED_PENDING; on POSIX it replaces in-place
			if (staged.status() == ModUpdater.Status.STAGED_PENDING) {
				assertTrue(Files.isRegularFile(staged.pendingJar()));
				assertEquals("2.0.0", LoaderConfig.load(gameDir).pendingVersion());
			}
		}

		if (Files.isRegularFile(gameDir.resolve("config").resolve("vaxmaxraxclient").resolve("pending").resolve(LoaderConfig.REMOTE_JAR))) {
			assertTrue(ModUpdater.applyPendingOnly(gameDir));
			assertEquals("2.0.0", LoaderConfig.load(gameDir).installedVersion());
			assertArrayEquals(Files.readAllBytes(v2Source), Files.readAllBytes(first.targetJar()));
		}
	}

	private static Path createModJar(Path path, String modId, String version) throws IOException {
		String metadata = """
				{
				  "schemaVersion": 1,
				  "id": "%s",
				  "version": "%s"
				}
				""".formatted(modId, version);
		try (OutputStream out = Files.newOutputStream(path);
			 JarOutputStream jar = new JarOutputStream(out)) {
			JarEntry entry = new JarEntry("fabric.mod.json");
			jar.putNextEntry(entry);
			jar.write(metadata.getBytes(StandardCharsets.UTF_8));
			jar.closeEntry();
		}
		return path;
	}
}
