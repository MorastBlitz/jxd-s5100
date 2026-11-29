# JXD S5100 – schlank, schnell, eigener Launcher

Neues Leben für den Retro-Handheld **JXD S5100** (Amlogic AML8726-M, Android 4.0):
ein eigener Startbildschirm im Retro-Terminal-Look, selbst gebaute und für den Chip
optimierte Emulatoren, ScummVM, ein Dateimanager mit Web-Upload – und ein Android, aus dem
alles Unnötige entfernt ist.

![Startbildschirm](docs/img/home.png)

*English summary at the end.*

## Was drin ist

| | |
|---|---|
| **S5100 Home** (Launcher) | Kacheln für jede Konsole, Apps, Dateien, Upload, Einstellungen. Komplett mit den Tasten bedienbar. Farbschemata (Grün, Bernstein, Weiß, Cyan) für das blickwinkelabhängige Display. |
| **Einstellungen** | WLAN, Helligkeit, Lautstärke, Standby, Datum & Uhrzeit (mit Zeitserver), Leistungsprofile, Akku, Systeminfo mit Temperatur, Tastentest, Touch-Belegung pro App, Neustart/Ausschalten |
| **S5100 Emu** | Eigenes Emulator-Programm mit libretro-Kernen, kompiliert für Cortex-A9 mit NEON: Game Boy, Game Boy Color, Game Boy Advance, NES, SNES, Mega Drive, Master System, Game Gear |
| **ScummVM 2.9.1** | Point-&-Click-Adventures, Touchscreen als Maus, mit zwei Leistungs-Korrekturen für das Gerät |
| **Im Spiel** | Pausenmenü (Speichern/Laden auf 9 Plätzen, Weiterspielen beim nächsten Start, Optionen der Kerne, Farbpaletten, Bildgröße), passende Rahmen und LCD-Raster |
| **Dateimanager** | Kopieren, Verschieben, Löschen, Umbenennen, Suchen – mit den Tasten |
| **Upload** | Kleiner Webserver mit PIN: ROMs vom PC im Browser hochladen |
| **System** | Google-Dienste, Systemleiste und Ballast abgeschaltet (ca. 200 MB statt 6 MB freier Speicher), CPU/Speicher-Tuning, Display-Synchronisation (eigener Dienst liest den Bildwechsel aus dem Display-Controller, jedes Spielbild erscheint genau einmal), Akkuwarnung, kein ungewolltes Hochfahren am Ladegerät, eigenes Startlogo |

<p>
<img src="docs/img/einstellungen.png" width="49%"> <img src="docs/img/systeminfo.png" width="49%">
</p>

![Rahmen für Game Boy, GBA und Fernseh-Konsolen](docs/img/rahmen.png)

## Installation (ohne Vorkenntnisse)

Du brauchst: den JXD S5100, ein USB-Kabel und einen Computer (Windows, macOS oder Linux).

