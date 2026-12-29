# Kompatibilität mit anderen JXD-Geräten

[English](compatibility.md) · Deutsch · [Zurück zur README](../README.de.md)

**Getestet ist alles nur auf dem JXD S5100** (Amlogic AML8726-M / „Meson3“, Android 4.0.3, Skelrom).
Für andere Geräte gibt es hier eine Einschätzung, keine Garantie.

## Was wovon abhängt

| Teil | Voraussetzung | Auf anderen Geräten |
| --- | --- | --- |
| S5100 Emu (Emulatoren, ScummVM) | Android 4.0.3 oder neuer, ARMv7 mit **NEON**, OpenGL ES 2 | läuft sehr wahrscheinlich (auch auf Nicht-JXD-Geräten) |
| S5100 Home (Launcher) | Android 4.0.3 oder neuer | läuft; als System-App (Root nötig) gehen auch Neustart/Ausschalten, Uhrzeit setzen, Leistungsprofile |
| Tasten im Launcher | Gamepad-Tasten melden sich als Android-Tasten | meist ja |
| Touch-Belegung pro App | Treiber `matrix_key` mit Datei `/sys/devices/platform/matrix_key.0/key` | nur JXD-Geräte mit demselben Tastentreiber |
| Temperatur, Erkennung „durch Ladegerät eingeschaltet“ | Ladechip **AXP209** am Pfad `/sys/devices/i2c-2/2-0034` | nur Geräte mit diesem Ladechip |
| Display auf 59,8 Hz | Amlogic M3, Panel mit 525 Zeilen | `s5100-vsyncd` ändert den Wert nur, wenn es genau diesen findet |
| Startlogo | Amlogic-NAND mit Partitionen `logo` / `aml_logo` und `flash_image` | nur Amlogic-M3-Firmware |
| Startskript (`init.d`) | Firmware führt `/system/etc/init.d` aus (z. B. Skelrom) | abhängig von der Firmware |
| Abschalten der Apps | Paketnamen der Firmware | fehlende Pakete werden übersprungen |

Der Installer prüft das selbst: Nur wenn er einen Amlogic-Meson3-Chip, die Logo-Partitionen **und**
Root-Zugriff findet, bietet er die vollständige Installation an. Sonst installiert er nur Launcher und Emulator
als normale Apps.

## Einschätzung der JXD-Modelle

Angaben zu den Chips stammen aus Testberichten und Datenblättern, nicht aus eigenen Messungen.

| Modell | Chip (laut Quellen) | Einschätzung |
| --- | --- | --- |
| **S5100** | Amlogic AML8726-M, 1 Kern | getestet |
| **S5110** | Amlogic M3, 1 GHz, Cortex-A9, Mali-400, 800×480 | guter Kandidat – gleicher Chip; Tasten, Ladechip und Panel unbekannt |
| **S7100** | Amlogic 8726-M3, 800 MHz, Mali-400, 7″ 800×480 | Kandidat – gleicher Chip, anderes (größeres) Panel; bei abweichenden Panel-Werten greift das Display-Tuning absichtlich nicht |
| **S5110b**, **S7300** | Amlogic MX, 2 Kerne | anderer Chip: Emulator und Launcher sollten laufen, die gerätespezifischen Teile nicht |
| Rockchip-Modelle (S7300b, S7800, …) | Rockchip | nur Emulator und Launcher, ohne Gewähr |

Wer ein anderes Modell ausprobiert: Bitte zuerst den Installer mit `--dry-run` starten
(`./install.sh --dry-run`, nur macOS und Linux), er zeigt dann nur an, was er tun würde, und ändert nichts.
Rückmeldungen gern als [Issue](https://github.com/MorastBlitz/jxd-s5100/issues).

Quellen: [Wikipedia: JXD S5100](https://en.wikipedia.org/wiki/JXD_S5100),
[Liliputing: JXD S5110](https://liliputing.com/2012/04/jxd-s5110-puts-android-4-0-into-a-psp-shell.html),
[Liliputing: S5110b](https://liliputing.com/jxd-launches-s5110b-android-gaming-tablet-with-dual-core-amlogic-cpu/),
[Liliputing: S7100](https://liliputing.com/2012/01/jxd-s7100-android-gaming-tablet-reviewed.html),
[mobilespecs.net: JXD](https://mobilespecs.net/tablet/JXD/),
[RetroRanker: S7300b](https://retroranker.site/devices/jxd-s7300b)
