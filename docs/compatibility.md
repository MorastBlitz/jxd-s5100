# Compatibility with other JXD devices

English · [Deutsch](compatibility.de.md) · [Back to the README](../README.md)

**Everything has been tested on the JXD S5100 only** (Amlogic AML8726-M / "Meson3", Android 4.0.3, Skelrom).
For other devices this page gives an estimate, not a guarantee.

## What depends on what

| Part | Requirement | On other devices |
| --- | --- | --- |
| S5100 Emu (emulators, ScummVM) | Android 4.0.3 or later, ARMv7 with **NEON**, OpenGL ES 2 | very likely works (also on devices not made by JXD) |
| S5100 Home (launcher) | Android 4.0.3 or later | works; as a system app (needs root) also restart, power off, setting the clock and performance profiles |
| Buttons in the launcher | Gamepad buttons report as Android keys | usually yes |
| Touch mapping per app | Driver `matrix_key` with the file `/sys/devices/platform/matrix_key.0/key` | only JXD devices with the same button driver |
| Temperature, detecting "switched on by charger" | Charging chip **AXP209** at the path `/sys/devices/i2c-2/2-0034` | only devices with this charging chip |
| Display at 59.8 Hz | Amlogic M3, panel with 525 lines | `s5100-vsyncd` only changes the value if it finds exactly this one |
| Boot logo | Amlogic NAND with the partitions `logo` / `aml_logo`, and `flash_image` | only Amlogic M3 firmware |
| Startup script (`init.d`) | Firmware runs `/system/etc/init.d` (Skelrom does) | depends on the firmware |
| Switching off apps | Package names of the firmware | missing packages are skipped |

The installer checks this itself. It offers the full installation only if it finds an Amlogic Meson3 chip, the logo partitions
**and** root access. Otherwise it installs just the launcher and the emulator as normal apps.

## Estimate for the JXD models

The chip details come from reviews and data sheets, not from our own measurements.

| Model | Chip (according to sources) | Estimate |
| --- | --- | --- |
| **S5100** | Amlogic AML8726-M, 1 core | tested |
| **S5110** | Amlogic M3, 1 GHz, Cortex-A9, Mali-400, 800×480 | good candidate: same chip; buttons, charging chip and panel unknown |
| **S7100** | Amlogic 8726-M3, 800 MHz, Mali-400, 7″ 800×480 | candidate: same chip, different (larger) panel; the display tuning deliberately does nothing if the panel values differ |
| **S5110b**, **S7300** | Amlogic MX, 2 cores | different chip: emulator and launcher should work, the device-specific parts will not |
| Rockchip models (S7300b, S7800, …) | Rockchip | emulator and launcher only, no guarantee |

If you try another model, please start the installer with `./install.sh --dry-run` first (macOS and Linux). It then only shows
what it would do and changes nothing. Feedback is welcome as an [issue](https://github.com/MorastBlitz/jxd-s5100/issues).

Sources: [Wikipedia: JXD S5100](https://en.wikipedia.org/wiki/JXD_S5100),
[Liliputing: JXD S5110](https://liliputing.com/2012/04/jxd-s5110-puts-android-4-0-into-a-psp-shell.html),
[Liliputing: S5110b](https://liliputing.com/jxd-launches-s5110b-android-gaming-tablet-with-dual-core-amlogic-cpu/),
[Liliputing: S7100](https://liliputing.com/2012/01/jxd-s7100-android-gaming-tablet-reviewed.html),
[mobilespecs.net: JXD](https://mobilespecs.net/tablet/JXD/),
[RetroRanker: S7300b](https://retroranker.site/devices/jxd-s7300b)
