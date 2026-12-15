# Build -> install -> restart Trebuchet -> tampilkan log TrebuchetPlus.
# Pakai: .\scripts\deploy.ps1            (build debug + install)
#        .\scripts\deploy.ps1 -NoBuild   (install APK yang udah ada)
param([switch]$NoBuild)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true   # stop kalau gradlew/adb gagal
Set-Location (Split-Path $PSScriptRoot -Parent)

if (-not $NoBuild) { .\gradlew.bat assembleDebug }

$apk = 'app\build\outputs\apk\debug\app-debug.apk'
adb.exe install -r $apk
adb.exe logcat -c
adb.exe shell am force-stop com.android.launcher3
adb.exe shell am start -a android.intent.action.MAIN -c android.intent.category.HOME | Out-Null
Write-Host '--- log TrebuchetPlus (Ctrl+C buat berhenti) ---'
$PSNativeCommandUseErrorActionPreference = $false
adb.exe logcat -s TrebuchetPlus:V
