# JXD S5100

[![MIT license](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

English · [Deutsch](README.de.md)

A makeover for the JXD S5100, a retro handheld with Android 4.0: its own launcher in the style of an old terminal, emulators
compiled for its processor, ScummVM, and an Android with the dead weight switched off. An installer sets everything up over USB.

<img src="docs/img/home.png" width="100%" alt="Screenshot of the home screen in amber on black: tiles for Game Boy, Game Boy Color, Game Boy Advance, ScummVM, apps, files, upload and settings">

<sub>The home screen in the color scheme "Bernstein" (amber). Green, white and cyan are available too.</sub>

**Unofficial hobby project**, not affiliated with or endorsed by JXD, Nintendo, Sega or any other rights holder.
**No games, BIOS files or firmware are included.**

## What you need

| | |
| --- | --- |
| **Handheld** | A JXD S5100. Developed and tested on one device with the firmware Skelrom v1.2 ICS. For other models see [Compatibility](docs/compatibility.md). |
| **Root access** | Needed for the full installation. The installer checks this; without root it installs only the launcher and the emulator, as normal apps. |
| **Computer** | macOS, Linux or Windows, and a USB cable. The Windows installer has not been tested on real hardware yet. |
| **Free space** | About 1.9 GB on the SD card (temporarily) and the same on the computer, for the backup. |
| **Games** | Your own ROM files and ScummVM games. |

The launcher, the emulator menu and the installer are **in German**. This page gives the German labels where you need them.

## Installing

1. Download `jxd-s5100-<version>.zip` from the [releases page](https://github.com/MorastBlitz/jxd-s5100/releases) and unpack it.
2. Turn on USB debugging on the handheld: Settings > Developer options > USB debugging. If there are no developer options, go
   to Settings > About phone and tap the build number seven times.
3. Connect the handheld by USB.
4. Start the installer:

   | System | Start |
   | --- | --- |
   | Windows | Double-click `install.bat` |
   | macOS | Right-click `install.command`, then Open (needed the first time because the file is not from the App Store) |
   | Linux | `./install.sh` in a terminal |

5. Follow the questions: `j` means yes, `n` means no. If `adb` is missing, the installer offers to download it from Google. The
   full installation first **backs up the whole device storage**, which takes about 15 minutes.
6. After the restart, the new home screen appears.

**Keep the folder `backup-…`** next to the installer. The uninstaller needs it to restore the original boot logo, and it is the
only copy of your device's original state. It can contain personal data such as Wi-Fi passwords, so do not share it.

On macOS and Linux, `./install.sh --dry-run` shows what would happen without changing anything.

If Windows does not recognize the handheld, an ADB driver is missing. The "Google USB Driver" or the "Universal ADB Driver"
usually helps.

### Adding games

Games go into the folder `ROMS` on the SD card, one subfolder per console, for example `Nintendo - Game Boy` or
`Sega - Mega Drive`. The installer creates the folders. The easiest way to fill them is the **Upload** tile: switch it on, open
the address it shows in a browser on your computer, enter the PIN and drop the files in.

ScummVM games go into `ROMS/ScummVM` and are added in ScummVM with "Add Game…".

### Uninstalling

Run `uninstall.bat`, `uninstall.command` or `uninstall.sh`. It switches all apps back on, removes the launcher, emulator, tuning
and boot animation, and writes the original boot logo back from the backup. The original boot animation is not restored. Games
and saved games stay.

## Controls

| Button | Launcher | In a game |
| --- | --- | --- |
| D-pad or stick | Select; left and right change values | Move |
| A | Open | A |
| B | Back | B |
| X / Y | Mark / actions (file manager) | X / Y |
| Select | Settings | Select |
| Start | Open | Start |
| Back, Menu or Select+Start | – | Pause menu |
| Home | Home screen | Back to the launcher; the game resumes there next time |

In ScummVM, tapping the screen or pressing A is a left click, B a right click, X the game menu (F5), Y is Esc and Select opens
the on-screen keyboard.

## What it adds

- Launcher with a tile per console, operated entirely with the buttons
- Emulators for Game Boy, Game Boy Color, Game Boy Advance, NES, SNES, Mega Drive, Master System and Game Gear
- ScummVM 2.9.1 for point-and-click adventures, with the touchscreen as mouse and two speed fixes for this device
- Pause menu with nine save slots, automatic resume, core options, color palettes and picture size
- Frames around the picture and an LCD grid
- File manager with copy, move, delete, rename and search
- Upload from a browser on your computer, protected by a PIN
- Settings for Wi-Fi, brightness, volume, standby, clock, performance profiles and battery, plus system info and a button test
- Touch mapping per app: buttons trigger touches in games that only support the touchscreen
- Display synchronization, so each game frame appears exactly once
- About 200 MB of free memory instead of 6 MB, because Google services, system bar and other apps are switched off
- Battery warning, and no unwanted start-up when the charger is plugged in
- Its own boot logo and boot animation

| Settings | System info |
| --- | --- |
| <img src="docs/img/einstellungen.png" width="400" alt="Screenshot of the settings: Wi-Fi, display and standby, volume, date and time, performance, battery, buttons and system info"> | <img src="docs/img/systeminfo.png" width="400" alt="Screenshot of the system info: model, chip, processor, clock speed, graphics, display and temperature"> |

| Frames for Game Boy, Game Boy Advance and TV consoles | Boot logo |
| --- | --- |
| <img src="docs/img/rahmen.png" width="400" alt="Three empty picture frames: a gray Game Boy, a purple Game Boy Advance and a dark TV set with knobs"> | <img src="docs/img/startlogo.png" width="400" alt="Green boot logo with the text MU/TH/UR 6000 above a winged emblem"> |

## Status

The current version is 1.7 and runs on the S5100 it was developed on. With display synchronization, the emulator showed 60 out
of 60 frames per second, at a constant 16.7 ms apart. The price is a higher processor load during play.

Not tested yet: the Windows installer on real hardware, and every model other than the S5100. Please report problems and
experiences with other models as an [issue](../../issues).

## How it works

The emulator is a small libretro frontend. It loads existing emulator cores, which are compiled here for the Cortex-A9 with
NEON. Android does not wait for the display on this device, so a small service reads the refresh position from the display
controller and tells the emulator when to send each frame.

| Folder | Contents |
| --- | --- |
| `launcher/` | S5100 Home, the launcher (Java, built without Gradle) |
| `emu/` | S5100 Emu: frontend (C and Java), core builds, ScummVM patch, frames |
| `vsyncd/` | Display synchronization service `s5100-vsyncd` (C) |
| `tuning/` | Startup script `90gametune` for processor, memory and sensors |
| `boot/` | Boot logo, boot animation and a tool for the kernel boot screen |
| `install/` | Installer and uninstaller for Windows, macOS and Linux |
| `tools/` | `make_release.sh` builds the installation package |

More documentation:

- [Building](docs/building.md): launcher, emulator, cores and installation package from source
- [Hardware notes](docs/hardware.md): what was found out about the device, with registers, drivers and timing
- [Compatibility](docs/compatibility.md): which parts may work on other JXD models
- [Third-party projects](THIRD_PARTY.md): components used and their licenses

## Credits

- By **MorastBlitz** and **Claude** (Anthropic).
- The emulation comes from [Gambatte](https://github.com/libretro/gambatte-libretro), [gpSP](https://github.com/libretro/gpsp),
  [FCEUmm](https://github.com/libretro/libretro-fceumm), [Snes9x 2005](https://github.com/libretro/snes9x2005) and
  [PicoDrive](https://github.com/libretro/picodrive), in their [libretro](https://www.libretro.com) versions.
- [ScummVM](https://www.scummvm.org) runs the adventures; `emu/patches/` modifies it.
- The font is [DejaVu Sans Mono](https://dejavu-fonts.github.io).

## License and legal

The code and artwork in this repository are under the [MIT License](LICENSE), except for the third-party parts listed in
[THIRD_PARTY.md](THIRD_PARTY.md): the fonts, `libretro.h` and the ScummVM patch.

The release package also contains the compiled emulator cores and ScummVM. These are separate projects under their own licenses.
**Snes9x 2005 and PicoDrive may only be used non-commercially**, so the package must not be sold.

Product names and trademarks belong to their respective owners. The boot logo is a homage to the film "Alien"; it was drawn from
scratch.
