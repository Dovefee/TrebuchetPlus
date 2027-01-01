# Changelog

## 0.7.1-dev — diagnostik stacking (opt-in)
- `trebuchetplus_stack_diag` (default 0) merekam maksimal 12 detik pre-draw state kartu recents
  ke logcat, termasuk identity task, nilai dismiss/pull, transform native/custom, dan posisi aktual.
- Capture di-buffer di memori; log dikeluarkan saat dinonaktifkan, dilepas dari window, atau durasi habis.
- Tidak mengubah perilaku stacking.

## 0.6.9 — 2026-12-15 (stabil)
- Revert `StackingRecents` ke isi tag v0.6.4: percobaan fix kedip v0.6.5–v0.6.8 dibatalin
  (nggak ngefek / bikin bug dismiss). Fitur iOS lain (menu ringkas, sudut, ikon, posisi kartu) tetap.
- Known issue: tumpukan kiri kedip waktu swipe-up dari app ditahan.
- Tambah `AGENTS.md` (konteks buat AI lain) dan `scripts/release.ps1`.

## 0.6.8 — 2026-12-15 (fix kedip: penyebab asli)
- Log debug v0.6.7: selama gesture Trebuchet manggil `TaskView#applyTranslationX` (dari animasi
  `setTaskOffsetTranslationX`, 42x) yang nimpa translationX kartu tiap frame, lalu stacking nimpa balik
  -> kedip & tumpukan ketuker.
- Offset stacking sekarang ditambah di hook after `applyTranslationX` (X = taskOffset + fillDismissGap + offset),
  dan stacking manggil `applyTranslationX` bukan `setTranslationX` langsung. Sama kayak desain upstream.
- Default balik ke tumpukan iOS selama gesture (`trebuchetplus_stack_live` default 1). Mode blend v0.6.7 tetap ada (0).

## 0.6.7 — 2026-12-15 (fix kedip: cara cadangan)
- v0.6.6 (urutan gambar sendiri) nggak ngefek ke kedip -> penyebab bukan urutan gambar.
- Selama swipe-up dari app ditahan (live tile), tumpukan iOS nggak nyentuh kartu (layout bawaan Trebuchet);
  pas jari lepas, tumpukan masuk halus 250ms. `trebuchetplus_stack_live 1` = perilaku lama.
- Debug `trebuchetplus_stack_dbg 1`: log siapa yang manggil setTranslationX/setScaleX kartu selama gesture.

## 0.6.6 — 2026-12-15 (fix tumpukan kiri ketuker)
- Log v0.6.5 buktiin titik tengah udah bener (centerScroll ≈ centerRun) -> penyebab bukan itu.
- Urutan tumpukan sekarang diatur lewat `ViewGroup#getChildDrawingOrder` (filter RecentsView),
  bukan translationZ. Kalau Z kartu sempet 0, Android gambar sesuai index -> kartu kiri jauh nongol di depan.
- Log dbg dimatiin. Label log menu dibenerin (4 langkah, bukan 5).

## 0.6.5 — 2026-12-15 (fix kedip tumpukan kiri + menu ngepas)
- Fix tumpukan kiri bolak-balik (Phone/Messaging tukeran) selama swipe-up dari app: titik tengah diambil
  dari kartu app yang jalan selama live tile, bukan dari scroll. Log `stack dbg` maks 12 baris per gesture.
- Menu long press: lebar ngikutin teks opsi terpanjang (min 170dp, maks 70% kartu), padding atas = bawah 6dp,
  divider opsi dimatiin.

## 0.6.4 — 2026-12-15 (fix kedip + tweak tampilan)
- Fix kartu app kedip selama swipe-up dari app: stacking nge-set alpha kartu yang lagi jalan ke 1 tiap frame,
  padahal Trebuchet nahan di 0 (live tile). Sekarang alpha kartu itu nggak pernah disentuh.
- Sudut kartu default 36dp. Ikon 0.8x (`trebuchetplus_ios_iconsize`).
- Kartu turun 24dp (`trebuchetplus_ios_card_y`).

## 0.6.3 — 2026-12-15 (menu long press + Clear all lama)
- Fix menu: v0.6.2 StackOverflow (`IconView#setAlpha` -> setVisibility -> LayoutTransition loop) bikin
  latar/opsi nggak kerapihin. Header sekarang dikecilin pakai ukuran 0 (tanpa setVisibility), tiap langkah try/catch.
- Menu di tengah kartu (after `TaskMenuView#setPosition`), sudut 14dp juga waktu animasi
  (`createOpenCloseOutlineProvider` -> mStartRadius/mEndRadius).
- Tahan kartu 300ms buat buka menu (`trebuchetplus_ios_hold`), tap setelah menu kebuka nggak buka app.
- Clear all lama: teks transparan + background null (sebelumnya masih samar pas overscroll).

## 0.6.2 — 2026-12-15 (recents iOS: perbaikan transisi + ikon + menu)
- Fix glitch masuk recents dari app: kartu yang lagi jalan (transparan selama gesture, live tile)
  dulu kebaca "lagi ditutup" -> kartu kiri ketarik ke tengah lalu lompat. Sekarang dikecualiin.
  Alpha juga cuma dihitung kalau kartu lagi gerak keluar.
- Ikon + nama app di atas kartu (`trebuchetplus_ios_iconpos`, 1 default). Long press kartu = buka menu.
- Menu long press: lebar 70%, tanpa header, baris ikon+teks, sudut 14dp (`trebuchetplus_ios_menu`).
- Clear all lama di ujung disembunyiin + nggak bisa di-scroll ke situ (`trebuchetplus_ios_oldclear`).
- Sudut kartu default 28dp.

