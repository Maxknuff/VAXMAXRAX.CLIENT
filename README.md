# VAXMAXRAX.CLIENT – GitHub-Mod-Loader für Minecraft 26.3 (Fabric)

Ein eigenständiger Fabric-Bootstrapper für Minecraft `26.3` (`fabric-loader >= 0.20.1`, Java `25`), der beim Start automatisch die neueste Version einer Mod aus einem festgelegten GitHub-Repository lädt, per **SHA-256** verifiziert und als reguläre Fabric-Mod bereitstellt.

---

## Inhaltsverzeichnis

- [Funktionsweise & Architektur](#funktionsweise--architektur)
- [Voraussetzungen an das GitHub-Release](#voraussetzungen-an-das-github-release)
- [Installation](#installation)
- [Konfiguration (`loader.json`)](#konfiguration-loaderjson)
- [Sicherheitskonzept](#sicherheitskonzept)
- [Build & Tests](#build--tests)
- [Fehlerbehebung](#fehlerbehebung)

---

## Funktionsweise & Architektur

### Warum kein Nachladen per Reflection/Classloader?

In **Fabric Loader 0.20.1** läuft der Startvorgang in `Knot.init(String[])` in fester Reihenfolge ab:

1. `FabricLoaderImpl.load()` scannt `mods/`, Classpath und `-Dfabric.addMods` (`ModDiscoverer`) und löst Abhängigkeiten auf (`ModResolver`).
2. `FabricLoaderImpl.freeze()` friert die Mod-Liste ein.
3. `loadClassTweakers()` und `FabricMixinBootstrap.init()` registrieren Access Widener und alle Mixins.
4. Erst **danach** wird der früheste Mod-Entrypoint (`preLaunch`) ausgeführt.

Eine JAR, die erst während `preLaunch` oder `onInitialize` heruntergeladen wird, kann in derselben `Knot`-Instanz nicht mehr als vollständige Fabric-Mod mit eigenen Mixins, Entrypoints und Abhängigkeiten nachgeladen werden.

### Die Bootstrapper-Lösung von `VAXMAXRAX.CLIENT`

Die erzeugte Datei `build/libs/vaxmaxraxclient-1.0.0.jar` unterstützt zwei nahtlose Modi:

1. **Automatischer Drop-in-Modus (`LoaderPreLaunch` via `preLaunch`)**
   - Du legst `vaxmaxraxclient-1.0.0.jar` einfach in deinen `mods/`-Ordner und startest Minecraft ganz normal über deinen Launcher.
   - **Bereits aktuell / Offline:** Existiert `mods/vaxmaxrax-remote.jar` bereits in der aktuellen Version (oder bist du offline), startet Minecraft ohne Neustart direkt weiter.
   - **Erstinstallation oder direktes Update:** Wird `mods/vaxmaxrax-remote.jar` neu heruntergeladen oder direkt aktualisiert, startet `JvmRelauncher` automatisch eine saubere Child-JVM (mit `@argfile`, identischem Classpath, JVM- und Spiel-Argumenten, Guard `-Dvaxmaxrax.relaunched=true` sowie `inheritIO` und Exit-Code-Weitergabe). So erkennt Fabric die heruntergeladene JAR als echte Mod inklusive aller Mixins, Events und Abhängigkeiten.
   - **Dateisperre unter Windows bei laufender Vorversion:** Da Windows eine bereits von `Knot` geöffnete `mods/vaxmaxrax-remote.jar` während des Starts sperrt, legt `ModUpdater` ein verifiziertes Update sicher nach `config/vaxmaxraxclient/pending/vaxmaxrax-remote.jar` und `ApplyPendingMain` verschiebt sie direkt beim Beenden des Spiels atomar nach `mods/vaxmaxrax-remote.jar`.

2. **Vorgeschalteter Bootstrapper-Modus (`BootstrapMain` als `Main-Class`)**
   - Optional kannst du die JAR in Launchern wie Prism Launcher oder MultiMC als **Pre-Launch-Befehl** (noch vor dem JVM-Start von Minecraft) ausführen:
     ```bash
     java -jar "$INST_MC_DIR/mods/vaxmaxraxclient-1.0.0.jar" --gameDir "$INST_MC_DIR"
     ```
   - Da zu diesem Zeitpunkt noch kein Fabric-Prozess läuft, ist `mods/vaxmaxrax-remote.jar` niemals gesperrt und wird noch vor dem Start von `Knot` aktualisiert – ohne Child-JVM-Relaunch.
   - Alternativ startet `--launch` (optional mit `--server`) nach dem Update direkt `KnotClient` bzw. `KnotServer` im selben Prozess.

---

## Voraussetzungen an das GitHub-Release

Im konfigurierten GitHub-Repository müssen folgende Dinge im Release vorhanden sein:

1. **Mod-JAR als Release-Asset**
   - Standardmäßig wählt der Loader automatisch die einzelne passende `.jar` (ignoriert `-sources.jar`, `-javadoc.jar`, `-dev.jar`, `-shadow.jar`).
   - Liegen mehrere `.jar`-Dateien bei, kannst du in `loader.json` über `assetName` (auch mit einem `*`-Platzhalter, z. B. `meine-mod-*-fabric.jar`) die gewünschte Datei festlegen.
2. **SHA-256-Prüfsumme (Pflicht)**
   Der Loader akzeptiert ausschließlich Downloads, für die ein gültiger 64-stelliger SHA-256-Hash aus einer der folgenden Quellen vorliegt:
   - Begleitdatei `<asset>.jar.sha256` oder `<asset>.jar.sha256.txt` im Release
   - Sammeldatei `SHA256SUMS` oder `sha256sums.txt` im Release
   - Das `digest`-Feld der GitHub Release API (`sha256:...`)
   - Eine Zeile `<sha256>  <dateiname>` (oder alleinstehender SHA-256-Hash) in den Release Notes (`body`)

> Widersprechen sich Begleitdatei und API-Digest, wird der Download aus Sicherheitsgründen abgebrochen.

---

## Installation

1. **Mod bauen oder fertige JAR kopieren**
   - Nach `./gradlew build` liegt die installierbare JAR unter `build/libs/vaxmaxraxclient-1.0.0.jar`.
2. **In Minecraft einbinden**
   - Kopiere `vaxmaxraxclient-1.0.0.jar` in den `mods/`-Ordner deiner Minecraft-`26.3`-Fabric-Instanz (Fabric Loader `>= 0.20.1`, Java `25`).
3. **Repository festlegen**
   - Starte Minecraft einmal (es entsteht `config/vaxmaxraxclient/loader.json`) oder lege die Datei vorab an und trage `"repository": "dein-user/dein-repo"` ein.
   - *Optional für Modpacks ohne manuelle Nachkonfiguration:* Vor dem Build kannst du Standardwerte in `src/main/resources/vaxmaxrax-defaults.json` hinterlegen oder beim Start `-Dvaxmaxrax.repository=dein-user/dein-repo` übergeben.
4. *(Optional)* **Pre-Launch-Befehl im Launcher setzen (empfohlen unter Windows für sofortige Updates beim Start)**
   - Beispiel Prism Launcher → *Instanz bearbeiten → Einstellungen → Benutzerdefinierte Befehle → Befehl vor dem Start*:
     ```text
     java -jar "$INST_MC_DIR/mods/vaxmaxraxclient-1.0.0.jar" --gameDir "$INST_MC_DIR"
     ```

---

## Konfiguration (`loader.json`)

Pfad: `<gameDir>/config/vaxmaxraxclient/loader.json`

```json
{
  "repository": "Maxknuff/MeineFabricMod",
  "assetName": "",
  "releaseTag": "",
  "updatesEnabled": true,
  "installedVersion": "1.0.0",
  "installedSha256": "...",
  "installedRepository": "Maxknuff/MeineFabricMod",
  "installedModId": "meinemod",
  "lastCheckEpochMs": 1766050000000,
  "pendingVersion": "",
  "pendingSha256": "",
  "pendingModId": ""
}
```

| Feld | Bedeutung |
| --- | --- |
| `repository` | GitHub-Repository im Format `owner/name`. |
| `assetName` | Optionaler Dateiname oder Muster mit einem `*` (z. B. `mod-*-fabric.jar`). Leer = automatische Auswahl. |
| `releaseTag` | Optionaler fester Release-Tag (z. B. `v1.2.0`). Leer = immer `/releases/latest`. |
| `updatesEnabled` | `true` für automatische Update-Checks, `false` um die vorhandene lokale Version unverändert zu nutzen. |
| `githubToken` | Optionales GitHub-Token für private Repositories. **Empfohlen:** stattdessen die Umgebungsvariable `VAXMAXRAX_GITHUB_TOKEN` setzen. |
| `installedVersion` | Zuletzt installierte Release-Version (automatisch gepflegt). |
| `installedSha256` | SHA-256 der installierten `mods/vaxmaxrax-remote.jar` (automatisch gepflegt). |
| `installedRepository` | Repository der aktuell installierten Version (automatisch gepflegt). |
| `installedModId` | Mod-ID aus `fabric.mod.json` der geladenen Mod (automatisch gepflegt). |
| `lastCheckEpochMs` | Zeitstempel des letzten Update-Checks in Millisekunden (automatisch gepflegt). |
| `pending*` | Vorgemerktes Update, falls die aktive JAR unter Windows gesperrt war (automatisch bereinigt). |

### CLI-Parameter für `BootstrapMain`

```bash
java -jar vaxmaxraxclient-1.0.0.jar --gameDir <pfad> [--status] [--strict] [--launch [--server]]
```

- `--status`: Zeigt aktuelle Konfiguration, installierte Version und vorgemerkte Updates an.
- `--strict`: Beendet sich mit Exit-Code `1`, wenn kein Update geladen werden konnte und keine lokale Fallback-JAR existiert.
- `--launch`: Startet nach dem Update-Check direkt `KnotClient` (bzw. mit `--server` `KnotServer`).

---

## Sicherheitskonzept

- **Strikte HTTPS- & Domain-Policy (`UrlPolicy`):** Erlaubt sind ausschließlich `https://api.github.com/repos/<owner>/<name>/releases/...`, `https://github.com/<owner>/<name>/releases/download/...` sowie für Redirects die offiziellen GitHub-Download-Hosts (`objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `github-releases.githubusercontent.com`). Credentials in URLs und HTTP-Downgrades werden blockiert; `Authorization`-Header werden bei Redirects automatisch entfernt.
- **Atomares Staging & SHA-256-Prüfung:** Downloads landen zuerst als `.partial` in `config/vaxmaxraxclient/staging/` (max. 256 MiB). Erst nach erfolgreichem Download, exakt passender SHA-256-Prüfsumme und gültiger `fabric.mod.json` (ohne ID-Kollision mit `vaxmaxraxclient`) wird die Datei nach `mods/vaxmaxrax-remote.jar` verschoben.
- **Schutz der funktionierenden Version:** Bei fehlender Internetverbindung, HTTP-Fehlern, abgebrochenen Downloads oder Hash-Abweichungen bleibt die zuletzt funktionierende lokale `mods/vaxmaxrax-remote.jar` vollständig unangetastet.
- **Keine unnötigen Downloads:** Bei identischer SemVer-Version (`VersionComparator`) und passender lokaler SHA-256-Prüfsumme wird nicht erneut heruntergeladen; Wiederholungs-Checks innerhalb von 20 Sekunden (`REPEAT_WINDOW_MS`, z. B. direkt nach Relaunch oder Pre-Launch-Wrapper) werden übersprungen.

---

## Build & Tests

Voraussetzung: **Java 25** (der Gradle-Wrapper lädt die benötigte Gradle-Version automatisch).

```bash
# Unit- und Update-Tests ausführen
./gradlew test

# Komplette Mod-JAR bauen
./gradlew build
```

Die fertige installierbare Mod-JAR befindet sich anschließend unter:
`build/libs/vaxmaxraxclient-1.0.0.jar`

---

## Fehlerbehebung

- **„Im Release liegt keine passende JAR“ / „Mehrere JAR-Dateien passen“:** Setze `assetName` in `config/vaxmaxraxclient/loader.json` (z. B. `"meine-mod-*.jar"`).
- **„Das Release enthält keinen SHA-256-Hash“:** Hänge an das GitHub-Release eine `<mod>.jar.sha256`-Datei an oder nutze GitHub Releases mit Asset-`digest`.
- **Update unter Windows erst beim Beenden übernommen:** Wird kein Pre-Launch-Wrapper genutzt, sperrt Windows die bereits geladene `vaxmaxrax-remote.jar` beim Start. Der Bootstrapper merkt das Update in `pending/` vor und wendet es automatisch beim Beenden von Minecraft an (alternativ Pre-Launch-Befehl im Launcher eintragen).
