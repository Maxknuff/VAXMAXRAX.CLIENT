# Entwicklungs-Checkliste: VAXMAXRAX.CLIENT (GitHub-Mod-Loader für Fabric 26.3)

Dieses Dokument hält den aktuellen Stand und alle offenen Arbeitsschritte fest.

## Analyse-Ergebnisse
- **Minecraft / Fabric:** `26.3`, `fabric-loader:0.20.1`, `fabric-api:0.169.4+26.3`, `fabric-loom:1.20-SNAPSHOT`, Java `25`.
- **Technischer Hintergrund (Fabric Loader `0.20.1`):**
  - `Knot.init(String[])` führt `FabricLoaderImpl.load()` (`ModDiscoverer` für `mods/`, Classpath, `-Dfabric.addMods`) und `freeze()` sowie `FabricMixinBootstrap.init()` und `initializeTransformers()` **vor** dem `preLaunch`-Entrypoint aus.
  - Eine JAR, die erst während `preLaunch` heruntergeladen wird, kann in derselben `Knot`-Instanz nicht mehr regulär über `ModDiscoverer`/Mixins eingebunden werden.
- **Lösungsarchitektur:**
  1. **Automatischer Drop-in-Modus (`LoaderPreLaunch` via `preLaunch`):**
     - Prüft beim Start auf Updates im konfigurierten GitHub-Repository (HTTPS, URL-Whitelist, SHA-256, `fabric.mod.json`-Prüfung).
     - Wenn `mods/vaxmaxrax-remote.jar` frisch installiert oder direkt aktualisiert wurde und in dieser JVM noch nicht geladen ist, startet der Bootstrapper automatisch einen sauberen Child-JVM-Relaunch (mit `@argfile`, identischem Classpath, JVM- und Spiel-Argumenten, Guard `-Dvaxmaxrax.relaunched=true`, `inheritIO` + Exit-Code-Weitergabe), sodass Fabric die externe Mod vollständig mit Mixins, Entrypoints und Abhängigkeiten lädt.
     - Falls eine bereits geladene JAR unter Windows durch den aktuellen Prozess gesperrt ist, wird das Update sicher nach `config/vaxmaxraxclient/pending/` gelegt und beim Beenden über einen Shutdown-Hook (`ApplyPendingMain`) atomar nach `mods/vaxmaxrax-remote.jar` verschoben.
  2. **Vorgeschalteter Bootstrapper-Modus (`BootstrapMain` als `Main-Class`):**
     - Kann direkt als Pre-Launch-Wrapper (`java -jar mods/vaxmaxraxclient.jar --gameDir <pfad>`) oder als vorgeschalteter Launcher-Wrapper (`--launch ...`) genutzt werden.
     - Aktualisiert `mods/vaxmaxrax-remote.jar` noch **vor** dem Start von `Knot` (ohne Dateisperren und ohne Relaunch).

## Aufgabenliste

- [x] **1. Projektstruktur & Fabric-Loader analysiert**
  - Bestehende `com.vax.bootstrap`-Klassen gesichtet (`LoaderConfig`, `GithubReleases`, `GithubRemoteModSource`, `HttpTransfers`, `Json`, `Sha256`, `UrlPolicy`, `VersionComparator`, `FabricModFiles`, `GameDirs`, `Log`).
  - `Knot.init`, `FabricLoaderImpl.setup`, `ModDiscoverer` und `ArgumentModCandidateFinder` in `fabric-loader-0.20.1` geprüft.
- [x] **2. Bestehende Bootstrap-Klassen vervollständigen & Fehler beheben**
  - `LoaderConfig` für `com.vax.VAXMAXRAXCLIENT` zugänglich machen (`public`) und optionale Standardwerte (`vaxmaxrax-defaults.json` / System-Properties) unterstützen.
  - Token-Weitergabe beim Asset-Download in `RemoteModSource` / `GithubRemoteModSource` korrigieren (`config.githubToken()` statt nur Env-Var).
  - Sichere Update-Orchestrierung (`ModUpdater`) implementieren: Staging-Verzeichnis, SHA-256-Validierung, `fabric.mod.json`-Prüfung, Schutz der letzten funktionierenden JAR bei Offline-/Download-/Hash-Fehlern, `pending`-Mechanismus bei Dateisperre.
- [x] **3. Bootstrapper-Einstiegspunkte implementieren**
  - `LoaderPreLaunch` (`PreLaunchEntrypoint`) mit Update-Check, `pending`-Verarbeitung und transparentem Child-JVM-Relaunch (`JvmRelauncher`) implementieren.
  - `BootstrapMain` (Standalone-Wrapper / `Main-Class` in `MANIFEST.MF`) + `ApplyPendingMain` (sicheres Anwenden gesperrter Windows-Updates nach Prozessende) implementieren.
  - `VAXMAXRAXCLIENT` (`ModInitializer`) und `VAXMAXRAXCLIENTClient` (`ClientModInitializer`) abrunden.
- [x] **4. Build-Konfiguration & Metadaten prüfen**
  - `build.gradle` (`Main-Class`, JUnit-Tests aktivieren) und `fabric.mod.json` prüfen.
- [x] **5. Automatisierte Tests schreiben & ausführen**
  - Unit-Tests für `VersionComparator`, `UrlPolicy`, `GithubReleases`, `Sha256`, `LoaderConfig` und `ModUpdater` (inkl. Offline-, Hash-Mismatch- und Update-Szenarien mit Mock-`RemoteModSource`).
- [x] **6. Vollständige Dokumentation erstellen**
  - `README.md` auf Deutsch mit Architektur-Erklärung, Installationsanleitung (Drop-in & Pre-Launch-Wrapper), Konfigurationsoptionen (`loader.json`), SHA-256-Release-Anforderungen und Fehlerbehebung.
- [x] **7. Build & Tests verifizieren**
  - `./gradlew test` und `./gradlew build` ohne Fehler ausführen und Ergebnis-JAR prüfen.