## 0.6.1 — 2026-12-15 (recents ala iOS, perbaikan + layout)
- Fix Clear all: `RecentsView#dismissAllTasks` ternyata private -> diambil via reflection dari RecentsView.
- Fix sudut kartu: `TaskCornerRadius#get` ke-inline di ROM (hook nggak pernah kepanggil) ->
  pindah ke constructor `TaskView$FullscreenDrawParams` (`mCornerRadius`).
- Kartu lebih kecil 0.85x (`BaseActivityInterface#calculateTaskSizeInternal`), setting `trebuchetplus_ios_card`.
- Stacking mode iOS (default): kanan nutup 12%, kiri numpuk eksponensial, tanpa smoothing antar frame.
  Mode v3 tetap ada (`trebuchetplus_stack_mode 0`).
- Nama app cuma tampil di kartu fokus. Background default 0.8.
- Info RAM ikut bahasa device (Indonesia / selain itu Inggris).

## 0.6.0 — 2026-12-15 (recents ala iOS, tahap 1)
- `IosRecents`: tombol Clear all di samping Screenshot (`RecentsView#dismissAllTasks`), sudut kartu 20dp
  (`TaskCornerRadius#get`), ikon kiri atas + nama app (`TaskView#setOrientationState/setIcon`),
  background lebih gelap 0.65 (`OverviewState#getOverviewScrimAlpha`, bawaan 0.5).
- Blur nggak dipakai: `ro.surface_flinger.supports_background_blur` kosong di target device.
- Info RAM: format `RAM bebas <MB> / <total GB>`.
- Setting `trebuchetplus_ios*` (lihat komentar di IosRecents.java).

## 0.5.0 — 2026-12-15 (info RAM/suhu di recents)
- `RecentsInfo`: TextView di atas baris tombol recents (after `OverviewActionsView#onFinishInflate`).
  Isi: RAM terpakai/total, suhu baterai, suhu CPU (thermal zone, otomatis; hilang kalau nggak kebaca).
- Update tiap 2 detik, cuma waktu kelihatan. Log daftar thermal zone sekali.
- Setting: `trebuchetplus_info` (0=OFF), `trebuchetplus_info_cpu_zone` (N / -1 sembunyiin CPU).

## 0.4.0 — 2026-12-15 (stacking recents)
- `StackingRecents`: port dari AOSPStackingRecent A10-A11 v3 Custom (rumus & angka sama, hasil bongkar dex v3).
  Hook: after `RecentsView#updateCurveProperties()` + after `TaskView#resetViewTransforms()`.
- Hook v3 yang nggak kepasang di A11 (getPageSpacing/onMeasure di RecentsView, getTaskViewAt(float,float))
  nggak dibawa. Nggak nge-hook computeScroll/onLayout/touch (hindari geter kayak v4).
- Setting via `settings global`: `trebuchetplus_stack` (0=OFF), `trebuchetplus_stack_spacing` (4.7),
  `trebuchetplus_stack_tight` (0.72). Dibaca ulang tiap ~1 detik.
- Gantiin module AOSPStackingRecent (harus di-uninstall).

## 0.3.0 — 2026-12-15 (double tap to sleep)
- `DoubleTapToSleep` (proses launcher): before-hook `WorkspaceTouchListener#onTouch(View,MotionEvent)`,
  GestureDetector sendiri (long press OFF), nggak consume event -> long press/swipe tetap normal.
- Cuma aktif kalau launcher di state `NORMAL` (bukan drawer/overview/drag).
- Lock lewat explicit broadcast ke `LockReceiver` -> `ActionService` (aksesibilitas, dari v0.2.0).
- Toggle: `settings put global trebuchetplus_dt2s 0` (OFF) / `settings delete global trebuchetplus_dt2s` (ON, default).
- `MainHook`: tiap fitur dipasang lewat `install()` dengan try/catch sendiri.

## 0.2.0 — 2026-12-15 (tile Screenshot + Kunci layar)
- `ActionService` (AccessibilityService, proses app sendiri): `GLOBAL_ACTION_LOCK_SCREEN`,
  `GLOBAL_ACTION_TAKE_SCREENSHOT`. Nggak dengerin event, nggak baca isi layar.
- Tile QS `Screenshot` (tutup panel dulu, screenshot setelah 700 ms) dan `Kunci layar`.
- Kalau aksesibilitas belum aktif: tile nampilin "Aktifin aksesibilitas", tap = buka Settings.
- `AppLog`: log buat kode di proses app (tanpa XposedBridge).
- Nggak ada hook launcher baru.

## 0.1.0 — 2026-12-15 (setup)
- Project Gradle: AGP 9.5.3, Gradle 9.6.0 (wrapper + checksum), Xposed API legacy 82 (compileOnly),
  package `id.dovefee.trebuchetplus`, scope `com.android.launcher3`, minSdk 30.
- Signing: debug + release pakai keystore sendiri (`keystore.properties`, di luar git).
- `Hooks`: helper hook dengan log `OK`/`MISS` per hook.
- `HookProbe`: cek 33 target tiap launcher start (normal: OK=30 MISS=3 UNEXPECTED=0)
  + hook pasif `Launcher.onCreate` & `RecentsView.onAttachedToWindow` (log saja).
- `scripts/setup-sdk.ps1` (JDK + SDK), `scripts/new-keystore.ps1` (keystore), `scripts/deploy.ps1` (build → install → force-stop → logcat).
- Belum ada fitur; nggak ngubah perilaku launcher.
