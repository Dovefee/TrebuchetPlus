package id.dovefee.trebuchetplus;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/**
 * AccessibilityService yang cuma dipakai buat global action (kunci layar & screenshot).
 * Kunci layar lewat sini = sama kayak tekan tombol power, nggak butuh device admin.
 */
public class ActionService extends AccessibilityService {

    private static volatile ActionService sInstance;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static boolean isReady() {
        return sInstance != null;
    }

    static boolean lockScreen() {
        ActionService s = sInstance;
        if (s == null) {
            AppLog.i("lock: service belum aktif");
            return false;
        }
        boolean ok = s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        AppLog.i("lock -> " + ok);
        return ok;
    }

    /** delayMs: kasih waktu panel notifikasi nutup dulu biar nggak ikut kefoto. */
    static boolean takeScreenshot(long delayMs) {
        ActionService s = sInstance;
        if (s == null) {
            AppLog.i("screenshot: service belum aktif");
            return false;
        }
        s.handler.postDelayed(() -> {
            boolean ok = s.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
            AppLog.i("screenshot -> " + ok);
        }, delayMs);
        return true;
    }

    @Override
    protected void onServiceConnected() {
        sInstance = this;
        AppLog.i("ActionService connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // sengaja kosong
    }

    @Override
    public void onInterrupt() {
        // sengaja kosong
    }

    @Override
    public boolean onUnbind(Intent intent) {
        sInstance = null;
        AppLog.i("ActionService unbound");
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        sInstance = null;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
