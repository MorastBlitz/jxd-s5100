#!/bin/bash
# JXD S5100 - Installer (macOS / Linux)
# Installs S5100 Home (launcher), S5100 Emu (emulators + ScummVM), tuning, boot images
# and switches off unneeded apps. Makes a full backup first. Undo: uninstall.sh
#
#   ./install.sh            interactive installation
#   ./install.sh --dry-run  only show what would be done (reads from the device, changes nothing)

set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
FILES="$DIR/files"
DRY=0
[ "${1:-}" = "--dry-run" ] && DRY=1

# ------------------------------------------------------------------ output helpers
c_g=$'\033[1;32m'; c_y=$'\033[1;33m'; c_r=$'\033[1;31m'; c_0=$'\033[0m'
say()  { echo "${c_g}>>${c_0} $*"; }
warn() { echo "${c_y}!!${c_0} $*"; }
die()  { echo "${c_r}FEHLER:${c_0} $*"; echo; read -r -p "Enter zum Beenden ... " _; exit 1; }
ask()  { local a; read -r -p "$1 [j/N] " a; [ "$a" = "j" ] || [ "$a" = "J" ] || [ "$a" = "y" ]; }
askY() { local a; read -r -p "$1 [J/n] " a; [ -z "$a" ] || [ "$a" = "j" ] || [ "$a" = "J" ] || [ "$a" = "y" ]; }

echo
echo "${c_g}JXD S5100 // Installation${c_0}"
echo "Launcher, Emulatoren (GB/GBC/GBA/NES/SNES/Mega Drive/Master System/Game Gear), ScummVM"
[ $DRY = 1 ] && warn "Probelauf: es wird nichts verändert."
echo

# ------------------------------------------------------------------ adb
ADB=""
if command -v adb >/dev/null 2>&1; then ADB="$(command -v adb)"; fi
[ -z "$ADB" ] && [ -x "$DIR/tools/platform-tools/adb" ] && ADB="$DIR/tools/platform-tools/adb"
if [ -z "$ADB" ]; then
  warn "Das Programm 'adb' (Android Platform Tools von Google) fehlt."
  if askY "Jetzt von Google herunterladen (ca. 15 MB)?"; then
    case "$(uname -s)" in
      Darwin) URL=https://dl.google.com/android/repository/platform-tools-latest-darwin.zip ;;
      *)      URL=https://dl.google.com/android/repository/platform-tools-latest-linux.zip ;;
    esac
    mkdir -p "$DIR/tools"
    curl -fL -o "$DIR/tools/pt.zip" "$URL" || die "Download fehlgeschlagen."
    (cd "$DIR/tools" && unzip -q -o pt.zip && rm pt.zip) || die "Entpacken fehlgeschlagen."
    ADB="$DIR/tools/platform-tools/adb"
  else
    die "Ohne adb geht es nicht. Download: https://developer.android.com/tools/releases/platform-tools"
  fi
fi
adb() { "$ADB" "$@" </dev/null; }   # never let adb eat the loops' stdin

say "Bitte am Gerät USB-Debugging einschalten (Einstellungen > Entwickleroptionen)"
say "und das Gerät per USB anschließen. Warte auf das Gerät ..."
adb start-server >/dev/null 2>&1
adb wait-for-device || die "Kein Gerät gefunden."
[ "$(adb get-state 2>/dev/null)" = "device" ] || die "Gerät nicht bereit (am Gerät die USB-Debugging-Anfrage bestätigen?)"

# ------------------------------------------------------------------ root
ROOT=none
if adb shell id 2>/dev/null | grep -q "uid=0"; then ROOT=adb
elif adb shell su -c id 2>/dev/null | grep -q "uid=0"; then ROOT=su
fi
# run a command on the device with root rights
rsh() {
  if [ $ROOT = su ]; then adb shell "su -c '$*'"; else adb shell "$*"; fi
}
# same, but only executed when not in dry-run mode
run() {
  if [ $DRY = 1 ]; then echo "   [probe] $*"; return 0; fi
  rsh "$@"
}
push() {   # push <local> <device path>
  if [ $DRY = 1 ]; then echo "   [probe] push $(basename "$1") -> $2"; return 0; fi
  adb push "$1" "$2" >/dev/null || die "Kopieren fehlgeschlagen: $1"
}

