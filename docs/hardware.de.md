# Hardware-Notizen JXD S5100

[English](hardware.md) · Deutsch · [Zurück zur README](../README.de.md)

Was beim Umbau über das Gerät herausgefunden wurde. Gemessen an einem S5100 mit Skelrom v1.2 ICS.

## Eckdaten

| | |
| --- | --- |
| SoC | Amlogic AML8726-M („Meson3“), 1× Cortex-A9 bis 1 GHz, NEON, Mali-400 |
| RAM | 512 MB (≈ 390 MB für Linux sichtbar) |
| Display | 800×480, Goodix-Touchscreen (kapazitiv), intern hochkant angebunden (`ro.sf.hwrotation=270`) |
| Ladechip | X-Powers AXP209 (I²C, `/sys/devices/i2c-2/2-0034`) |
| Speicher | NAND mit MTD-Partitionen: bootloader, logo, aml_logo, recovery, boot, system (UBIFS), cache, userdata (UBIFS), NFTL (`/mnt/flash`) |
| Kernel | 2.6.34, LZMA-uImage, Initramfs fest eingebaut, **keine hochauflösenden Timer** (10-ms-Ticks) |
| Bluetooth | nicht vorhanden |
| Analogstick | meldet sich nur als Steuerkreuz (Tasten Hoch/Runter/Links/Rechts), keine Analogwerte |

## Tasten

Treiber `matrix_keyboard`: Steuerkreuz, `BTN_A/B/X/Y`, ENTER (Start), SPACE (Select).
`adc_keypad`: Home, Zurück, Menü, Lautstärke. `key_input`: Ein/Aus. Keine Schultertasten.

### Tasten → Touch (Treiber `matrix_key`)

`/sys/devices/platform/matrix_key.0/key` nimmt 17 Zahlen (aus der Kernel-Funktion entschlüsselt):

```
[0]   Modus: 0 aus, 1 einzelne Punkte, 2 Steuerkreuz als Joystick
Modus 1: A(x,y) B(x,y) X(x,y) Y(x,y) Hoch(x,y) Rechts(x,y) Runter(x,y) Links(x,y)
Modus 2: Joystick-Mitte(x,y), Radius, A(x,y) B(x,y) X(x,y) Y(x,y), Rest ungenutzt
```

Koordinaten in Bildschirmpixeln (800×480), (0,0) = nicht belegt. **Solange ein Modus aktiv ist,
senden die belegten Tasten nur Touch-Punkte statt Tastendrücke** – der Launcher setzt die Belegung
deshalb pro App beim Start und schaltet sie ab, sobald er wieder im Vordergrund ist.

## Ladechip AXP209

Registerzugriff (nur root): Registernummer hexadezimal nach `axp20_reg` schreiben, dann lesen
(`REG[5e]=88`).

| Register | Bedeutung |
| --- | --- |
| `0x00` Bit 0 | 1 = durch Ladegerät/USB eingeschaltet, 0 = per Einschaltknopf (0x39 vs. 0x38 gemessen) |
| `0x5e`/`0x5f` | Chiptemperatur: `T = ((0x5e << 4) \| (0x5f & 0xf)) × 0,1 − 144,7 °C` |

Der Akku-Treiber meldet fest 30,0 °C (Platzhalter). Das Startskript veröffentlicht Temperatur und
Einschaltgrund für den Launcher in `/dev/s5100_pmic` und `/dev/s5100_bootsrc` (tmpfs, kein Flash-Verschleiß).

## Display-Timing und Bildwechsel

Panel-Konfiguration im Kernel: 800×480 aktiv, 928 Takte pro Zeile, **525 Zeilen → 61,58 Hz**
(gemessen, eine Zeile dauert 30,93 µs). Die Spiele laufen mit 59,7–60,1 Bildern/s.

| Register (CBUS) | physisch | Bedeutung |
| --- | --- | --- |
| `0x1c7b` ENCT_VIDEO_MAX_LNCNT | `0xc11071ec` | Zeilen pro Bild − 1. 540 → 541 Zeilen → **59,76 Hz**. Der Kernel setzt nach dem Einschalten des Displays wieder 524. |
| `0x1d25` | `0xc1107494` | aktuelle Scan-Position: Bits 0–15 Zeile (0…484), Bits 16–31 Bildpunkt (0…799). Springt die Zeile auf 0, beginnt ein neues Bild. |

