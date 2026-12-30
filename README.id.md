# TrebuchetPlus

[English](README.md) | [Bahasa Indonesia](README.id.md)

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

## Build & Pengembangan

### Otomatis (GitHub Actions)
Push ke branch `main` atau buat tag `v*` untuk otomatis build APK lewat `.github/workflows/build.yml`.

### Windows (PowerShell 7, tanpa Android Studio)
```powershell
.\scripts\setup-sdk.ps1      # Konfigurasi JAVA_HOME (JDK 21) + Android SDK + local.properties
.\scripts\new-keystore.ps1   # Buat keystore sendiri + keystore.properties
.\gradlew.bat assembleDebug  # Output: app\build\outputs\apk\debug\app-debug.apk
.\scripts\release.ps1        # Build release APK
.\scripts\deploy.ps1         # Deploy & cek log
```

### Linux / macOS
```bash
./gradlew assembleDebug
```

## Catatan Arsitektur

Konteks pengembangan lengkap tersedia di [AGENTS.md](AGENTS.md).
- Semua hook melalui `Hooks.hook(...)` (`OK`/`MISS` logging, gagal tidak menyebabkan crash).
- Toggle per fitur; satu fitur satu build.
- Keystore dan kredensial selalu berada di luar repository.
- **`StackingRecents`** adalah implementasi *clean-room* independen untuk AOSP Launcher3/Trebuchet.

## Lisensi

Proyek ini dirilis di bawah lisensi [MIT](LICENSE).
