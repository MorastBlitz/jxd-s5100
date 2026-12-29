# Building

English · [Deutsch](building.de.md) · [Back to the README](../README.md)

Everything is built without Gradle (javac → d8 → aapt2 → apksigner), the native parts with the Android NDK r18b. Developed on
macOS (Apple silicon). On Linux the scripts need adjusted paths and no `arch -x86_64`; this has not been tested.

## Tools

```bash
brew install openjdk@17 librsvg
brew install --cask android-commandlinetools android-platform-tools
sdkmanager "platforms;android-15" "build-tools;34.0.0"
pip3 install pillow
```

Download **NDK r18b** from Google and unpack it to `~/.cache/s5100/android-ndk-r18b`:
`https://dl.google.com/android/repository/android-ndk-r18b-darwin-x86_64.zip`

It is the last version that still builds for Android 4.x. Its actual minimum is API 16, but the libraries also load on 4.0. On
Apple silicon it runs through Rosetta (`softwareupdate --install-rosetta`).

The scripts expect the Homebrew paths (`/opt/homebrew/...`); if yours differ, change them at the top of the scripts.

## Launcher

```bash
launcher/build.sh        # -> launcher/build/S5100Home.apk
```

The first build creates your own signing key, `launcher/dev.keystore` (not in the repository). An APK signed with your key cannot
be installed as an update over a version with a different key; uninstall the old version first.

The launcher belongs in `/system/app` (for restart, power off and setting the clock). When updating, raise the `versionCode` and
also copy the file to `/system/app`: with equal version numbers, Android prefers the copy in `/system` after a restart.

## Emulator cores

Clone the sources to `~/.cache/s5100/cores` and check out the commits used for the release (see
[THIRD_PARTY.md](../THIRD_PARTY.md)). Replace `<repo>` with the path to this repository:

```bash
mkdir -p ~/.cache/s5100/cores && cd ~/.cache/s5100/cores
git clone https://github.com/libretro/gambatte-libretro.git && git -C gambatte-libretro checkout b14881d
git clone https://github.com/libretro/gpsp.git && git -C gpsp checkout 5819380
git clone https://github.com/libretro/libretro-fceumm.git fceumm && git -C fceumm checkout fb919fb
git clone https://github.com/libretro/snes9x2005.git && git -C snes9x2005 checkout a79dfe9
git clone https://github.com/libretro/picodrive.git && git -C picodrive checkout 1890c29
git -C picodrive submodule update --init --recursive
git clone --depth 1 --branch v2.9.1 https://github.com/scummvm/scummvm.git
git -C scummvm apply "<repo>/emu/patches/scummvm-2.9.1-s5100.patch"
```

For ScummVM the build fetches two libretro helper libraries. If that fails inside `ndk-build`, run this once by hand in the folder
`scummvm/backends/platform/libretro`:

```bash
bash scripts/configure_submodules.sh https://github.com/libretro/libretro-deps abf5246b016569759e7d1b0ea91bb98c2e34d160 "$PWD/deps" 0 libretro-deps
bash scripts/configure_submodules.sh https://github.com/libretro/libretro-common 70ed90c42ddea828f53dd1b984c6443ddb39dbd6 "$PWD/deps" 0 libretro-common
```

Then build in the folder of this repository (ScummVM takes a few minutes). Always name the cores; without names the script builds
nothing:

```bash
emu/build_cores.sh gambatte gpsp fceumm snes9x2005 picodrive scummvm   # -> emu/cores/<core>.so
```

## Emulator app

```bash
emu/build.sh             # -> emu/build/S5100Emu.apk (contains the frontend and all cores)
```

This needs the signing key, so build the launcher first. `ndk-build` cannot handle spaces in the path, so the script builds
through a link, `~/.cache/s5100/emu`.

## Display synchronization

```bash
vsyncd/build.sh          # -> vsyncd/build/s5100-vsyncd
```

## Boot images, frames, icons

```bash
python3 boot/make_boot_images.py                    # boot logo, boot animation, kernel boot image
python3 emu/bezels/make_bezels.py                   # frames
python3 launcher/icons-src/consoles/make_icons.py   # console icons
```

`boot/repack_kernel.py` replaces the kernel boot screen (a Willgoo picture on Skelrom) inside the device's own kernel. This is
deliberately **not** part of the installer: the device has no recovery, and a broken kernel can only be repaired through the
serial console or the Amlogic flash tool. Procedure:

1. Back up the boot partition (`mtd4`).
2. Run `python3 boot/repack_kernel.py <mtd4.img> boot/out/initlogo.rle out.uimg`.
3. Pad the result with zeros to 4 MB.
4. Write it with `flash_image boot`, read it back and compare.

## Installation package

```bash
tools/make_release.sh    # -> dist/jxd-s5100-<version>.zip
```

The script builds the launcher, emulator, boot images and display service itself. The cores must already be in `emu/cores/`. It
expects the ScummVM sources (for themes and engine data) in `~/.cache/s5100/cores/scummvm` or in `$SCUMMVM_SRC`.
