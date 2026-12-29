# Fremdprojekte

[English](THIRD_PARTY.md) · Deutsch

Das Release-Paket (S5100Emu.apk) enthält libretro-Kerne, die getrennt kompiliert und
zur Laufzeit geladen werden. Sie stehen unter ihren eigenen Lizenzen. Quellcode:
die unten genannten Stände der Original-Repositories, gebaut mit `emu/build_cores.sh`
(Cortex-A9/NEON-Flags), ScummVM zusätzlich mit `emu/patches/scummvm-2.9.1-s5100.patch`.

| Kern | Systeme | Lizenz | Quelle (Commit) |
| --- | --- | --- | --- |
| Gambatte | Game Boy, Game Boy Color | GPL-2.0 | https://github.com/libretro/gambatte-libretro (b14881d) |
| gpSP | Game Boy Advance | GPL-2.0 | https://github.com/libretro/gpsp (5819380) |
| FCEUmm | NES | GPL-2.0 | https://github.com/libretro/libretro-fceumm (fb919fb) |
| Snes9x 2005 | Super Nintendo | Snes9x-Lizenz, nur nicht-kommerziell | https://github.com/libretro/snes9x2005 (a79dfe9) |
| PicoDrive | Mega Drive, Master System, Game Gear | PicoDrive-Lizenz, nur nicht-kommerziell | https://github.com/libretro/picodrive (1890c29) |
| ScummVM 2.9.1 | Adventures (SCUMM, Sierra, …) | GPL-3.0 | https://github.com/scummvm/scummvm (Tag v2.9.1, 9d9b9e9) |

Weitere Bestandteile:

- `emu/patches/scummvm-2.9.1-s5100.patch`: ändert ScummVM und steht deshalb unter dessen Lizenz, GPL-3.0.
- `emu/jni/libretro.h`: libretro-API vom RetroArch-Team, MIT-artige Lizenz (siehe Kopf der Datei).
- `launcher/assets/fonts/`, `emu/assets/fonts/`: DejaVu Sans Mono, freie Lizenz (siehe `LICENSE` dort).
- Icons `gear`, `games`, `help`, `gamepad`, `upload` stammen aus dem PocketCHIP-Projekt von MorastBlitz (MIT).
- ScummVM-Themes und -Engine-Daten (im Release unter `files/scummvm/`) gehören zu ScummVM (GPL-3.0 bzw. die dort genannten Lizenzen).

Alles andere in diesem Repository steht unter der [MIT-Lizenz](LICENSE). Spiele (ROMs), BIOS-Dateien und Firmware sind nicht enthalten.
