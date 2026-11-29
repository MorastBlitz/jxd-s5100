# JXD S5100 - Uninstall (Windows). Start with uninstall.bat.
$Dir = Split-Path -Parent $MyInvocation.MyCommand.Path
function Say($t) { Write-Host ">> $t" -ForegroundColor Green }
function AskY($t) { $a = Read-Host "$t [J/n]"; return ($a -eq "" -or $a -match "^[jJyY]") }
$Adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $Adb) { $Adb = Join-Path $Dir "tools\platform-tools\adb.exe" }
if (-not (Test-Path $Adb)) { Write-Host "adb nicht gefunden (install.bat lädt es herunter)."; Read-Host; exit 1 }
function A { & $Adb @args }
function Sh($cmd) { (& $Adb shell $cmd) -join "`n" }

Write-Host "JXD S5100 // Deinstallation" -ForegroundColor Green
A wait-for-device
$Root = "none"
if ((Sh "id") -match "uid=0") { $Root = "adb" } elseif ((Sh "su -c id") -match "uid=0") { $Root = "su" }
function R($cmd) { if ($Root -eq "su") { Sh "su -c '$cmd'" } else { Sh $cmd } }
if (-not (AskY "Alles zurücksetzen?")) { exit 0 }
if ($Root -ne "none") {
    R "mount -o remount,rw /system" | Out-Null
    foreach ($a in ((Sh "ls /system/app-disabled 2>/dev/null") -split "`n")) {
        $a = $a.Trim(); if ($a) { R "mv /system/app-disabled/$a /system/app/$a" | Out-Null; Write-Host "   $a" }
    }
    foreach ($p in Get-Content (Join-Path $Dir "packages-disable.txt")) {
        if ($p -match "^\s*#" -or $p.Trim() -eq "") { continue }
        R "pm enable $p" | Out-Null
    }
    R "rm -f /system/etc/init.d/90gametune /system/media/bootanimation.zip /system/app/S5100Home.apk /system/xbin/s5100-vsyncd" | Out-Null
    R "[ -f /system/etc/init.d/04optigovernor ] && chmod 755 /system/etc/init.d/04optigovernor" | Out-Null
}
A uninstall org.s5100.home | Out-Null
A uninstall org.s5100.emu | Out-Null
$bk = Get-ChildItem -Directory $Dir -Filter "backup-*" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($bk -and (Test-Path (Join-Path $bk.FullName "mtd1.img")) -and $Root -ne "none") {
    if (AskY "Original-Startlogo aus $($bk.Name) zurückschreiben?") {
        A push (Join-Path $bk.FullName "mtd1.img") /mnt/sdcard/logo_orig.img | Out-Null
        R "flash_image logo /mnt/sdcard/logo_orig.img >/dev/null && flash_image aml_logo /mnt/sdcard/logo_orig.img >/dev/null && rm /mnt/sdcard/logo_orig.img" | Out-Null
    }
}
Say "Spiele und Spielstände auf der SD-Karte bleiben erhalten."
if (AskY "Gerät jetzt neu starten?") { A reboot }
