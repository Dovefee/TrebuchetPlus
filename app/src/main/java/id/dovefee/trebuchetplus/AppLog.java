package id.dovefee.trebuchetplus;

import android.util.Log;

/**
 * Logger buat kode yang jalan di proses app TrebuchetPlus sendiri (tile, aksesibilitas).
 * JANGAN pakai L di sini: L manggil XposedBridge, yang cuma ada di dalam proses launcher.
 */
final class AppLog {
    private AppLog() {}

    static void i(String msg) {
        Log.i(L.TAG, "[app] " + msg);
    }
}