**Android wartet auf diesem Gerät nicht auf den Bildwechsel des Panels:** `FBIO_WAITFORVSYNC` gibt es
nicht, `FBIOPAN_DISPLAY` kehrt sofort zurück, es gibt keinen Vsync-Interrupt. Dazu kommt eine grobe Zeitbasis:
`clock_getres` meldet 10 ms, die Uhr zählt in ganzen Millisekunden, `usleep(1000)` dauert 10–17 ms.
Apps schicken ihre Bilder deshalb in zufälliger Phase ab (gemessen: Abstände 9–19,5 ms) – das Panel zeigt
dann gelegentlich ein Bild doppelt oder überspringt eins. Bei schneller Bewegung (Flipper) sieht man das.

**Lösung:** `vsyncd/` – ein kleiner Root-Dienst (`/system/xbin/s5100-vsyncd`, gestartet vom Startskript):

- liest zweimal pro Sekunde die Scan-Zeile und berechnet daraus, wann das aktuelle Bild begonnen hat
  (kein Warten, kaum CPU), verfeinert den Takt über die Zeit und schreibt
  `"<Bildbeginn in ms> <Periode in ms> <Zähler>"` nach `/dev/s5100_vsync` (CLOCK_MONOTONIC)
- hält das Panel auf 541 Zeilen (59,76 Hz), auch nach jedem Standby
- `s5100-vsyncd -m` misst die Bildfrequenz, `-c` prüft die veröffentlichte Phase gegen echte Bildwechsel

Der Emulator liest diese Werte, rechnet genau ein Spielbild pro Panel-Bild und schickt es 1 ms nach
Bildbeginn ab (bis zu 4 ms später ist noch in Ordnung). SurfaceFlinger hat dann fast das ganze Bild Zeit
zum Zusammensetzen – jedes Spielbild erscheint genau einmal. Der Ton wird um den kleinen Tempounterschied
(59,76 statt 59,73 Hz) gestreckt. Gemessen: 60 von 60 Bildern pro Sekunde, Abstand konstant 16,7 ms.
Preis: Der Emulator wartet aktiv (mit `sched_yield`) auf den Abschickzeitpunkt, die CPU-Last steigt im Spiel.

## USB / WLAN

Der WLAN-Chip (Realtek RTL8188CUS, `0bda:8176`) hängt intern am zweiten USB-Host (`dwc_otg`, IRQ 31)
und bleibt auch bei ausgeschaltetem WLAN angemeldet. Der Controller erzeugt dabei dauerhaft
**≈ 16 400 Interrupts pro Sekunde**. Abmelden über `authorized` lässt den Kernel abstürzen;
Laufzeit-Energiesparen für USB ist im Kernel nicht eingebaut.

## Startbilder

1. **Bootloader-Logo:** BMP 800×480 24 Bit in den Partitionen `logo` und `aml_logo` (`flash_image`).
2. **Kernel/Init:** `/initlogo.rle` (565-RLE) im Initramfs des Kernels (`boot`-Partition, LZMA-uImage) –
   tauschbar mit `boot/repack_kernel.py` (Inhalt gleich groß halten, CRCs neu berechnen).
3. **Android:** `/system/media/bootanimation.zip` (Bilder um 90° gedreht wegen `hwrotation=270`).

Die Partition `recovery` enthält auf diesem Gerät nur ein JXD-Bild – es gibt **keine Recovery**.

## Was auf Android 4.0 zu beachten ist

- Bei gleicher `versionCode` gewinnt nach dem Neustart die Kopie in `/system/app` gegen ein Update in `/data/app`.
- `pm disable` reicht bei „persistenten“ Apps (SystemUI, Telefon, HDMISwitch) nicht: Android lädt sie trotzdem.
  Erst das Verschieben der APK aus `/system/app` gibt den Speicher frei.
- Ohne SystemUI fällt die Akkuwarnung weg (liefert der Launcher) und die Wischsperre bleibt unsichtbar
  vor allem liegen (Launcher und Emulator heben sie per Fenster-Flag auf).
- Die Audio-Ausgabe holt Samples in Schüben von ≈ 90 ms: Emulatoren nicht am Ton takten.
- Programme für die Kommandozeile: ohne PIE und am besten statisch linken (Android 4.0 startet PIE-Programme nicht).
- `usleep(1000)` schläft wegen der fehlenden hochauflösenden Timer 10–20 ms (betraf ScummVM).