# ------------------------------------------------------------------ device check
MODEL=$(adb shell getprop ro.product.model | tr -d '\r')
ANDROID=$(adb shell getprop ro.build.version.release | tr -d '\r')
HW=$(adb shell cat /proc/cpuinfo | tr -d '\r' | grep -i '^Hardware' | sed 's/.*: //')
ABI=$(adb shell getprop ro.product.cpu.abi | tr -d '\r')
MTD=$(adb shell cat /proc/mtd 2>/dev/null | tr -d '\r')
S5100=0
if echo "$HW" | grep -qi "MESON3" && echo "$MTD" | grep -q '"aml_logo"' && echo "$MTD" | grep -q '"logo"'; then S5100=1; fi
NEON=0; adb shell cat /proc/cpuinfo | grep -qi neon && NEON=1

echo
say "Gerät:   $MODEL, Android $ANDROID, $ABI"
say "Chip:    $HW"
say "Root:    $( [ $ROOT = none ] && echo nein || echo "ja ($ROOT)")"
if [ $S5100 = 1 ]; then
  say "Erkannt: JXD S5100 (Amlogic AML8726-M) - alle Funktionen möglich"
else
  warn "Das ist offenbar kein JXD S5100. Möglich ist nur die einfache Installation"
  warn "(Launcher + Emulator als normale Apps). Siehe docs/compatibility.de.md"
fi
[ "$ABI" = "armeabi-v7a" ] || warn "Prozessor-ABI '$ABI': der Emulator braucht armeabi-v7a."
[ $NEON = 1 ] || warn "Der Prozessor meldet kein NEON - die Emulator-Kerne laufen dann nicht."
echo

if [ $S5100 = 1 ] && [ $ROOT != none ]; then
  echo "1) Vollständige Installation (empfohlen)"
  echo "2) Nur Launcher und Emulator installieren"
  echo "3) Abbrechen"
  read -r -p "Auswahl [1]: " MODE; MODE=${MODE:-1}
else
  echo "1) Launcher und Emulator als Apps installieren"
  echo "2) Abbrechen"
  read -r -p "Auswahl [1]: " m; [ "${m:-1}" = "1" ] && MODE=2 || MODE=3
fi
[ "$MODE" = "3" ] && { say "Abgebrochen."; exit 0; }

for f in S5100Home.apk S5100Emu.apk s5100-vsyncd; do [ -f "$FILES/$f" ] || die "Datei fehlt: files/$f (bitte das komplette Release-Paket entpacken)"; done

