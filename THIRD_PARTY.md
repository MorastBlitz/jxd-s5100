# Third-party projects

English · [Deutsch](THIRD_PARTY.de.md)

The release package (`S5100Emu.apk`) contains libretro cores that are compiled separately and loaded at run time. They are under
their own licenses. The source code is the listed commit of each original repository, built with `emu/build_cores.sh`
(Cortex-A9/NEON flags); ScummVM additionally uses `emu/patches/scummvm-2.9.1-s5100.patch`.

| Core | Systems | License | Source (commit) |
| --- | --- | --- | --- |
| Gambatte | Game Boy, Game Boy Color | GPL-2.0 | https://github.com/libretro/gambatte-libretro (b14881d) |
| gpSP | Game Boy Advance | GPL-2.0 | https://github.com/libretro/gpsp (5819380) |
| FCEUmm | NES | GPL-2.0 | https://github.com/libretro/libretro-fceumm (fb919fb) |
| Snes9x 2005 | Super Nintendo | Snes9x license, non-commercial only | https://github.com/libretro/snes9x2005 (a79dfe9) |
| PicoDrive | Mega Drive, Master System, Game Gear | PicoDrive license, non-commercial only | https://github.com/libretro/picodrive (1890c29) |
| ScummVM 2.9.1 | Adventures (SCUMM, Sierra, …) | GPL-3.0 | https://github.com/scummvm/scummvm (tag v2.9.1, 9d9b9e9) |

Other components:

- `emu/patches/scummvm-2.9.1-s5100.patch`: modifies ScummVM and is therefore under its license, GPL-3.0.
- `emu/jni/libretro.h`: libretro API by the RetroArch team, MIT-style license (see the header of the file).
- `launcher/assets/fonts/`, `emu/assets/fonts/`: DejaVu Sans Mono, free license (see `LICENSE` in those folders).
- The icons `gear`, `games`, `help`, `gamepad` and `upload` come from MorastBlitz's PocketCHIP project (MIT).
- ScummVM themes and engine data (in the release under `files/scummvm/`) belong to ScummVM (GPL-3.0 or the licenses named there).

Everything else in this repository is under the [MIT License](LICENSE). Games (ROMs), BIOS files and firmware are not included.
