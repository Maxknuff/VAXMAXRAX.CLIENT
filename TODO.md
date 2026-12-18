# Checkliste: VAXMAXRAX Loader – Automatischer VeylorSky-Mod-Loader

Legende:
- `[x]` Vollständig abgeschlossen
- `[/]` In Bearbeitung
- `[ ]` Noch offen

## Aufgabenliste

- [x] **1. Bestehendes Projekt & VeylorSky-Release analysieren**
  - Bestehenden Code (`com.vax.bootstrap.*`, `VAXMAXRAXCLIENT`, `build.gradle`, `fabric.mod.json`) gesichtet.
  - Echtes GitHub-Release `https://api.github.com/repos/Maxknuff/VAXMAXRAX.MOD/releases/latest` (`v1.0.0`, Asset `veylor-skyblock-mod-1.0.0.jar`, SHA-256-Digest) und `fabric.mod.json` der Mod (`id: veylorsky`, `fabricloader >=0.20.1`, `minecraft ~26.3`, `java >=25`, `fabric-api *`, `suggests.modmenu *`) geprüft.
- [x] **2. Feste VeylorSky-Konfiguration & automatische Update-Quelle umsetzen**
  - Feste Konstanten in `VeylorSkySpec` definiert (`Maxknuff/VAXMAXRAX.MOD`, `veylorsky`, `veylor-skyblock-mod-<version>.jar`, Mindestanforderungen).
  - Einstellungs-/Deaktivierungsoptionen entfernt und durch internen Zustandsspeicher (`veylorsky-state.json`) ersetzt.
  - Asset-Auswahl in `GithubReleases` / `GithubRemoteModSource` auf `veylor-skyblock-mod-<version>.jar` eingeschränkt und `-sources.jar` (sowie `-javadoc.jar`, `-dev.jar`, `-shadow.jar`) ausdrücklich ausgeschlossen.
- [x] **3. Kompatibilitätsprüfung & JAR-Validierung implementieren**
  - `FabricVersionPredicate` für Fabric-Versionsbereiche (`~`, `^`, `>=`, `<=`, `>`, `<`, `=`, `.x`, `*`, Arrays) umgesetzt.
  - `FabricModFiles` erweitert: `id == "veylorsky"`, `version`, `depends`, `breaks`, `entrypoints` und Vorhandensein referenzierter Mixin-Configs in der JAR prüfen.
  - `CompatibilityChecker` + `RuntimeEnvironment` + `FabricLoaderBridge` implementiert (Minecraft `26.3`, Fabric Loader `>= 0.20.1`, Java `>= 25`, Fabric API `>= 0.169.4+26.3`, optional Mod Menu).
- [x] **4. Sichere Update-Pipeline, Backup-System & Bootstrapper anpassen**
  - `ModUpdater`: Download nach `staging/`, SHA-256-Prüfung, Kompatibilitätsprüfung, Backup der vorherigen funktionierenden Version nach `backup/`, automatische Backup-Wiederherstellung bei fehlender aktiver JAR, keine unnötigen Downloads bei gleicher Version.
  - `LoaderPreLaunch`, `JvmRelauncher`, `BootstrapMain` und `ApplyPendingMain` auf `veylor-skyblock-mod-<version>.jar` und Pre-Launch-Integration abgestimmt.
  - `VAXMAXRAXCLIENT` und `fabric.mod.json` auf VeylorSky-Loader aktualisiert.
- [x] **5. Automatisierte Tests schreiben & ausführen**
  - 9 JUnit-5-Tests über 7 Test-Klassen (`VeylorSkySpecTest`, `FabricVersionPredicateTest`, `CompatibilityCheckerTest`, `GithubReleasesTest`, `UrlPolicyTest`, `VersionComparatorTest`, `ModUpdaterTest`) geschrieben und erfolgreich ausgeführt.
- [x] **6. README & Installationsanleitung überarbeiten**
  - Professionelle `README.md` mit Architektur, Pre-Launch-Einrichtung für gängige Launcher (Prism/MultiMC, Modrinth, CLI), Drop-in-Modus, Kompatibilitäts-/Backup-/Sicherheitsmechanismus und Fehlerbehebung verfasst.