# ------------------------------------------------------------------ backup
if [ "$MODE" = "1" ]; then
  echo
  say "Schritt 1/6: Sicherung des kompletten Gerätespeichers"
  echo "   Damit lässt sich alles wieder herstellen. Dauer ca. 15 Minuten, Platz: ca. 1,8 GB"
  echo "   auf der SD-Karte (vorübergehend) und auf diesem Computer."
  EXIST=$(ls -d "$DIR"/backup-* 2>/dev/null | head -1)
  DO_BACKUP=1
  if [ -n "$EXIST" ]; then
    say "Vorhandene Sicherung gefunden: $(basename "$EXIST")"
    askY "Diese verwenden und keine neue anlegen?" && DO_BACKUP=0
  fi
  if [ $DO_BACKUP = 1 ]; then
    FREE=$(adb shell "busybox df -k /mnt/sdcard 2>/dev/null | busybox tail -n 1" | tr -d '\r' | awk '{print $(NF-2)}')
    if [ -n "$FREE" ] && [ "$FREE" -lt 1900000 ] 2>/dev/null; then die "Zu wenig Platz auf der SD-Karte (frei: $((FREE/1024)) MB, nötig: ca. 1900 MB)."; fi
    BK="$DIR/backup-$(date +%Y%m%d-%H%M)"
    if [ $DRY = 1 ]; then
      echo "   [probe] Sicherung von mtd0-mtd7 nach $BK"
    else
      mkdir -p "$BK"
      rsh "mkdir -p /mnt/sdcard/s5100_backup"
      for i in 0 1 2 3 4 5 6 7; do
        name=$(echo "$MTD" | grep "^mtd$i:" | sed 's/.*"\(.*\)"/\1/')
        echo "   mtd$i ($name) ..."
        rsh "dd if=/dev/mtd/mtd${i}ro of=/mnt/sdcard/s5100_backup/mtd$i.img bs=1048576 2>/dev/null" || die "Sicherung mtd$i fehlgeschlagen"
      done
      rsh "cd /mnt/sdcard/s5100_backup && busybox md5sum mtd*.img > md5.txt && cat /proc/mtd > partitions.txt && getprop > getprop.txt && pm list packages -f > packages.txt"
      echo "   Übertrage auf diesen Computer ..."
      adb pull /mnt/sdcard/s5100_backup/. "$BK/" >/dev/null || die "Übertragen der Sicherung fehlgeschlagen"
      (cd "$BK" && for i in 0 1 2 3 4 5 6 7; do
         want=$(grep "mtd$i.img" md5.txt | awk '{print $1}')
         have=$( (md5 -q mtd$i.img 2>/dev/null || md5sum mtd$i.img | awk '{print $1}') )
         [ "$want" = "$have" ] || exit 1
       done) || die "Prüfsummen der Sicherung stimmen nicht."
      rsh "rm -r /mnt/sdcard/s5100_backup"
      say "Sicherung vollständig und geprüft: $(basename "$BK")"
    fi
  fi
fi

# ------------------------------------------------------------------ apps
echo
say "Schritt 2/6: Launcher und Emulator"
SYSOK=0
if [ "$MODE" = "1" ]; then
  run "mount -o remount,rw /system" >/dev/null 2>&1
  push "$FILES/S5100Home.apk" /mnt/sdcard/S5100Home.apk
  run "cp /mnt/sdcard/S5100Home.apk /system/app/S5100Home.apk && chmod 644 /system/app/S5100Home.apk && rm /mnt/sdcard/S5100Home.apk" && SYSOK=1
  # a newer copy in /data would shadow it: install the same version as update too
  [ $DRY = 1 ] || adb install -r "$FILES/S5100Home.apk" >/dev/null 2>&1
  say "S5100 Home als System-App installiert (wird nach dem Neustart zum Startbildschirm)"
else
  [ $DRY = 1 ] && echo "   [probe] adb install S5100Home.apk" || adb install -r "$FILES/S5100Home.apk" | tail -1
  warn "Als normale App installiert: Neustart/Ausschalten und Leistungsprofile gehen damit nicht."
fi
if [ $DRY = 1 ]; then echo "   [probe] adb install S5100Emu.apk"
else
  out=$(adb install -r "$FILES/S5100Emu.apk" 2>&1 | tail -1)
  if echo "$out" | grep -q "INCONSISTENT_CERTIFICATES"; then
    adb uninstall org.s5100.emu >/dev/null; out=$(adb install "$FILES/S5100Emu.apk" 2>&1 | tail -1)
  fi
  echo "$out" | grep -q Success || die "Emulator-Installation: $out"
fi
say "S5100 Emu installiert"

# ------------------------------------------------------------------ ROM folders + ScummVM data
echo
say "Schritt 3/6: Ordner auf der SD-Karte"
for d in "Nintendo - Game Boy" "Nintendo - Game Boy Color" "Nintendo - Game Boy Advance" "Nintendo - NES" \
         "Nintendo - SNES" "Sega - Mega Drive" "Sega - Master System" "Sega - Game Gear" "ScummVM" bios saves "saves/scummvm"; do
  run "mkdir -p '/mnt/sdcard/ROMS/$d'"
