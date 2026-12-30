# Bikin keystore sendiri + keystore.properties (di-ignore git).
# Pakai: .\scripts\new-keystore.ps1
# Kalau keystore udah ada, nggak dibikin ulang: cuma cek password + tulis ulang keystore.properties.
# Override lokasi dengan TREBUCHETPLUS_KEYSTORE atau parameter -KeyStore.
param([string]$KeyStore)
$ErrorActionPreference = 'Stop'
$proj    = Split-Path $PSScriptRoot -Parent
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
if (-not (Test-Path $keytool)) { throw 'keytool nggak ketemu. Jalanin .\scripts\setup-sdk.ps1 dulu.' }
if (-not $KeyStore) {
    $KeyStore = if ($env:TREBUCHETPLUS_KEYSTORE) {
        $env:TREBUCHETPLUS_KEYSTORE
    } else {
        Join-Path $env:USERPROFILE '.android\trebuchetplus.p12'
    }
}

$isNew = -not (Test-Path $KeyStore)
Write-Host 'Bikin password: huruf/angka biasa, min. 6 karakter, JANGAN pakai \ . Ketikan nggak kelihatan, itu normal.'
$kp = [Net.NetworkCredential]::new('', (Read-Host 'Password keystore' -AsSecureString)).Password
if ($isNew) {
    $kp2 = [Net.NetworkCredential]::new('', (Read-Host 'Ulangi password' -AsSecureString)).Password
    if ($kp -ne $kp2) { throw 'Password nggak sama, jalanin ulang.' }
}
if ($kp.Length -lt 6 -or $kp.Contains('\')) { throw 'Password min. 6 karakter dan tanpa \' }

$env:TP_KS = $kp
try {
    if ($isNew) {
        New-Item -ItemType Directory -Force (Split-Path $KeyStore) | Out-Null
        & $keytool -genkeypair -storetype PKCS12 -keystore $KeyStore -alias trebuchetplus `
            -keyalg RSA -keysize 4096 -validity 10000 -dname 'CN=TrebuchetPlus' `
            -storepass:env TP_KS -keypass:env TP_KS
        if ($LASTEXITCODE -ne 0) { throw 'keytool gagal bikin keystore' }
        Write-Host "Keystore dibikin: $KeyStore" -ForegroundColor Green
    } else {
        & $keytool -list -keystore $KeyStore -storepass:env TP_KS | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Password salah buat keystore yang udah ada' }
        Write-Host "Keystore lama dipakai: $KeyStore" -ForegroundColor Green
    }
} finally {
    Remove-Item Env:TP_KS -ErrorAction SilentlyContinue
}

$path = $KeyStore.Replace('\', '/')
Set-Content "$proj\keystore.properties" @(
    "storeFile=$path"
    'keyAlias=trebuchetplus'
    "storePassword=$kp"
    "keyPassword=$kp"
)
Write-Host "Ditulis: $proj\keystore.properties (nggak ikut ke git)"
Write-Host 'PENTING: backup file keystore + password di lokasi aman. Hilang = nggak bisa update module tanpa uninstall.' -ForegroundColor Yellow