1. **Paket herunterladen:** auf der [Releases-Seite](https://github.com/MorastBlitz/jxd-s5100/releases)
   die Datei `jxd-s5100-<version>.zip` laden und entpacken.
2. **Am JXD USB-Debugging einschalten:** Einstellungen → Entwickleroptionen → *USB-Debugging*.
   (Fehlt der Punkt „Entwickleroptionen“: Einstellungen → Über das Telefon → 7× auf *Build-Nummer* tippen.)
3. **JXD per USB anschließen.**
4. **Installer starten:**
   - **Windows:** Doppelklick auf `install.bat`
   - **macOS:** Rechtsklick auf `install.command` → *Öffnen* (beim ersten Mal nötig, weil die Datei nicht aus dem App Store kommt)
   - **Linux:** `./install.sh` im Terminal
5. **Den Fragen folgen.** Fehlt das Programm `adb`, lädt der Installer es von Google herunter.
   Als Erstes wird der **komplette Gerätespeicher gesichert** (ca. 15 Minuten) –
   der Ordner `backup-…` neben dem Installer ist dein Rückweg, bitte aufheben.
6. Nach dem Neustart erscheint der neue Startbildschirm.

**Spiele** kommen in den Ordner `ROMS` auf der SD-Karte, je Konsole ein Unterordner
(`Nintendo - Game Boy`, `Nintendo - Game Boy Advance`, `Nintendo - SNES`, `Sega - Mega Drive`, …).
Am einfachsten über die Kachel **Upload**: einschalten, die angezeigte Adresse am PC im Browser öffnen,
PIN eingeben, Dateien hineinziehen. ScummVM-Spiele kommen nach `ROMS/ScummVM` und werden in ScummVM
mit *Add Game…* hinzugefügt.

**Rückgängig machen:** `uninstall.bat` / `uninstall.command` / `uninstall.sh` – schaltet alle Apps
wieder ein, entfernt Launcher, Emulator und Tuning und schreibt das Original-Startlogo aus der Sicherung
zurück. Spiele und Spielstände bleiben.

> **Windows:** Erkennt Windows das Gerät nicht, fehlt ein ADB-Treiber. Meist hilft der
> „Google USB Driver“ oder der „Universal ADB Driver“; der Installer-Weg ist sonst identisch.
> Die Windows-Version des Installers ist bisher nicht auf echter Hardware getestet.

## Bedienung

| Taste | Launcher | Im Spiel |
|---|---|---|
| Steuerkreuz / Stick | Auswahl, ◀▶ Werte ändern | Steuerung |
| A | Öffnen | A |
| B | Zurück | B |
| X / Y | Markieren / Aktionen (Dateimanager) | X / Y |
| Select | Einstellungen | Select |
| Start | Öffnen | Start |
| Zurück / Menü oder Select+Start | – | **Pausenmenü** |
| Home | Startbildschirm | zurück zum Launcher (Spielstand wird gemerkt) |

ScummVM: Antippen = Linksklick, A = Linksklick, B = Rechtsklick, X = Spielmenü (F5), Y = ESC,
Select = Bildschirmtastatur.

## Andere JXD-Geräte

Kurz: **getestet nur auf dem S5100.** Modelle mit demselben Chip (S5110, S7100) sind gute
Kandidaten, Modelle mit Amlogic MX oder Rockchip nicht. Der Installer erkennt den S5100 selbst
und bietet auf anderen Geräten nur die einfache Installation an.
Details: [docs/KOMPATIBILITAET.md](docs/KOMPATIBILITAET.md)

## Selbst bauen und Technisches

- [docs/BAUEN.md](docs/BAUEN.md) – Launcher, Emulator, Kerne und Installationspaket aus dem Quellcode bauen
- [docs/HARDWARE.md](docs/HARDWARE.md) – was über das Gerät herausgefunden wurde (Register, Treiber, Timing)
- [THIRD_PARTY.md](THIRD_PARTY.md) – verwendete Fremdprojekte und Lizenzen

| Ordner | Inhalt |
|---|---|
| `launcher/` | S5100 Home (Java, ohne Gradle gebaut) |
| `emu/` | S5100 Emu: libretro-Frontend (C + Java), Build der Kerne, ScummVM-Patch, Rahmen |
| `boot/` | Startlogo, Boot-Animation, Werkzeug für den Kernel-Startbildschirm |
| `tuning/` | Startskript `90gametune` (CPU, Speicher, Sensoren) |
| `vsyncd/` | Dienst für die Display-Synchronisation (`s5100-vsyncd`) |
| `install/` | Installer und Deinstallation für Windows, macOS, Linux |
| `tools/` | `make_release.sh` baut das Installationspaket |

## Autoren

**MorastBlitz** und **Claude** (Anthropic). Lizenz: MIT, siehe [LICENSE](LICENSE).
Die Emulator-Kerne sind eigenständige Projekte unter ihren eigenen Lizenzen ([THIRD_PARTY.md](THIRD_PARTY.md)).
Spiele, BIOS-Dateien und Firmware sind nicht enthalten.

---

## English summary

A complete makeover for the **JXD S5100** retro handheld (Amlogic AML8726-M, Android 4.0):
a custom gamepad-driven launcher, a lean libretro frontend with cores compiled for Cortex-A9/NEON
(GB, GBC, GBA, NES, SNES, Mega Drive, Master System, Game Gear) plus ScummVM 2.9.1,
a file manager, a PIN-protected web upload, debloating, tuning, a small root daemon that reads the panel scan position so the emulator
can present every frame exactly once (Android has no usable vsync on this device) and custom boot images. Download the package from the
[releases](https://github.com/MorastBlitz/jxd-s5100/releases), enable USB debugging, connect the device
and run `install.bat` / `install.command` / `install.sh`. A full NAND backup is made first;
`uninstall` reverts everything. The UI is German. Tested on the S5100 only.