done
if [ -d "$FILES/scummvm" ]; then
  if [ $DRY = 1 ]; then echo "   [probe] push ScummVM-Daten -> /mnt/sdcard/ROMS/bios/scummvm"
  else adb push "$FILES/scummvm" /mnt/sdcard/ROMS/bios/ >/dev/null || warn "ScummVM-Daten konnten nicht kopiert werden"; fi
  if ! adb shell "[ -f /mnt/sdcard/ROMS/bios/scummvm.ini ] && echo yes" | grep -q yes; then
    push "$FILES/scummvm.ini" /mnt/sdcard/ROMS/bios/scummvm.ini
  fi
fi
say "Spiele gehören nach ROMS/<Konsole> auf der SD-Karte (oder über die Upload-Kachel)."

[ "$MODE" = "1" ] || { echo; say "Fertig. Launcher und Emulator sind installiert."; read -r -p "Enter ... " _; exit 0; }

# ------------------------------------------------------------------ tuning
echo
say "Schritt 4/6: Systemeinstellungen (CPU, Speicher, Display 59,8 Hz, Sensoren)"
if adb shell "grep -q init.d /init.rc && echo yes" | grep -q yes; then
  push "$DIR/files/90gametune" /mnt/sdcard/90gametune
  run "cp /mnt/sdcard/90gametune /system/etc/init.d/90gametune && chmod 755 /system/etc/init.d/90gametune && rm /mnt/sdcard/90gametune"
  run "[ -f /system/etc/init.d/04optigovernor ] && chmod 644 /system/etc/init.d/04optigovernor"
  push "$FILES/s5100-vsyncd" /mnt/sdcard/s5100-vsyncd
  run "cp /mnt/sdcard/s5100-vsyncd /system/xbin/s5100-vsyncd && chmod 755 /system/xbin/s5100-vsyncd && rm /mnt/sdcard/s5100-vsyncd"
  say "Startskript und Display-Synchronisation installiert"
else
  warn "Diese Firmware führt keine init.d-Skripte aus - Tuning übersprungen."
fi

# ------------------------------------------------------------------ boot images
echo
say "Schritt 5/6: Startbilder (MU/TH/UR-Logo und Boot-Animation)"
if askY "Startlogo und Boot-Animation ersetzen?"; then
  push "$FILES/bootanimation.zip" /mnt/sdcard/bootanimation.zip
  run "cp /mnt/sdcard/bootanimation.zip /system/media/bootanimation.zip && chmod 644 /system/media/bootanimation.zip && rm /mnt/sdcard/bootanimation.zip"
  if adb shell "[ -x /system/bin/flash_image ] && echo yes" | grep -q yes; then
    push "$FILES/logo.bmp" /mnt/sdcard/logo.bmp
    run "flash_image logo /mnt/sdcard/logo.bmp >/dev/null && flash_image aml_logo /mnt/sdcard/logo.bmp >/dev/null && rm /mnt/sdcard/logo.bmp"
    say "Startlogo geschrieben"
  else
    warn "flash_image fehlt - nur die Boot-Animation wurde ersetzt."
  fi
fi

# ------------------------------------------------------------------ debloat
echo
say "Schritt 6/6: Nicht benötigte Apps abschalten (Google-Dienste, Telefon, Systemleiste, ...)"
echo "   Spart RAM und macht das Gerät schneller. Alles lässt sich mit uninstall.sh zurückholen."
if askY "Apps abschalten?"; then
  grep -v '^#' "$DIR/packages-disable.txt" | grep -v '^$' | while read -r p; do
    if adb shell "pm path $p" 2>/dev/null | grep -q package:; then
      run "pm disable $p" >/dev/null && echo "   aus: $p"
    fi
  done
  run "mkdir -p /system/app-disabled"
  grep -v '^#' "$DIR/packages-move.txt" | grep -v '^$' | while read -r a; do
    if adb shell "[ -f /system/app/$a ] && echo yes" | grep -q yes; then
      run "mv /system/app/$a /system/app-disabled/$a" && echo "   verschoben: $a"
    fi
  done
fi

echo
say "Installation abgeschlossen."
if askY "Gerät jetzt neu starten?"; then [ $DRY = 1 ] || adb reboot; fi
echo
echo "Viel Spaß! Rückgängig machen: uninstall.sh"
read -r -p "Enter zum Beenden ... " _
