# TrebuchetPlus

[English](README.md) | [Bahasa Indonesia](README.id.md)

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/Android-11%20(AOSP%20Launcher3%2FTrebuchet)-green)
![API](https://img.shields.io/badge/Xposed%20API-82%20(Legacy)-orange)

An Xposed module (legacy API 82) for the AOSP Launcher3/Trebuchet process (`com.android.launcher3`).  
Not a standalone launcher and does not replace or modify the Trebuchet APK.

## Features & Roadmap

| Version | Description | Status |
|---|---|---|
| **v0.1.0** | Project setup + `OK`/`MISS` logging per hook | ✅ Stable |
| **v0.2.0** | Screenshot & Lock Quick Settings tiles (`TileService` + `AccessibilityService`) | ✅ Stable |
| **v0.3.0** | Double-tap to sleep on empty home screen areas (`WorkspaceTouchListener.onTouch`) | ✅ Stable |
| **v0.4.0** | Stacking recents (`StackingRecents`, clean-room) | ✅ Stable |
| **v0.5.0** | RAM & temperature (battery/CPU) info overlay in recents | ✅ Stable |
| **v0.6.x** | iOS-style recents: Clear all button next to Screenshot, rounded corners, scaled cards, icon + app label above card, compact task menu, darker scrim background | ✅ Stable (`v0.6.9`) |

> **Known Issue:** The left card stack briefly flickers when holding a swipe-up gesture from an app (see [AGENTS.md](AGENTS.md) section 7 for details).

## Usage

1. Download and install the APK from the **Releases** page (or build it yourself from source).
2. Enable the module in Xposed / LSPosed / Vector:  
   **Modules → TrebuchetPlus → ON → check `com.android.launcher3`**.
3. Restart Trebuchet or reboot your device.

*(Note: Uninstall any other stacking recents mod before enabling stacking in this module.)*

## Building from Source

### Cross-platform (GitHub Actions)
Push to `main` or create a `v*` tag to automatically build the APK via `.github/workflows/build.yml`.

### Windows (PowerShell 7, no Android Studio required)
```powershell
.\scripts\setup-sdk.ps1      # Configure JAVA_HOME (JDK 21) + Android SDK + local.properties
.\scripts\new-keystore.ps1   # Generate your own keystore + keystore.properties
.\gradlew.bat assembleDebug  # Output: app\build\outputs\apk\debug\app-debug.apk
.\scripts\release.ps1        # Build release APK
.\scripts\deploy.ps1         # Deploy & inspect logs
