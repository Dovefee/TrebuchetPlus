# Build APK release (di-sign keystore sendiri) lalu salin ke folder di luar repo.
# Pakai: .\scripts\release.ps1
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
Set-Location (Split-Path $PSScriptRoot -Parent)

$ver = ((Select-String app\build.gradle.kts -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value)
.\gradlew.bat assembleRelease

$src = 'app\build\outputs\apk\release\app-release.apk'
$outDir = Join-Path (Split-Path (Get-Location) -Parent) 'TrebuchetPlus-apk'
New-Item -ItemType Directory -Force $outDir | Out-Null
$dst = Join-Path $outDir "TrebuchetPlus-v$ver.apk"
Copy-Item $src $dst -Force
& "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat" verify --print-certs $dst | Select-String 'DN'
Write-Host "APK: $dst" -ForegroundColor Green