- [x] **7. Gesamtbuild & CLI-/JAR-Verifikation**
  - `./gradlew test build` und realer E2E-Smoke-Test mit `build/libs/vaxmaxraxclient-1.0.0.jar` gegen `Maxknuff/VAXMAXRAX.MOD` erfolgreich durchgeführt.

---

## Fortschrittsprotokoll

### Schritt 1 – Analyse abgeschlossen
1. **Was wurde implementiert?** Projektanalyse, Sichtung des bestehenden Bootstrappers und Prüfung des echten `Maxknuff/VAXMAXRAX.MOD`-Releases (`v1.0.0`).
2. **Was funktioniert bereits?** Bestehender Grund-Build, `UrlPolicy`, `Sha256`, `VersionComparator`, `HttpTransfers`, `JvmRelauncher`.
3. **Was fehlt noch?** Spezialisierung auf `veylorsky`, Kompatibilitätsprüfung, Backup-System, Tests und README.
4. **Welche Fehler wurden behoben?** Festgestellt, dass `veylor-skyblock-mod-1.0.0.jar` über das `digest`-Feld der GitHub Release API (`sha256:...`) verifiziert wird und `"fabric-api": "*"` in `fabric.mod.json` deklariert.
5. **Welche Tests waren erfolgreich?** Basis-Testsuite (6 Tests) vor dem Umbau.

### Schritt 2 – Implementierung, Tests, Build & E2E-Verifikation abgeschlossen
1. **Was wurde implementiert?**
   - `VeylorSkySpec`, reiner Zustandsspeicher `LoaderConfig` (`veylorsky-state.json` ohne Deaktivierungs-/Auswahloptionen), strenge Asset-Filterung in `GithubReleases` / `GithubRemoteModSource`.
   - `FabricVersionPredicate`, `FabricModFiles.inspectVeylorSky`, `RuntimeEnvironment` (reines JDK ohne Fabric-Klassenabhängigkeit im Standalone-Modus), `FabricLoaderBridge`, `CompatibilityChecker`.
   - Erweiterter `ModUpdater` mit `backup/`-Sicherung, automatischer Backup-Wiederherstellung, `staging/`-Prüfung und Windows-`pending/`-Übergabe sowie aktualisierte `BootstrapMain`, `LoaderPreLaunch`, `ApplyPendingMain`, `VAXMAXRAXCLIENT`, `fabric.mod.json` und `README.md`.
2. **Was funktioniert bereits?**
   - Vollständiger automatischer Download, SHA-256-Prüfung, Fabric-Kompatibilitätsprüfung (`MC 26.3`, `Fabric Loader >= 0.20.1`, `Java >= 25`, `Fabric API >= 0.169.4+26.3`), `-sources.jar`-Ausschluss, Backup-Verwaltung und reguläre Bereitstellung im `mods/`-Ordner vor Fabric-Mod-Erkennung.
3. **Was fehlt noch?** Nichts – alle Anforderungen sind umgesetzt und verifiziert (optional nur noch `git push` auf GitHub, falls gewünscht).
4. **Welche Fehler wurden behoben?**
   - Entkopplung von `RuntimeEnvironment` und `FabricLoaderBridge`, damit `java -jar vaxmaxraxclient-1.0.0.jar` eigenständig ohne `fabric-loader` im Classpath startet.
   - `LoaderConfig.rememberLocalInstall` eingeführt, damit `restoreBackupIfPossible` und `applyPendingIfPossible` den Zeitstempel `lastCheckEpochMs` nicht überschreiben und den anschließenden GitHub-Update-Check nicht vorzeitig per `SKIPPED_RECENT` überspringen.
5. **Welche Tests waren erfolgreich?**
   - `./gradlew test build`: Alle 9 Tests in 7 Testsuiten bestanden (`0` fehlgeschlagen, `0` übersprungen).
   - E2E-CLI-Test mit `build/libs/vaxmaxraxclient-1.0.0.jar` gegen das echte GitHub-Release `Maxknuff/VAXMAXRAX.MOD`: `veylor-skyblock-mod-1.0.0.jar` (`203292` Bytes) heruntergeladen, SHA-256 `a7dc8c9d5584a2209558905350ff8533b11ff6253103e45c19179c72904176e5` verifiziert, Kompatibilität geprüft, installiert (`INSTALLED_NEW`) und beim zweiten Lauf ohne erneuten Download übersprungen (`SKIPPED_RECENT`).
