# TrebuchetPlus

[English](README.md) | [Bahasa Indonesia](README.id.md)

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-11%20(Launcher3%2FTrebuchet)-green)
![API](https://img.shields.io/badge/Xposed%20API-82-orange)

An Xposed module (API 82) for AOSP Launcher3/Trebuchet (`com.android.launcher3`).

## Features
- **iOS-style stacking recents** (clean-room implementation)
- **Recents tweaks:** Clear all button, rounded corners, scaled cards, icon & app label, darker scrim
- **RAM & temperature overlay** in recents
- **Double-tap to sleep** on empty home screen areas
- **Quick Settings tiles** for Screenshot & Lock

> **Known Issue:** The left card stack briefly flickers while holding a swipe-up gesture from an app.

## Install
1. Download the latest APK from **Releases**.
2. Enable **TrebuchetPlus** in Xposed / LSPosed / Vector and check **`com.android.launcher3`**.
3. Restart Trebuchet or reboot your device.

*(Uninstall any other stacking recents mod before enabling stacking here.)*

## Build
- **Automatic:** Push to `main` or create a `v*` tag to build via GitHub Actions.
- **Manual:** `./gradlew assembleDebug` (Linux/macOS) or `.\gradlew.bat assembleDebug` (Windows).

## License
[MIT License](LICENSE)
