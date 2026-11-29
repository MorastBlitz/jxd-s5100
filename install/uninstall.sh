#!/bin/bash
# JXD S5100 - Uninstall (macOS / Linux): switches all apps back on, removes launcher,
# emulator, tuning and boot animation, and restores the original boot logo from the backup.
set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
c_g=$'\033[1;32m'; c_y=$'\033[1;33m'; c_r=$'\033[1;31m'; c_0=$'\033[0m'
say()  { echo "${c_g}>>${c_0} $*"; }
warn() { echo "${c_y}!!${c_0} $*"; }
die()  { echo "${c_r}FEHLER:${c_0} $*"; read -r -p "Enter ... " _; exit 1; }
askY() { local a; read -r -p "$1 [J/n] " a; [ -z "$a" ] || [ "$a" = "j" ] || [ "$a" = "J" ] || [ "$a" = "y" ]; }

ADB="$(command -v adb 2>/dev/null)"
[ -z "$ADB" ] && [ -x "$DIR/tools/platform-tools/adb" ] && ADB="$DIR/tools/platform-tools/adb"
[ -z "$ADB" ] && die "adb nicht gefunden (install.sh lädt es herunter)."
adb() { "$ADB" "$@" </dev/null; }

echo; echo "${c_g}JXD S5100 // Deinstallation${c_0}"; echo
say "Warte auf das Gerät (USB-Debugging an) ..."
adb wait-for-device
ROOT=none
if adb shell id | grep -q "uid=0"; then ROOT=adb; elif adb shell su -c id | grep -q "uid=0"; then ROOT=su; fi
rsh() { if [ $ROOT = su ]; then adb shell "su -c '$*'"; else adb shell "$*"; fi; }

askY "Alles zurücksetzen (Apps wieder an, Launcher/Emulator/Tuning entfernen)?" || exit 0
if [ $ROOT != none ]; then
  rsh "mount -o remount,rw /system" >/dev/null 2>&1
  say "Verschobene System-Apps zurück"
  for a in $(adb shell "ls /system/app-disabled 2>/dev/null" | tr -d '\r'); do
    rsh "mv /system/app-disabled/$a /system/app/$a" && echo "   $a"
  done
  say "Apps wieder einschalten"
  grep -v '^#' "$DIR/packages-disable.txt" | grep -v '^$' | while read -r p; do
    rsh "pm enable $p" >/dev/null 2>&1
  done
  say "Tuning, Boot-Animation und Launcher entfernen"
  rsh "rm -f /system/etc/init.d/90gametune /system/media/bootanimation.zip /system/xbin/s5100-vsyncd"
  rsh "[ -f /system/etc/init.d/04optigovernor ] && chmod 755 /system/etc/init.d/04optigovernor"
  rsh "rm -f /system/app/S5100Home.apk"
fi
adb uninstall org.s5100.home >/dev/null 2>&1
adb uninstall org.s5100.emu >/dev/null 2>&1

BK=$(ls -d "$DIR"/backup-* 2>/dev/null | head -1)
if [ -n "$BK" ] && [ -f "$BK/mtd1.img" ] && [ $ROOT != none ]; then
  if askY "Original-Startlogo aus der Sicherung $(basename "$BK") zurückschreiben?"; then
    adb push "$BK/mtd1.img" /mnt/sdcard/logo_orig.img >/dev/null
    rsh "flash_image logo /mnt/sdcard/logo_orig.img >/dev/null && flash_image aml_logo /mnt/sdcard/logo_orig.img >/dev/null && rm /mnt/sdcard/logo_orig.img"
    say "Startlogo zurückgeschrieben"
  fi
else
  warn "Keine Sicherung gefunden - das Startlogo bleibt."
fi
say "Spiele, Spielstände und der Ordner ROMS auf der SD-Karte bleiben erhalten."
askY "Gerät jetzt neu starten?" && adb reboot
