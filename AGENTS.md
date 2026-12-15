# AGENTS.md — konteks buat AI yang lanjutin TrebuchetPlus

Baca file ini sampai habis sebelum ngubah kode. Jawab user pakai bahasa Indonesia santai (gue/lo).

## 1. Project ini apa
- Module **Xposed API legacy (82)**, scope **`com.android.launcher3`** = Trebuchet sistem bawaan ROM.
  **Bukan** launcher baru, **bukan** edit/re-sign APK Trebuchet.
- Device: Xiaomi Redmi 5A (riva), SD425, RAM 2 GB. ROM `lineage-18.1-20261205-UNOFFICIAL-Mi8937_4_19`
  (Android 11 / SDK 30). Root BakaSU (KernelSU) + Zygisk Next + **Vector v2.2** (LSPosed fork).
- Trebuchet di HP: `/system_ext/priv-app/TrebuchetQuickStep/TrebuchetQuickStep.apk`,
  SHA-256 `DFE3B91F54286BFA7791EF488678FCF729B532DA50AB72DF4C5C164760F39F4B`.
  Kalau hash beda (ROM update) -> semua nama hook di bawah wajib dicek ulang.

## 2. Pembagian kerja
- **AI nulis kode + kasih perintah PowerShell 7 yang tinggal di-copas.** User build & tes di laptop
  Windows (tanpa Android Studio), lalu kirim log/SS/video.
- Kirim perubahan sebagai zip berisi file yang berubah (path relatif ke root repo) atau isi file utuh.
- Bilang jujur kalau kode belum pernah dikompilasi.
- Jangan nyuruh user aktifin module di Vector sebelum APK-nya ada.

## 3. Build / tes / rilis
```
.\gradlew.bat assembleDebug      # build
.\scripts\deploy.ps1             # build + install + jeda 3 dtk + restart Trebuchet + logcat -s TrebuchetPlus
.\scripts\deploy.ps1 -NoBuild    # install APK yang udah ada
.\scripts\release.ps1            # APK release ber-tanda-tangan, disalin ke ..\TrebuchetPlus-apk\
```
- **Selalu cek baris `vX.Y.Z loaded` di log** sebelum percaya hasil tes. Pernah kejadian Vector masih
  jalanin versi lama walau APK baru udah ke-install (makanya ada jeda 3 detik di deploy.ps1).
- Probe normal tiap launcher start: `probe done: OK=30 MISS=3 UNEXPECTED=0`.
- Toolchain: AGP 9.5.3, Gradle 9.6.0, JDK 21 (`JAVA_HOME`), SDK `C:\Android\Sdk` (platform 36,
  build-tools 36.0.0; `sdkmanager` deprecated -> Android CLI `android sdk install platforms/android-36`).
- Signing: keystore di luar repo (`keystore.properties`, di-ignore git). Debug & release key sama.
- Versi: naikin `versionCode` + `versionName` di `app/build.gradle.kts` tiap build yang dikirim ke user.
  Satu fitur = satu build. Commit tiap build, tag `vX.Y.Z` kalau udah lolos tes, push `--follow-tags`.

## 4. Struktur kode (`app/src/main/java/id/dovefee/trebuchetplus/`)
| File | Proses | Isi |
|---|---|---|
| `MainHook` | launcher | entry Xposed; tiap fitur dipasang lewat `install(name, ...)` try/catch sendiri |
| `Hooks` | launcher | `hook()` / `hookCtor()` + log `OK`/`MISS`. **Semua hook wajib lewat sini** |
| `L` / `AppLog` | launcher / app | log tag `TrebuchetPlus`. Di proses app pakai `AppLog` (nggak ada XposedBridge) |
| `HookProbe` | launcher | cek 33 target tiap start |
| `ActionService` | app | AccessibilityService: `GLOBAL_ACTION_LOCK_SCREEN` / `TAKE_SCREENSHOT` |
| `ScreenshotTile`, `LockTile`, `BaseActionTile` | app | tile Quick Settings |
| `LockReceiver` | app | terima broadcast explicit dari launcher -> lock |
| `DoubleTapToSleep` | launcher | before-hook `WorkspaceTouchListener#onTouch`, cek `LauncherState.NORMAL` |
| `StackingRecents` | launcher | tumpukan kartu. Mode iOS (default) + mode v3 |
| `IosRecents` | launcher | Clear all di samping Screenshot, sudut, ukuran/posisi kartu, ikon+nama di atas kartu, menu long press, background |
| `RecentsInfo` | launcher | teks `Free RAM / total · Battery · CPU` di atas baris tombol, ikut bahasa device |

## 5. Setting (semua `adb shell settings put global <key> <nilai>`, `delete` = default)
| Key | Default | Arti |
|---|---|---|
| `trebuchetplus_dt2s` | 1 | double tap to sleep |
| `trebuchetplus_stack` | 1 | stacking on/off |
| `trebuchetplus_stack_mode` | 1 | 1 = iOS, 0 = v3 lama |
| `trebuchetplus_stack_spacing` / `_tight` | 4.7 / 0.72 | parameter mode v3 |
| `trebuchetplus_ios_peek` | 0.36 | lebar tumpukan kiri (x lebar kartu) |
| `trebuchetplus_ios` | 1 | semua bagian iOS (R) |
| `trebuchetplus_ios_clearall` | 1 | tombol Clear all baru (R) |
| `trebuchetplus_ios_oldclear` | 0 | 1 = tampilin Clear all lama di ujung (R) |
| `trebuchetplus_ios_radius` | 36 | sudut kartu dp (R) |
| `trebuchetplus_ios_card` | 0.85 | skala kartu (R) |
| `trebuchetplus_ios_card_y` | 24 | kartu turun dp (R) |
| `trebuchetplus_ios_iconpos` | 1 | 1 = ikon di atas kartu, 0 = setengah kartu (R) |
| `trebuchetplus_ios_iconsize` | 0.8 | skala ikon (R) |
| `trebuchetplus_ios_label` | 1 | nama app (R) |
| `trebuchetplus_ios_menu` | 1 | menu long press dirapihin |
| `trebuchetplus_ios_hold` | 300 | ms tahan kartu buat buka menu (R) |
| `trebuchetplus_ios_scrim` | 0.8 | gelap background (-1 = bawaan 0.5) |
| `trebuchetplus_info` | 1 | teks info |
| `trebuchetplus_info_cpu_zone` | auto (10 `cpuss-usr`) | -1 = sembunyiin CPU |

