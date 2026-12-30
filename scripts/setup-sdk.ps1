# Setup sekali: JAVA_HOME (JDK 21) + Android SDK (cmdline-tools + Android CLI, platform 36, build-tools 36.0.0).
# Pakai: .\scripts\setup-sdk.ps1   (aman dijalanin ulang; yang udah ada di-skip)
$ErrorActionPreference = 'Stop'
$proj    = Split-Path $PSScriptRoot -Parent
$sdkRoot = if ($env:ANDROID_HOME) {
    $env:ANDROID_HOME
} elseif ($env:ANDROID_SDK_ROOT) {
    $env:ANDROID_SDK_ROOT
} else {
    Join-Path $env:LOCALAPPDATA 'Android\Sdk'
}
$cltVer  = '17093898'
$cltSha1 = '967EC3B35648FEC8BB5720E2745B04073767A1CE'   # dari repository2-3.xml resmi Google
$pkgs    = @('platforms/android-36', 'build-tools/36.0.0') # format Android CLI (pakai "/", bukan ";")

function Step($t) { Write-Host "`n=== $t ===" -ForegroundColor Cyan }

Step '1/4 JDK 21'
$jdkHome = $env:JAVA_HOME
if (-not $jdkHome) {
    throw 'Set JAVA_HOME to the root directory of an installed JDK 21.'
}
if (-not (Test-Path (Join-Path $jdkHome 'bin\javac.exe'))) {
    throw 'Set JAVA_HOME to the root directory of an installed JDK 21.'
}
$jdkRelease = Join-Path $jdkHome 'release'
if (-not (Test-Path $jdkRelease) -or (Get-Content $jdkRelease -Raw) -notmatch '(?m)^JAVA_VERSION="21(?:\.|")') {
    throw 'JAVA_HOME must point to a JDK 21 installation.'
}
[Environment]::SetEnvironmentVariable('JAVA_HOME', $jdkHome, 'User')
$env:JAVA_HOME = $jdkHome
& "$env:JAVA_HOME\bin\java.exe" -version

Step '2/4 Android cmdline-tools'
[Environment]::SetEnvironmentVariable('ANDROID_HOME', $sdkRoot, 'User')
$env:ANDROID_HOME = $sdkRoot
$bin = "$sdkRoot\cmdline-tools\latest\bin"
if (Test-Path "$bin\sdkmanager.bat") {
    Write-Host 'Udah ada, skip download.'
} else {
    $zip = "$env:TEMP\commandlinetools-win-$cltVer.zip"
    Write-Host 'Download ~148 MB...'
    Invoke-WebRequest "https://dl.google.com/android/repository/commandlinetools-win-${cltVer}_latest.zip" -OutFile $zip
    $h = (Get-FileHash $zip -Algorithm SHA1).Hash
    if ($h -ne $cltSha1) { Remove-Item $zip; throw "Hash SHA1 beda ($h). Download korup, jalanin ulang script." }
    Write-Host 'Hash cocok.'
    $tmp = "$env:TEMP\clt-$cltVer"
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    Expand-Archive $zip $tmp
    New-Item -ItemType Directory -Force "$sdkRoot\cmdline-tools" | Out-Null
    Move-Item "$tmp\cmdline-tools" "$sdkRoot\cmdline-tools\latest"
    Remove-Item $zip, $tmp -Recurse -Force
}

Step '3/4 platform 36 + build-tools 36.0.0 (Android CLI)'
$cli = "$bin\android.exe"
if (-not (Test-Path $cli)) { throw "android.exe nggak ada di $bin" }
& $cli --sdk=$sdkRoot sdk install @pkgs
if (-not (Test-Path "$sdkRoot\platforms\android-36\android.jar") -or -not (Test-Path "$sdkRoot\build-tools\36.0.0")) {
    throw 'Install paket SDK gagal. Cek koneksi, terus jalanin ulang script.'
}

Step '4/4 local.properties'
Set-Content "$proj\local.properties" "sdk.dir=$($sdkRoot.Replace('\', '/'))"
Write-Host "Ditulis: $proj\local.properties"

Write-Host "`n=== CEK ===" -ForegroundColor Green
"JAVA_HOME    = $env:JAVA_HOME"
"ANDROID_HOME = $env:ANDROID_HOME"
"platform 36  = $(Test-Path "$sdkRoot\platforms\android-36\android.jar")"
"build-tools  = $(Test-Path "$sdkRoot\build-tools\36.0.0")"
'Kalau dua baris terakhir True -> lanjut .\scripts\new-keystore.ps1'
