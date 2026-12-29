# JXD S5100

[![MIT-Lizenz](https://img.shields.io/badge/Lizenz-MIT-blue)](LICENSE)

[English](README.md) · Deutsch

Neues Leben für den JXD S5100, einen Retro-Handheld mit Android 4.0: ein eigener Startbildschirm im Stil alter Terminals, für den
Prozessor gebaute Emulatoren, ScummVM und ein Android ohne Ballast. Ein Installer richtet alles über USB ein.

<img src="docs/img/home.png" width="100%" alt="Bildschirmfoto des Startbildschirms in Bernstein auf Schwarz: Kacheln für Game Boy, Game Boy Color, Game Boy Advance, ScummVM, Apps, Dateien, Upload und Einstellungen">

<sub>Der Startbildschirm im Farbschema „Bernstein“. Es gibt ihn auch in Grün, Weiß und Cyan.</sub>

**Inoffizielles Hobbyprojekt**, ohne Verbindung zu JXD, Nintendo, Sega oder anderen Rechteinhabern.
**Es sind keine Spiele, BIOS-Dateien oder Firmware enthalten.**

## Was du brauchst

| | |
| --- | --- |
| **Handheld** | Einen JXD S5100. Entwickelt und getestet auf einem Gerät mit der Firmware Skelrom v1.2 ICS. Andere Modelle: siehe [Kompatibilität](docs/compatibility.de.md). |
| **Root-Zugriff** | Nötig für die vollständige Installation. Der Installer prüft das; ohne Root installiert er nur Launcher und Emulator als normale Apps. |
| **Computer** | macOS, Linux oder Windows und ein USB-Kabel. Der Windows-Installer ist noch nicht auf echter Hardware getestet. |
| **Speicherplatz** | Etwa 1,9 GB auf der SD-Karte (vorübergehend) und ebenso viel auf dem Computer, für die Sicherung. |
| **Spiele** | Deine eigenen ROM-Dateien und ScummVM-Spiele. |

Launcher, Emulator-Menü und Installer sind auf Deutsch.

## Installieren

1. Auf der [Releases-Seite](https://github.com/MorastBlitz/jxd-s5100/releases) die Datei `jxd-s5100-<version>.zip` laden und
   entpacken.
2. Am Handheld USB-Debugging einschalten: Einstellungen > Entwickleroptionen > USB-Debugging. Fehlen die Entwickleroptionen,
   unter Einstellungen > Über das Telefon siebenmal auf die Build-Nummer tippen.
3. Den Handheld per USB anschließen.
4. Den Installer starten:

   | System | Start |
   | --- | --- |
   | Windows | Doppelklick auf `install.bat` |
   | macOS | Rechtsklick auf `install.command`, dann „Öffnen“ (beim ersten Mal nötig, weil die Datei nicht aus dem App Store kommt) |
   | Linux | `./install.sh` im Terminal |

5. Den Fragen folgen. Fehlt `adb`, bietet der Installer an, es von Google zu laden. Die vollständige Installation **sichert
   zuerst den kompletten Gerätespeicher**, das dauert etwa 15 Minuten.
6. Nach dem Neustart erscheint der neue Startbildschirm.

**Den Ordner `backup-…`** neben dem Installer **bitte aufheben**. Die Deinstallation braucht ihn für das Original-Startlogo, und er
ist die einzige Kopie des Originalzustands. Er kann persönliche Daten wie WLAN-Passwörter enthalten, also nicht weitergeben.

Unter macOS und Linux zeigt `./install.sh --dry-run`, was passieren würde, ohne etwas zu ändern.

Erkennt Windows den Handheld nicht, fehlt ein ADB-Treiber. Meist hilft der „Google USB Driver“ oder der „Universal ADB Driver“.

### Spiele hinzufügen

Spiele kommen in den Ordner `ROMS` auf der SD-Karte, je Konsole ein Unterordner, zum Beispiel `Nintendo - Game Boy` oder
`Sega - Mega Drive`. Der Installer legt die Ordner an. Am einfachsten geht es über die Kachel **Upload**: einschalten, die
angezeigte Adresse am Computer im Browser öffnen, PIN eingeben und die Dateien hineinziehen.

ScummVM-Spiele kommen nach `ROMS/ScummVM` und werden in ScummVM mit „Add Game…“ hinzugefügt.

### Deinstallieren

`uninstall.bat`, `uninstall.command` oder `uninstall.sh` starten. Das schaltet alle Apps wieder ein, entfernt Launcher, Emulator,
Tuning und Boot-Animation und schreibt das Original-Startlogo aus der Sicherung zurück. Die ursprüngliche Boot-Animation wird
nicht wiederhergestellt. Spiele und Spielstände bleiben.

## Bedienung

| Taste | Launcher | Im Spiel |
| --- | --- | --- |
| Steuerkreuz oder Stick | Auswahl; links und rechts ändern Werte | Steuerung |
| A | Öffnen | A |
| B | Zurück | B |
| X / Y | Markieren / Aktionen (Dateimanager) | X / Y |
| Select | Einstellungen | Select |
| Start | Öffnen | Start |
| Zurück, Menü oder Select+Start | – | Pausenmenü |
| Home | Startbildschirm | Zurück zum Launcher; das Spiel geht beim nächsten Mal dort weiter |

In ScummVM sind Antippen und A ein Linksklick, B ein Rechtsklick, X das Spielmenü (F5), Y ist Esc, und Select öffnet die
Bildschirmtastatur.

## Was dazukommt

- Launcher mit einer Kachel je Konsole, komplett mit den Tasten bedienbar
- Emulatoren für Game Boy, Game Boy Color, Game Boy Advance, NES, SNES, Mega Drive, Master System und Game Gear
- ScummVM 2.9.1 für Point-and-Click-Adventures, mit dem Touchscreen als Maus und zwei Leistungskorrekturen für dieses Gerät
- Pausenmenü mit neun Speicherplätzen, automatischem Weiterspielen, Optionen der Kerne, Farbpaletten und Bildgröße
- Rahmen um das Bild und ein LCD-Raster
- Dateimanager mit Kopieren, Verschieben, Löschen, Umbenennen und Suchen
- Upload über den Browser am Computer, mit PIN geschützt
- Einstellungen für WLAN, Helligkeit, Lautstärke, Standby, Uhrzeit, Leistungsprofile und Akku, dazu Systeminfo und Tastentest
- Touch-Belegung pro App: Tasten lösen Berührungen aus, für Spiele, die nur den Touchscreen kennen
- Display-Synchronisation, damit jedes Spielbild genau einmal erscheint
- Etwa 200 MB freier Speicher statt 6 MB, weil Google-Dienste, Systemleiste und andere Apps abgeschaltet sind
- Akkuwarnung, und kein ungewolltes Hochfahren am Ladegerät
- Eigenes Startlogo und eigene Boot-Animation

| Einstellungen | Systeminfo |
| --- | --- |
| <img src="docs/img/einstellungen.png" width="400" alt="Bildschirmfoto der Einstellungen: WLAN, Anzeige und Standby, Lautstärke, Datum und Uhrzeit, Leistung, Akku, Tasten und Systeminfo"> | <img src="docs/img/systeminfo.png" width="400" alt="Bildschirmfoto der Systeminfo: Modell, Chip, Prozessor, Takt, Grafik, Display und Temperatur"> |

| Rahmen für Game Boy, Game Boy Advance und Fernsehkonsolen | Startlogo |
| --- | --- |
| <img src="docs/img/rahmen.png" width="400" alt="Drei leere Bildrahmen: ein grauer Game Boy, ein violetter Game Boy Advance und ein dunkler Fernseher mit Drehknöpfen"> | <img src="docs/img/startlogo.png" width="400" alt="Grünes Startlogo mit dem Schriftzug MU/TH/UR 6000 über einem geflügelten Emblem"> |

## Stand

Aktuell ist Version 1.7. Sie läuft auf dem S5100, auf dem sie entwickelt wurde. Mit der Display-Synchronisation zeigte der
Emulator 60 von 60 Bildern pro Sekunde im konstanten Abstand von 16,7 ms. Der Preis ist eine höhere Prozessorlast beim Spielen.

Noch nicht getestet: der Windows-Installer auf echter Hardware und alle anderen Modelle. Probleme und Erfahrungen mit anderen
Modellen bitte als [Issue](../../issues) melden.

## Wie es funktioniert

Der Emulator ist ein kleines libretro-Frontend. Es lädt vorhandene Emulator-Kerne, die hier für den Cortex-A9 mit NEON gebaut
werden. Android wartet auf diesem Gerät nicht auf das Display. Deshalb liest ein kleiner Dienst die Bildposition aus dem
Display-Controller und sagt dem Emulator, wann er das nächste Bild abschicken soll.

| Ordner | Inhalt |
| --- | --- |
| `launcher/` | S5100 Home, der Launcher (Java, ohne Gradle gebaut) |
| `emu/` | S5100 Emu: Frontend (C und Java), Bau der Kerne, ScummVM-Patch, Rahmen |
| `vsyncd/` | Dienst `s5100-vsyncd` für die Display-Synchronisation (C) |
| `tuning/` | Startskript `90gametune` für Prozessor, Speicher und Sensoren |
| `boot/` | Startlogo, Boot-Animation und ein Werkzeug für den Kernel-Startbildschirm |
| `install/` | Installation und Deinstallation für Windows, macOS und Linux |
| `tools/` | `make_release.sh` baut das Installationspaket |

Weitere Dokumentation:

- [Selbst bauen](docs/building.de.md): Launcher, Emulator, Kerne und Installationspaket aus dem Quellcode
- [Hardware-Notizen](docs/hardware.de.md): was über das Gerät herausgefunden wurde, mit Registern, Treibern und Timing
- [Kompatibilität](docs/compatibility.de.md): welche Teile auf anderen JXD-Modellen laufen könnten
- [Fremdprojekte](THIRD_PARTY.de.md): verwendete Bestandteile und ihre Lizenzen

## Dank

- Von **MorastBlitz** und **Claude** (Anthropic).
- Die Emulation stammt von [Gambatte](https://github.com/libretro/gambatte-libretro), [gpSP](https://github.com/libretro/gpsp),
  [FCEUmm](https://github.com/libretro/libretro-fceumm), [Snes9x 2005](https://github.com/libretro/snes9x2005) und
  [PicoDrive](https://github.com/libretro/picodrive), jeweils in der Fassung für [libretro](https://www.libretro.com).
- [ScummVM](https://www.scummvm.org) spielt die Adventures; `emu/patches/` ändert es.
- Die Schrift ist [DejaVu Sans Mono](https://dejavu-fonts.github.io).

## Lizenz und Rechtliches

Code und Grafik in diesem Repository stehen unter der [MIT-Lizenz](LICENSE). Ausgenommen sind die Fremdbestandteile aus
[THIRD_PARTY.de.md](THIRD_PARTY.de.md): die Schriften, `libretro.h` und der ScummVM-Patch.

Das Release-Paket enthält außerdem die gebauten Emulator-Kerne und ScummVM. Das sind eigenständige Projekte unter ihren eigenen
Lizenzen. **Snes9x 2005 und PicoDrive dürfen nur nicht-kommerziell genutzt werden**, das Paket darf also nicht verkauft werden.

Produktnamen und Marken gehören ihren Inhabern. Das Startlogo ist eine Hommage an den Film „Alien“ und wurde komplett neu
gezeichnet.
