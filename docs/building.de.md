# Selbst bauen

[English](building.md) · Deutsch · [Zurück zur README](../README.de.md)

Alles wird ohne Gradle gebaut (javac → d8 → aapt2 → apksigner), die nativen Teile mit dem
Android-NDK r18b. Entwickelt auf macOS (Apple Silicon); unter Linux brauchen die Skripte
angepasste Pfade und kein `arch -x86_64`; getestet ist das nicht.

## Werkzeuge

```bash
brew install openjdk@17 librsvg
brew install --cask android-commandlinetools android-platform-tools
sdkmanager "platforms;android-15" "build-tools;34.0.0"
pip3 install pillow
```

**NDK r18b** (letzte Version, die noch für Android 4.x baut; tatsächlich Mindest-API 16, die Bibliotheken
laden aber auch auf 4.0) von Google laden und nach `~/.cache/s5100/android-ndk-r18b` entpacken:
`https://dl.google.com/android/repository/android-ndk-r18b-darwin-x86_64.zip`
Auf Apple Silicon läuft es über Rosetta (`softwareupdate --install-rosetta`).

Die Skripte erwarten die Pfade von Homebrew (`/opt/homebrew/...`); bei Bedarf oben in den Skripten anpassen.

## Launcher

```bash
launcher/build.sh        # -> launcher/build/S5100Home.apk
```

Beim ersten Bauen wird ein eigener Signierschlüssel `launcher/dev.keystore` erzeugt (nicht im Repository).
Ein selbst signiertes APK lässt sich nicht als Update über eine Version mit anderem Schlüssel installieren –
dann die alte Version vorher deinstallieren.

Der Launcher gehört nach `/system/app` (für Neustart, Ausschalten, Uhrzeit). Wichtig beim Aktualisieren:
`versionCode` erhöhen und die Datei auch nach `/system/app` kopieren – bei gleicher Versionsnummer
bevorzugt Android nach dem Neustart die Kopie in `/system`.

## Emulator-Kerne

Quellen nach `~/.cache/s5100/cores` klonen und die Stände des Releases auschecken (siehe
[THIRD_PARTY.de.md](../THIRD_PARTY.de.md)). `<repo>` durch den Pfad zu diesem Repository ersetzen:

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

Bei ScummVM holt der Build zwei libretro-Hilfsbibliotheken nach. Klappt das innerhalb von `ndk-build`
nicht, einmal von Hand ausführen (im Ordner `scummvm/backends/platform/libretro`):

```bash
bash scripts/configure_submodules.sh https://github.com/libretro/libretro-deps abf5246b016569759e7d1b0ea91bb98c2e34d160 "$PWD/deps" 0 libretro-deps
bash scripts/configure_submodules.sh https://github.com/libretro/libretro-common 70ed90c42ddea828f53dd1b984c6443ddb39dbd6 "$PWD/deps" 0 libretro-common
```

Dann im Ordner dieses Repositorys bauen (ScummVM dauert einige Minuten). Die Kerne immer mit Namen angeben;
ohne Namen baut das Skript nichts:

```bash
emu/build_cores.sh gambatte gpsp fceumm snes9x2005 picodrive scummvm   # -> emu/cores/<kern>.so
```

## Emulator-Programm

```bash
emu/build.sh             # -> emu/build/S5100Emu.apk (enthält Frontend und alle Kerne)
```

Das Skript braucht den Signierschlüssel, also vorher den Launcher bauen. `ndk-build` verträgt keine
Leerzeichen im Pfad; das Skript baut deshalb über einen Link `~/.cache/s5100/emu`.

## Display-Synchronisation

```bash
vsyncd/build.sh          # -> vsyncd/build/s5100-vsyncd
```

## Startbilder, Rahmen, Icons

```bash
python3 boot/make_boot_images.py              # Startlogo, Boot-Animation, Kernel-Startbild
python3 emu/bezels/make_bezels.py             # Rahmen
python3 launcher/icons-src/consoles/make_icons.py   # Konsolen-Symbole
```

Den Kernel-Startbildschirm (bei Skelrom ein Willgoo-Bild) tauscht `boot/repack_kernel.py` im
eigenen Kernel des Geräts aus. Das ist bewusst **nicht** Teil des Installers: Das Gerät hat keine
Recovery, ein fehlerhafter Kernel lässt sich nur per serieller Konsole oder Amlogic-Flash-Werkzeug
retten. Vorgehen:

1. Boot-Partition sichern (`mtd4`).
2. `python3 boot/repack_kernel.py <mtd4.img> boot/out/initlogo.rle out.uimg` ausführen.
3. Das Ergebnis mit Nullen auf 4 MB auffüllen.
4. Mit `flash_image boot` schreiben, zurücklesen und vergleichen.

## Installationspaket

```bash
tools/make_release.sh    # -> dist/jxd-s5100-<version>.zip
```

Das Skript baut Launcher, Emulator, Startbilder und Display-Dienst selbst. Die Kerne müssen schon in
`emu/cores/` liegen. Es erwartet die ScummVM-Quellen (für Themes und Engine-Daten) in `~/.cache/s5100/cores/scummvm`
oder in `$SCUMMVM_SRC`.
