# Fremdprojekte

Das Release-Paket (S5100Emu.apk) enthält libretro-Kerne, die getrennt kompiliert und
zur Laufzeit geladen werden. Sie stehen unter ihren eigenen Lizenzen. Quellcode:
die unten genannten Stände der Original-Repositories, gebaut mit `emu/build_cores.sh`
(Cortex-A9/NEON-Flags), ScummVM zusätzlich mit `emu/patches/scummvm-2.9.1-s5100.patch`.

| Kern | Systeme | Lizenz | Quelle (Commit) |
|---|---|---|---|
| Gambatte | Game Boy, Game Boy Color | GPL-2.0 | https://github.com/libretro/gambatte-libretro (b14881d) |
| gpSP | Game Boy Advance | GPL-2.0 | https://github.com/libretro/gpsp (5819380) |
| FCEUmm | NES | GPL-2.0 | https://github.com/libretro/libretro-fceumm (fb919fb) |
| Snes9x 2005 | Super Nintendo | Snes9x-Lizenz, nur nicht-kommerziell | https://github.com/libretro/snes9x2005 (a79dfe9) |
| PicoDrive | Mega Drive, Master System, Game Gear | PicoDrive-Lizenz, nur nicht-kommerziell | https://github.com/libretro/picodrive (1890c29) |
| ScummVM 2.9.1 | Adventures (SCUMM, Sierra, …) | GPL-3.0 | https://github.com/scummvm/scummvm (Tag v2.9.1, 9d9b9e9) |

Weitere Bestandteile:

- `emu/jni/libretro.h`: libretro API, MIT-artige Lizenz (libretro-common).
- `launcher/assets/fonts/`, `emu/assets/fonts/`: DejaVu Sans Mono, freie Lizenz (siehe `LICENSE` dort).
- Icons `gear`, `games`, `help`, `gamepad`, `upload` stammen aus dem PocketCHIP-Projekt von MorastBlitz (MIT).
- ScummVM-Themes und -Engine-Daten (im Release unter `scummvm/`) gehören zu ScummVM (GPL-3.0 bzw. die dort genannten Lizenzen).

Spiele (ROMs), BIOS-Dateien und Firmware sind nicht enthalten.
