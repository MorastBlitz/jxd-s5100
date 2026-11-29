# Hardware-Notizen JXD S5100

Was beim Umbau über das Gerät herausgefunden wurde. Gemessen an einem S5100 mit Skelrom v1.2 ICS.

## Eckdaten

| | |
|---|---|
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
|---|---|
| `0x00` Bit 0 | 1 = durch Ladegerät/USB eingeschaltet, 0 = per Einschaltknopf (0x39 vs. 0x38 gemessen) |
| `0x5e`/`0x5f` | Chiptemperatur: `T = ((0x5e << 4) | (0x5f & 0xf)) × 0,1 − 144,7 °C` |

Der Akku-Treiber meldet fest 30,0 °C (Platzhalter). Das Startskript veröffentlicht Temperatur und
Einschaltgrund für den Launcher in `/dev/s5100_pmic` und `/dev/s5100_bootsrc` (tmpfs, kein Flash-Verschleiß).

## Display-Timing

Panel-Konfiguration im Kernel: 800×480 aktiv, 928 Takte pro Zeile, 525 Zeilen, Pixeltakt ≈ 30,7 MHz
→ **≈ 62 Hz**. Spiele laufen mit 59,7–60,1 Bildern/s, dadurch wird regelmäßig ein Bild doppelt gezeigt.

Register `ENCT_VIDEO_MAX_LNCNT` (CBUS 0x1c7b, physisch `0xc11071ec`) enthält Zeilen − 1.
Mit 543 (544 Zeilen) läuft das Panel mit ≈ 59,8 Hz. `busybox devmem` schreibt es, ein Neustart setzt es zurück.
Die Bildwechsel von Android kommen trotzdem in einem 17-ms-Raster (58,8 Hz); der Emulator misst das
und läuft im festen Takt (ein Spielbild pro Display-Bild, Ton entsprechend gestreckt).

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
- `usleep(1000)` schläft wegen der fehlenden hochauflösenden Timer 10–20 ms (betraf ScummVM).
