#!/bin/bash
# Builds everything and assembles the installer package dist/jxd-s5100-<version>.zip
#   tools/make_release.sh            (cores must exist in emu/cores, see emu/build_cores.sh)
# Needs: JDK 17, Android SDK (platform 15, build-tools 34), NDK r18b, Python 3 + Pillow,
# the ScummVM 2.9.1 source (themes + engine data) in $SCUMMVM_SRC. See docs/building.md.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SCUMMVM_SRC="${SCUMMVM_SRC:-$HOME/.cache/s5100/cores/scummvm}"
VER=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$ROOT/launcher/AndroidManifest.xml" | head -1)
OUT="$ROOT/dist/jxd-s5100-$VER"

for c in gambatte gpsp fceumm snes9x2005 picodrive scummvm; do
  [ -f "$ROOT/emu/cores/$c.so" ] || { echo "core missing: emu/cores/$c.so (run emu/build_cores.sh)"; exit 1; }
done

echo "== launcher";   "$ROOT/launcher/build.sh" | tail -1
echo "== emulator";   "$ROOT/emu/build.sh" | tail -1
echo "== boot images"; python3 -I -W ignore "$ROOT/boot/make_boot_images.py"
echo "== vsync daemon"; "$ROOT/vsyncd/build.sh" | tail -1

rm -rf "$OUT" && mkdir -p "$OUT/files/scummvm/theme" "$OUT/files/scummvm/extra"
cp "$ROOT/install/"*.sh "$ROOT/install/"*.command "$ROOT/install/"*.bat "$ROOT/install/"*.ps1 "$ROOT/install/"packages-*.txt "$OUT/"
cp "$ROOT/launcher/build/S5100Home.apk" "$ROOT/emu/build/S5100Emu.apk" "$OUT/files/"
cp "$ROOT/tuning/90gametune" "$ROOT/boot/out/bootanimation.zip" "$ROOT/boot/out/logo.bmp" "$ROOT/vsyncd/build/s5100-vsyncd" "$OUT/files/"
cp "$SCUMMVM_SRC"/gui/themes/*.zip "$SCUMMVM_SRC/gui/themes/gui-icons.dat" "$OUT/files/scummvm/theme/"
for f in "$SCUMMVM_SRC"/dists/engine-data/*.dat "$SCUMMVM_SRC"/dists/engine-data/*.tbl \
         "$SCUMMVM_SRC"/dists/engine-data/*.cpt "$SCUMMVM_SRC"/dists/engine-data/helpdialog.zip; do
  [ "$(basename "$f")" = fonts-cjk.dat ] && continue      # 37 MB, only for CJK games
  cp "$f" "$OUT/files/scummvm/extra/"
done
printf '[scummvm]\nbrowser_lastpath=/mnt/sdcard/ROMS/ScummVM\nthemepath=/mnt/sdcard/ROMS/bios/scummvm/theme\nextrapath=/mnt/sdcard/ROMS/bios/scummvm/extra\nsavepath=/mnt/sdcard/ROMS/saves/scummvm\ngui_theme=scummremastered\n' > "$OUT/files/scummvm.ini"
cp "$ROOT/LICENSE" "$ROOT/THIRD_PARTY.md" "$ROOT/THIRD_PARTY.de.md" "$OUT/"
cat > "$OUT/LIESMICH.txt" <<TXT
JXD S5100 - Installationspaket $VER
==================================

1. Am JXD: Einstellungen > Entwickleroptionen > USB-Debugging einschalten.
2. JXD per USB-Kabel mit dem Computer verbinden.
3. Installer starten:
     macOS:   Rechtsklick auf install.command > Öffnen
     Linux:   ./install.sh im Terminal
     Windows: Doppelklick auf install.bat
4. Den Fragen folgen. Zuerst wird der komplette Gerätespeicher gesichert
   (Ordner backup-... neben dem Installer - bitte aufheben!).

Rückgängig machen: uninstall.command / uninstall.sh / uninstall.bat
Anleitung und Hilfe: https://github.com/MorastBlitz/jxd-s5100
TXT
chmod +x "$OUT/"*.sh "$OUT/"*.command
(cd "$ROOT/dist" && rm -f "jxd-s5100-$VER.zip" && zip -q -r "jxd-s5100-$VER.zip" "jxd-s5100-$VER")
ls -l "$ROOT/dist/jxd-s5100-$VER.zip"
