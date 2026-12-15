# TrebuchetPlus

Module Xposed (API legacy 82) buat Trebuchet sistem LineageOS 18.1 (`com.android.launcher3`, Android 11 / SDK 30).
Device: Redmi 5A (riva), Vector v2.2. Bukan launcher baru, bukan edit APK Trebuchet.

## Roadmap (satu fitur = satu build = satu tag)
| Versi | Isi |
|---|---|
| v0.1.0 ✅ | Setup project + log OK/MISS per hook |
| v0.2.0 ✅ | Tile QS Screenshot + Lock (TileService + AccessibilityService) |
| v0.3.0 ✅ | Double tap to sleep di area kosong home (`WorkspaceTouchListener.onTouch`) |
| v0.4.0 ✅ | Stacking recents (rebuild dari upstream C70246247/AOSPStackingRecent) |
| v0.5.0 ✅ | Info RAM/suhu di recents |
| v0.6.x ✅ | Recents ala iOS: Clear all di samping Screenshot, sudut bulat, kartu lebih kecil, ikon + nama di atas kartu, menu ringkas, background gelap (stabil: v0.6.9) |
| known issue | Tumpukan kiri kedip waktu swipe-up dari app ditahan (lihat AGENTS.md bagian 7) |

## Setup sekali (Windows, PowerShell 7, tanpa Android Studio)
```
.\scripts\setup-sdk.ps1      # JAVA_HOME (JDK 21) + Android SDK + local.properties
.\scripts\new-keystore.ps1   # keystore sendiri + keystore.properties
```

## Build
```
.\gradlew.bat assembleDebug
```
Output: `app\build\outputs\apk\debug\app-debug.apk`

## Rilis APK
```
.\scripts\release.ps1        # APK release ke ..\TrebuchetPlus-apk\TrebuchetPlus-vX.Y.Z.apk
```

## Tes
```
.\scripts\deploy.ps1          # build + install + restart Trebuchet + log
```
Sekali aja di awal: Vector → Modules → TrebuchetPlus → ON → centang `com.android.launcher3`.

## Aturan kerja
Konteks lengkap buat AI/orang lain: [AGENTS.md](AGENTS.md).
- Semua hook lewat `Hooks.hook(...)` (log OK/MISS, gagal nggak bikin crash).
- Toggle per fitur. Satu fitur satu build; commit + tag tiap stabil.
- Uninstall mod stacking lama sebelum tes fitur stacking.
- Keystore + password di luar repo, ada backup.

## Kredit
Stacking recents diturunin dari [C70246247/AOSPStackingRecent](https://github.com/C70246247/AOSPStackingRecent) (BuildSession),
lewat port Android 10–11 buatan sendiri (v3 Custom). Upstream nggak nyantumin file lisensi, jadi repo ini tetap private.
