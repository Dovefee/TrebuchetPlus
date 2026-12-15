# Build -> install -> restart Trebuchet -> tampilkan log TrebuchetPlus.
# Pakai: .\scripts\deploy.ps1            (build debug + install)
#        .\scripts\deploy.ps1 -NoBuild   (install APK yang udah ada)
param([switch]$NoBuild)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true   # stop kalau build/install gagal
Set-Location (Split-Path $PSScriptRoot -Parent)

if (-not $NoBuild) { .\gradlew.bat assembleDebug }

$apk = 'app\build\outputs\apk\debug\app-debug.apk'
adb.exe install -r $apk

# Dari sini ke bawah nggak fatal: kalau gagal, script tetap lanjut
$PSNativeCommandUseErrorActionPreference = $false
adb.exe logcat -c 2>$null
if ($LASTEXITCODE -ne 0) { Start-Sleep -Seconds 1; adb.exe logcat -c 2>$null }
if ($LASTEXITCODE -ne 0) { Write-Host 'logcat -c gagal (aman, log lama bisa ikut kelihatan)' -ForegroundColor Yellow }
Start-Sleep -Seconds 3; adb.exe shell am force-stop com.android.launcher3
adb.exe shell am start -a android.intent.action.MAIN -c android.intent.category.HOME | Out-Null
Write-Host '--- log TrebuchetPlus (Ctrl+C buat berhenti) ---'
adb.exe logcat -s TrebuchetPlus:V
