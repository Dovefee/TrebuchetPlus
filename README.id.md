# TrebuchetPlus

[English](README.md) | [Bahasa Indonesia](README.id.md)

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-11%20(Launcher3%2FTrebuchet)-green)
![API](https://img.shields.io/badge/Xposed%20API-82-orange)

Modul Xposed (API 82) untuk AOSP Launcher3/Trebuchet (`com.android.launcher3`).

## Fitur
- **Stacking recents ala iOS** (implementasi *clean-room*)
- **Recents tweaks:** Tombol Clear all, sudut bulat, kartu lebih kecil, ikon & nama aplikasi, background gelap
- **Info RAM & suhu** di recents
- **Double-tap to sleep** di area kosong layar utama
- **Tile Quick Settings** untuk Screenshot & Lock

> **Known Issue:** Tumpukan kartu kiri sempat berkedip saat swipe-up dari aplikasi ditahan.

## Cara Pakai
1. Download APK terbaru dari halaman **Releases**.
2. Aktifkan **TrebuchetPlus** di Xposed / LSPosed / Vector dan centang **`com.android.launcher3`**.
3. Restart Trebuchet atau reboot HP.

*(Uninstall mod stacking recents lain sebelum mengaktifkan fitur stacking di modul ini.)*

## Build
- **Otomatis:** Push ke `main` atau bikin tag `v*` untuk build lewat GitHub Actions.
- **Manual:** `./gradlew assembleDebug` (Linux/macOS) atau `.\gradlew.bat assembleDebug` (Windows).

## Lisensi
[MIT License](LICENSE)
