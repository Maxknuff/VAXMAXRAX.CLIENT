# VAXMAXRAX Loader – Automatischer VeylorSky-Mod-Loader

Ein dedizierter **Fabric-Bootstrapper und Auto-Updater** für Minecraft `26.3` (`fabric-loader >= 0.20.1`, Java `25`), der die **Veylor Skyblock Mod (`veylorsky`)** ausschließlich aus [`Maxknuff/VAXMAXRAX.MOD`](https://github.com/Maxknuff/VAXMAXRAX.MOD) lädt, prüft, aktuell hält und als vollständig reguläre Fabric-Mod bereitstellt.

---

## Inhaltsverzeichnis

- [Überblick & Funktionsweise](#überblick--funktionsweise)
- [Architektur & Fabric-Integration](#architektur--fabric-integration)
- [Installation & Pre-Launch-Einrichtung](#installation--pre-launch-einrichtung)
- [Sicherheits-, Kompatibilitäts- & Backup-System](#sicherheits--kompatibilitäts---backup-system)
- [Zustandsdatei & Verzeichnisstruktur](#zustandsdatei--verzeichnisstruktur)
- [Build & Tests](#build--tests)
- [Fehlerbehebung](#fehlerbehebung)

---

## Überblick & Funktionsweise

- **Feste Ziel-Mod:** Ausschließlich **VeylorSky** (`id: veylorsky`) aus `https://api.github.com/repos/Maxknuff/VAXMAXRAX.MOD/releases/latest`.
- **Null-Konfiguration:** Keine Mod-Auswahlliste, kein Deaktivieren, keine manuelle Update-Bestätigung.
- **Automatische Asset-Auswahl:** Wählt ausschließlich `veylor-skyblock-mod-<version>.jar` und schließt `-sources.jar`, `-javadoc.jar`, `-dev.jar` sowie `-shadow.jar` ausdrücklich aus.
- **Kein redundanter Download:** Vergleicht lokale Version und lokalen SHA-256-Hash mit dem neuesten GitHub-Release und lädt nur bei echten Updates neu herunter.
- **Ausfallsicher:** Bleibt GitHub offline oder ist ein neues Release beschädigt bzw. inkompatibel, läuft die zuletzt funktionierende Version weiter (inkl. automatischer Wiederherstellung aus `backup/`, falls die aktive JAR fehlt).

---

## Architektur & Fabric-Integration

### Warum ein Bootstrapper notwendig ist

In **Fabric Loader 0.20.1** läuft `Knot.init(String[])` in fester Reihenfolge ab:

1. `FabricLoaderImpl.load()` scannt `mods/`, Classpath und `-Dfabric.addMods` (`ModDiscoverer`) und löst alle Abhängigkeiten auf.
2. `FabricLoaderImpl.freeze()` friert die Mod-Liste ein.
3. `FabricMixinBootstrap.init()` registriert alle Mixins und Access Widener.
4. Erst **danach** wird `preLaunch` ausgeführt.

Eine erst während `preLaunch` heruntergeladene JAR kann daher in derselben `Knot`-Instanz nicht mehr regulär mit Mixins, Entrypoints und Abhängigkeiten geladen werden.

### Die zweistufige Lösung von `VAXMAXRAX Loader`

`build/libs/vaxmaxraxclient-1.0.0.jar` arbeitet als kombinierter Pre-Launch-Bootstrapper und Fabric-Mod:

1. **Pre-Launch-Bootstrapper (`BootstrapMain` – empfohlen für sofortige Updates vor Fabric-Start)**
   - Läuft als Pre-Launch-Befehl im Launcher noch **vor** dem Start der Minecraft-JVM.
   - Prüft `releases/latest`, lädt ein neues Release nach `staging/`, prüft SHA-256 + Kompatibilität, sichert die vorherige JAR nach `backup/` und legt die neue `veylor-skyblock-mod-<version>.jar` direkt in `mods/`.
   - Danach startet Minecraft/Fabric ganz normal und lädt VeylorSky als reguläre Mod (inkl. `main`, `client`, `modmenu`-Entrypoints, Mixins, Events und Abhängigkeiten).
2. **Automatischer Drop-in-Schutz (`LoaderPreLaunch` via `preLaunch`)**
   - Falls `vaxmaxraxclient-1.0.0.jar` einfach nur im `mods/`-Ordner liegt (ohne Pre-Launch-Befehl):
     - **Erstinstallation:** Lädt `veylor-skyblock-mod-<version>.jar` nach `mods/` und startet über `JvmRelauncher` automatisch eine saubere Child-JVM (`@argfile`, `inheritIO`, Exit-Code-Weitergabe), sodass Fabric die neu installierte Mod sofort regulär lädt.
     - **Update unter Windows bei gesperrter Vorgänger-JAR:** Da Windows eine bereits von `Knot` geöffnete `mods/veylor-skyblock-mod-*.jar` sperrt, legt `ModUpdater` das geprüfte Update in `config/vaxmaxraxclient/pending/` ab, und `ApplyPendingMain` übernimmt es automatisch beim Beenden des Spiels (inkl. Backup der Vorversion).

---

## Installation & Pre-Launch-Einrichtung

### Voraussetzungen in der Minecraft-Instanz

- **Minecraft:** `26.3`
- **Fabric Loader:** `>= 0.20.1`
- **Java:** `>= 25`
- **Fabric API:** `>= 0.169.4+26.3` (in `mods/` installiert)
- **Optional:** Mod Menu

### Schritt 1: Loader installieren

Kopiere `build/libs/vaxmaxraxclient-1.0.0.jar` (zusammen mit `fabric-api`) in den `mods/`-Ordner deiner Minecraft-`26.3`-Fabric-Instanz.

### Schritt 2: Pre-Launch-Befehl im Launcher einrichten (empfohlen)

Damit Updates immer **sofort vor dem Spielstart** ohne Child-Relaunch und ohne Windows-Dateisperre greifen:

#### Prism Launcher / MultiMC
1. Rechtsklick auf deine Instanz → **Bearbeiten** → **Einstellungen** → **Benutzerdefinierte Befehle**.
2. Aktiviere **Benutzerdefinierte Befehle** und trage bei **Befehl vor dem Start** ein:
   ```text
   "$INST_JAVA" -jar "$INST_MC_DIR/mods/vaxmaxraxclient-1.0.0.jar" --gameDir "$INST_MC_DIR"
   ```

#### Modrinth App / andere Launcher mit Pre-Launch-Hook
1. Instanz-Einstellungen öffnen → **Java & Speicher** / **Hooks** → **Pre-Launch-Befehl**:
   ```text
   java -jar "<PFAD_ZUR_INSTANZ>/mods/vaxmaxraxclient-1.0.0.jar" --gameDir "<PFAD_ZUR_INSTANZ>"
   ```

#### Direkter Wrapper-Start per CLI (optional)
```bash
java -jar mods/vaxmaxraxclient-1.0.0.jar --gameDir . --status
java -cp "mods/vaxmaxraxclient-1.0.0.jar:<fabric-classpath>" com.vax.bootstrap.BootstrapMain --gameDir . --launch
```

---

## Sicherheits-, Kompatibilitäts- & Backup-System

### 1. GitHub- & SHA-256-Sicherheit
- **Feste HTTPS-Domain-Policy (`UrlPolicy`):** Erlaubt ausschließlich `https://api.github.com/repos/Maxknuff/VAXMAXRAX.MOD/releases/...`, `https://github.com/Maxknuff/VAXMAXRAX.MOD/releases/download/...` sowie offizielle GitHub-CDN-Redirects (`objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `github-releases.githubusercontent.com`).
- **SHA-256-Digest-Pflicht:** Jede heruntergeladene Datei wird in `config/vaxmaxraxclient/staging/` zwischengespeichert und anhand des von GitHub bereitgestellten `digest` (`sha256:...`) verifiziert.
- **Integritätsprüfung:** `FabricModFiles.inspectVeylorSky` prüft das ZIP-/JAR-Archiv, erzwingt `id == "veylorsky"`, prüft Entrypoints und verifiziert, dass alle in `fabric.mod.json` referenzierten Mixin-Konfigurationen in der JAR existieren.

### 2. Kompatibilitätsprüfung (`CompatibilityChecker`)
Vor jedem Ersetzen einer bestehenden Version prüft der Loader gegen die reale Instanz-Umgebung (`RuntimeEnvironment` / `FabricLoaderBridge`):
- **Minecraft:** `~26.3` und `depends.minecraft`
- **Fabric Loader:** `>= 0.20.1` und `depends.fabricloader`
- **Java:** `>= 25` und `depends.java`
- **Fabric API:** `>= 0.169.4+26.3` (inkl. `+26.3`-Suffix-Prüfung) und `depends.fabric-api`
- **Mod Menu & `breaks`:** Prüft optionale `modmenu`-Kompatibilität (falls installiert) sowie `breaks`-Einträge.

Ist eine neue Version inkompatibel, wird sie verworfen und die funktionierende lokale Installation bleibt unverändert.

### 3. Backup & Wiederherstellung
- Vor jedem Update wird die aktuelle funktionierende `mods/veylor-skyblock-mod-<alt>.jar` nach `config/vaxmaxraxclient/backup/` kopiert.
- Fehlt die aktive JAR in `mods/` und GitHub ist nicht erreichbar, stellt `ModUpdater` automatisch das verifizierte Backup wieder her.

---

## Zustandsdatei & Verzeichnisstruktur

```text
<gameDir>/
├── mods/
│   ├── vaxmaxraxclient-1.0.0.jar
│   ├── fabric-api-0.169.4+26.3.jar
│   └── veylor-skyblock-mod-<version>.jar   (automatisch verwaltet)
└── config/vaxmaxraxclient/
    ├── veylorsky-state.json                (installierte Version, SHA-256, Backup, Check-Zeit)
    ├── backup/                             (letzte funktionierende Vorgängerversion)
    ├── pending/                            (vorgemerktes Update bei Windows-Dateisperre)
    └── staging/                            (temporäre Download-Prüfung)
```

---

## Build & Tests

Voraussetzung: **Java 25**

```bash
# Alle Unit- und Update-Tests ausführen
./gradlew test

# Vollständige Mod-JAR bauen
./gradlew build
```

Ergebnis: `build/libs/vaxmaxraxclient-1.0.0.jar`

---

## Fehlerbehebung

- **„Fabric API (>= 0.169.4+26.3) wurde nicht gefunden“:** Lege `fabric-api-0.169.4+26.3.jar` (oder neuer für `26.3`) in deinen `mods/`-Ordner.
- **GitHub-API-Rate-Limit:** Bei häufigen Tests/Starts kann optional die Umgebungsvariable `VAXMAXRAX_GITHUB_TOKEN` gesetzt werden.
- **Status prüfen:**
  ```bash
  java -jar mods/vaxmaxraxclient-1.0.0.jar --gameDir "<PFAD_ZUR_INSTANZ>" --status
  ```