(R) = baru kepakai setelah `adb shell am force-stop com.android.launcher3`.

## 6. Fakta Trebuchet A11 yang udah terverifikasi (dari dex + log di HP)
- `findAndHookMethod` cuma nemu method yang **dideklarasi** di class itu. `computeScroll`, `onInterceptTouchEvent`,
  `getPageSpacing`, `onMeasure` ada di `launcher3.PagedView`, bukan `RecentsView`.
- **Nggak ada** di A11: `RecentsView#getTaskViewAt(float,float)`, `removeItemAt`, `taskbar.StashedHandleView`.
- `RecentsView#dismissAllTasks(View)` **private** -> panggil via reflection dari class `RecentsView`
  (`XposedHelpers.callMethod` gagal).
- `quickstep.util.TaskCornerRadius#get` ke-inline (hook nggak pernah kepanggil) -> sudut diubah di constructor
  `TaskView$FullscreenDrawParams` (`mCornerRadius`, `mCurrentDrawnCornerRadius`).
- Ukuran kartu: after `BaseActivityInterface#calculateTaskSizeInternal(Context,DeviceProfile,F,F,F,F,Rect)` (private).
- Background: `uioverrides.states.OverviewState#getOverviewScrimAlpha(Launcher)` (bawaan 0.5). Blur nggak
  didukung (`ro.surface_flinger.supports_background_blur` kosong).
- Menu long press = `TaskMenuView` (turunan LinearLayout). **Jangan `setVisibility` ke `mTaskIcon`**:
  `IconView#setAlpha` manggil setVisibility + LayoutTransition -> StackOverflowError. Kecilin pakai height 0.
- Selama swipe-up dari app, kartu app yang jalan (`getRunningTaskView`) alpha-nya 0 (live tile). Jangan
  di-set ke 1, jangan dianggap "lagi di-dismiss".
- Posisi X kartu dari Trebuchet = `TaskView#applyTranslationX()` (private) =
  `setTranslationX(mTaskOffsetTranslationX + mFillDismissGapTranslationX)`, dipanggil tiap frame animasi
  gesture (`setTaskOffsetTranslationX`) dan waktu isi celah dismiss (`setFillDismissGapTranslationX`).

## 7. Known issue + sejarah gagal (BACA sebelum nyentuh stacking)
**Known issue:** waktu swipe-up dari app lalu jari **ditahan**, tumpukan kiri kadang kedip / ketuker urutannya.
Selain itu stacking normal (geser, tap, dismiss, Clear all). Upstream juga masih punya TODO "Fix Animation Bug".

Yang udah dicoba dan **gagal** (semua di-revert di v0.6.9, StackingRecents = isi tag v0.6.4):
- v0.6.5: titik tengah dari kartu running -> log buktiin titik tengah emang udah bener.
- v0.6.6: urutan gambar via `ViewGroup#getChildDrawingOrder` -> nggak ngefek.
- v0.6.7: layout bawaan selama gesture + blend 250 ms -> jelek, dismiss geser ke kiri.
- v0.6.8: offset ditambah di after-hook `applyTranslationX` -> masih kedip + dismiss bablas ke kanan
  (isi celah dobel: Trebuchet + pull stacking kita).

**Aturan kalau mau nyoba lagi:** pasang logging dulu (siapa yang manggil `setTranslationX`/`setScaleX`
kartu, stack trace, filter `TaskView`) dan minta video + log, **baru** ubah logic. Jangan nebak.
Kemungkinan arah: matiin pull/gap-fill punya kita kalau Trebuchet lagi ngisi celah
(`mFillDismissGapTranslationX != 0`), lalu baru gabungin offset di `applyTranslationX`.

## 8. Yang udah dibatalin user (jangan ditawarin lagi kecuali diminta)
- Ukuran ikon/label home & drawer.
- Screenshot 3 jari (butuh hook SystemUI, risiko bootloop) — nunggu ada repo lain yang bisa dipakai.
- Fitur yang udah ada di ROM: hide apps, grid, bentuk/warna ikon, hilangin search bar.

## 9. Kemungkinan kerjaan berikutnya
- Layar pengaturan di app (gantiin `adb settings`): proses app nulis `Settings.Global` butuh
  `WRITE_SECURE_SETTINGS` (grant via adb `pm grant`) — atau pakai ContentProvider/XSharedPreferences.
- Fix kedip (lihat aturan di bagian 7).

## 10. Referensi
- Upstream stacking: https://github.com/C70246247/AOSPStackingRecent (tanpa file lisensi).
- APK patokan (simpan di luar repo, `D:\Data\los\ref`): `TrebuchetQuickStep-hp.apk`,
  `AOSPStackingRecent-A10-A11-v3-Custom.apk` (port lama user, rumus stacking mode v3 diambil dari sini).
