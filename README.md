# TrebuchetPlus

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-11%20(AOSP%20Launcher3%2FTrebuchet)-green)
![API](https://img.shields.io/badge/Xposed%20API-82%20(Legacy)-orange)

Module Xposed (API legacy 82) untuk proses Launcher3/Trebuchet (`com.android.launcher3`).  
Bukan launcher baru dan bukan pengganti atau modifikasi APK Trebuchet.

## Fitur & Roadmap

| Versi | Deskripsi | Status |
|---|---|---|
| **v0.1.0** | Setup project + log `OK`/`MISS` per hook | ✅ Stabil |
| **v0.2.0** | Tile QS Screenshot + Lock (`TileService` + `AccessibilityService`) | ✅ Stabil |
| **v0.3.0** | Double tap to sleep di area kosong home (`WorkspaceTouchListener.onTouch`) | ✅ Stabil |
| **v0.4.0** | Stacking recents (`StackingRecents`, clean-room) | ✅ Stabil |
| **v0.5.0** | Info RAM & suhu (baterai/CPU) di recents | ✅ Stabil |
| **v0.6.x** | Recents ala iOS: tombol Clear all di samping Screenshot, sudut bulat, kartu lebih kecil, ikon + nama app di atas kartu, menu ringkas, scrim background gelap | ✅ Stabil (`v0.6.9`) |

> **Known Issue:** Tumpukan kartu kiri sempat berkedip saat swipe-up dari aplikasi ditahan (detail teknis ada di [AGENTS.md](AGENTS.md) bagian 7).

## Cara Pakai (User)

1. Install APK dari halaman **Releases** (atau build sendiri dari source).
2. Aktifkan modul di Xposed/LSPosed/Vector:
   **Modules → TrebuchetPlus → ON → centang `com.android.launcher3`**.
3. Restart Trebuchet / reboot perangkat.

*(Catatan: Uninstall mod stacking recents lain sebelum mengaktifkan fitur stacking di modul ini.)*

## Build & Pengembangan (Windows, PowerShell 7)

Tanpa Android Studio:

```powershell
# Setup sekali di awal
.\scripts\setup-sdk.ps1      # Konfigurasi JAVA_HOME (JDK 21) + Android SDK + local.properties
.\scripts\new-keystore.ps1   # Buat keystore sendiri + keystore.properties

# Build debug APK (output: app\build\outputs\apk\debug\app-debug.apk)
.\gradlew.bat assembleDebug

# Build release APK (output: ..\TrebuchetPlus-apk\TrebuchetPlus-vX.Y.Z.apk)
.\scripts\release.ps1

# Deploy & cek log
.\scripts\deploy.ps1
