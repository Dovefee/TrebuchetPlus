package id.dovefee.trebuchetplus;

import android.util.Log;

import de.robv.android.xposed.XposedBridge;

/** Logger: ke log Vector (Manager > Logs) + logcat tag "TrebuchetPlus". */
final class L {
    static final String TAG = "TrebuchetPlus";

    private L() {}

    static void i(String msg) {
        XposedBridge.log("[" + TAG + "] " + msg);
        Log.i(TAG, msg);
    }

    static void e(String msg, Throwable t) {
        XposedBridge.log("[" + TAG + "] ERROR " + msg + ": " + t);
        Log.e(TAG, msg, t);
    }
}
