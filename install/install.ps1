# JXD S5100 - Installer (Windows). Start with install.bat (double-click).
# Same steps as install.sh: backup, launcher + emulator, folders, tuning, boot images, debloat.
$ErrorActionPreference = "Continue"
$Dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$Files = Join-Path $Dir "files"

function Say($t)  { Write-Host ">> $t" -ForegroundColor Green }
function Warn($t) { Write-Host "!! $t" -ForegroundColor Yellow }
function Die($t)  { Write-Host "FEHLER: $t" -ForegroundColor Red; Read-Host "Enter zum Beenden"; exit 1 }
function AskY($t) { $a = Read-Host "$t [J/n]"; return ($a -eq "" -or $a -match "^[jJyY]") }

Write-Host ""
Write-Host "JXD S5100 // Installation" -ForegroundColor Green
Write-Host ""

# ---------------------------------------------------------------- adb
$Adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
$Local = Join-Path $Dir "tools\platform-tools\adb.exe"
if (-not $Adb -and (Test-Path $Local)) { $Adb = $Local }
if (-not $Adb) {
    Warn "Das Programm 'adb' (Android Platform Tools von Google) fehlt."
    if (AskY "Jetzt von Google herunterladen (ca. 15 MB)?") {
        New-Item -ItemType Directory -Force -Path (Join-Path $Dir "tools") | Out-Null
        $zip = Join-Path $Dir "tools\pt.zip"
        try {
            [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
            Invoke-WebRequest "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" -OutFile $zip
            Expand-Archive $zip -DestinationPath (Join-Path $Dir "tools") -Force
            Remove-Item $zip
        } catch { Die "Download fehlgeschlagen: $_" }
        $Adb = $Local
    } else { Die "Ohne adb geht es nicht." }
}
function A { & $Adb @args }
function Sh($cmd) { (& $Adb shell $cmd) -join "`n" }

Say "Bitte am Gerät USB-Debugging einschalten und per USB anschließen. Warte ..."
Say "(Unter Windows kann ein ADB-Treiber nötig sein, siehe README.)"
A start-server | Out-Null
A wait-for-device

$Root = "none"
if ((Sh "id") -match "uid=0") { $Root = "adb" } elseif ((Sh "su -c id") -match "uid=0") { $Root = "su" }
function R($cmd) { if ($Root -eq "su") { Sh "su -c '$cmd'" } else { Sh $cmd } }

$Model = (Sh "getprop ro.product.model").Trim()
$Android = (Sh "getprop ro.build.version.release").Trim()
$Cpu = Sh "cat /proc/cpuinfo"
$Mtd = Sh "cat /proc/mtd"
$Hw = (($Cpu -split "`n") | Where-Object { $_ -match "^Hardware" }) -replace ".*:\s*", ""
$S5100 = ($Hw -match "MESON3") -and ($Mtd -match '"aml_logo"') -and ($Mtd -match '"logo"')

Write-Host ""
Say "Gerät: $Model, Android $Android"
Say "Chip:  $Hw"
Say ("Root:  " + $(if ($Root -eq "none") { "nein" } else { "ja ($Root)" }))
if ($S5100) { Say "Erkannt: JXD S5100 - alle Funktionen möglich" }
else { Warn "Kein JXD S5100 erkannt - nur Launcher + Emulator als Apps möglich (docs/compatibility.de.md)." }
Write-Host ""

if ($S5100 -and $Root -ne "none") {
    Write-Host "1) Vollständige Installation (empfohlen)"
    Write-Host "2) Nur Launcher und Emulator"
    Write-Host "3) Abbrechen"
    $Mode = Read-Host "Auswahl [1]"; if ($Mode -eq "") { $Mode = "1" }
} else {
    Write-Host "1) Launcher und Emulator als Apps installieren"
    Write-Host "2) Abbrechen"
    $m = Read-Host "Auswahl [1]"; if ($m -eq "" -or $m -eq "1") { $Mode = "2" } else { $Mode = "3" }
}
if ($Mode -eq "3") { exit 0 }
foreach ($f in "S5100Home.apk", "S5100Emu.apk", "s5100-vsyncd") { if (-not (Test-Path (Join-Path $Files $f))) { Die "Datei fehlt: files\$f" } }

# ---------------------------------------------------------------- backup
if ($Mode -eq "1") {
    Write-Host ""
    Say "Schritt 1/6: Sicherung des kompletten Gerätespeichers (ca. 15 Minuten, 1,8 GB)"
    $exist = Get-ChildItem -Directory $Dir -Filter "backup-*" -ErrorAction SilentlyContinue | Select-Object -First 1
    $do = $true
    if ($exist) { Say "Vorhandene Sicherung: $($exist.Name)"; if (AskY "Diese verwenden?") { $do = $false } }
    if ($do) {
        $bk = Join-Path $Dir ("backup-" + (Get-Date -Format "yyyyMMdd-HHmm"))
        New-Item -ItemType Directory -Force -Path $bk | Out-Null
        R "mkdir -p /mnt/sdcard/s5100_backup" | Out-Null
        foreach ($i in 0..7) {
            Write-Host "   mtd$i ..."
            R "dd if=/dev/mtd/mtd${i}ro of=/mnt/sdcard/s5100_backup/mtd$i.img bs=1048576 2>/dev/null" | Out-Null
        }
        R "cd /mnt/sdcard/s5100_backup && busybox md5sum mtd*.img > md5.txt && cat /proc/mtd > partitions.txt" | Out-Null
        Write-Host "   Übertrage auf diesen Computer ..."
        A pull /mnt/sdcard/s5100_backup/. $bk | Out-Null
        foreach ($line in Get-Content (Join-Path $bk "md5.txt")) {
            $want, $name = $line -split "\s+"
            $have = (Get-FileHash (Join-Path $bk $name) -Algorithm MD5).Hash.ToLower()
            if ($have -ne $want) { Die "Prüfsumme stimmt nicht: $name" }
        }
        R "rm -r /mnt/sdcard/s5100_backup" | Out-Null
        Say "Sicherung vollständig und geprüft: $(Split-Path -Leaf $bk)"
    }
}

# ---------------------------------------------------------------- apps
Write-Host ""
Say "Schritt 2/6: Launcher und Emulator"
if ($Mode -eq "1") {
    R "mount -o remount,rw /system" | Out-Null
    A push (Join-Path $Files "S5100Home.apk") /mnt/sdcard/S5100Home.apk | Out-Null
    R "cp /mnt/sdcard/S5100Home.apk /system/app/S5100Home.apk && chmod 644 /system/app/S5100Home.apk && rm /mnt/sdcard/S5100Home.apk" | Out-Null
    A install -r (Join-Path $Files "S5100Home.apk") | Out-Null
    Say "S5100 Home als System-App installiert"
} else {
    A install -r (Join-Path $Files "S5100Home.apk")
}
$out = (A install -r (Join-Path $Files "S5100Emu.apk")) -join " "
if ($out -match "INCONSISTENT_CERTIFICATES") { A uninstall org.s5100.emu | Out-Null; $out = (A install (Join-Path $Files "S5100Emu.apk")) -join " " }
if ($out -notmatch "Success") { Die "Emulator-Installation: $out" }
Say "S5100 Emu installiert"

# ---------------------------------------------------------------- folders
Write-Host ""
Say "Schritt 3/6: Ordner auf der SD-Karte"
foreach ($d in "Nintendo - Game Boy", "Nintendo - Game Boy Color", "Nintendo - Game Boy Advance", "Nintendo - NES",
               "Nintendo - SNES", "Sega - Mega Drive", "Sega - Master System", "Sega - Game Gear", "ScummVM", "bios", "saves", "saves/scummvm") {
    R "mkdir -p '/mnt/sdcard/ROMS/$d'" | Out-Null
}
if (Test-Path (Join-Path $Files "scummvm")) {
    A push (Join-Path $Files "scummvm") /mnt/sdcard/ROMS/bios/ | Out-Null
    if ((Sh "[ -f /mnt/sdcard/ROMS/bios/scummvm.ini ] && echo yes") -notmatch "yes") {
        A push (Join-Path $Files "scummvm.ini") /mnt/sdcard/ROMS/bios/scummvm.ini | Out-Null
    }
}
if ($Mode -ne "1") { Say "Fertig."; Read-Host "Enter"; exit 0 }

# ---------------------------------------------------------------- tuning
Write-Host ""
Say "Schritt 4/6: Systemeinstellungen"
if ((Sh "grep -q init.d /init.rc && echo yes") -match "yes") {
    A push (Join-Path $Files "90gametune") /mnt/sdcard/90gametune | Out-Null
    R "cp /mnt/sdcard/90gametune /system/etc/init.d/90gametune && chmod 755 /system/etc/init.d/90gametune && rm /mnt/sdcard/90gametune" | Out-Null
    R "[ -f /system/etc/init.d/04optigovernor ] && chmod 644 /system/etc/init.d/04optigovernor" | Out-Null
    A push (Join-Path $Files "s5100-vsyncd") /mnt/sdcard/s5100-vsyncd | Out-Null
    R "cp /mnt/sdcard/s5100-vsyncd /system/xbin/s5100-vsyncd && chmod 755 /system/xbin/s5100-vsyncd && rm /mnt/sdcard/s5100-vsyncd" | Out-Null
    Say "Startskript und Display-Synchronisation installiert"
} else { Warn "Keine init.d-Unterstützung - übersprungen." }

# ---------------------------------------------------------------- boot images
Write-Host ""
Say "Schritt 5/6: Startbilder"
if (AskY "Startlogo und Boot-Animation ersetzen?") {
    A push (Join-Path $Files "bootanimation.zip") /mnt/sdcard/bootanimation.zip | Out-Null
    R "cp /mnt/sdcard/bootanimation.zip /system/media/bootanimation.zip && chmod 644 /system/media/bootanimation.zip && rm /mnt/sdcard/bootanimation.zip" | Out-Null
    if ((Sh "[ -x /system/bin/flash_image ] && echo yes") -match "yes") {
        A push (Join-Path $Files "logo.bmp") /mnt/sdcard/logo.bmp | Out-Null
        R "flash_image logo /mnt/sdcard/logo.bmp >/dev/null && flash_image aml_logo /mnt/sdcard/logo.bmp >/dev/null && rm /mnt/sdcard/logo.bmp" | Out-Null
        Say "Startlogo geschrieben"
    }
}

# ---------------------------------------------------------------- debloat
Write-Host ""
Say "Schritt 6/6: Nicht benötigte Apps abschalten"
if (AskY "Apps abschalten?") {
    foreach ($p in Get-Content (Join-Path $Dir "packages-disable.txt")) {
        if ($p -match "^\s*#" -or $p.Trim() -eq "") { continue }
        if ((Sh "pm path $p") -match "package:") { R "pm disable $p" | Out-Null; Write-Host "   aus: $p" }
    }
    R "mkdir -p /system/app-disabled" | Out-Null
    foreach ($a in Get-Content (Join-Path $Dir "packages-move.txt")) {
        if ($a -match "^\s*#" -or $a.Trim() -eq "") { continue }
        if ((Sh "[ -f /system/app/$a ] && echo yes") -match "yes") { R "mv /system/app/$a /system/app-disabled/$a" | Out-Null; Write-Host "   verschoben: $a" }
    }
}

Write-Host ""
Say "Installation abgeschlossen."
if (AskY "Gerät jetzt neu starten?") { A reboot }
Read-Host "Enter zum Beenden"
