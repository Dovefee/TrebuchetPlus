# Changelog

## 0.1.0 — 2026-12-15 (setup)
- Project Gradle: AGP 9.5.3, Gradle 9.6.0 (wrapper + checksum), Xposed API legacy 82 (compileOnly),
  package `id.dovefee.trebuchetplus`, scope `com.android.launcher3`, minSdk 30.
- Signing: debug + release pakai keystore sendiri (`keystore.properties`, di luar git).
- `Hooks`: helper hook dengan log `OK`/`MISS` per hook.
- `HookProbe`: cek 33 target tiap launcher start (normal: OK=30 MISS=3 UNEXPECTED=0)
  + hook pasif `Launcher.onCreate` & `RecentsView.onAttachedToWindow` (log saja).
- `scripts/setup-sdk.ps1` (JDK + SDK), `scripts/new-keystore.ps1` (keystore), `scripts/deploy.ps1` (build → install → force-stop → logcat).
- Belum ada fitur; nggak ngubah perilaku launcher.
