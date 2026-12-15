package id.dovefee.trebuchetplus;

import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

import de.robv.android.xposed.XC_MethodHook;

/**
 * Cek target hook tiap launcher start (OK/MISS). Nggak ngubah perilaku launcher.
 * Ekspektasi = hasil cek method yang DIDEKLARASI di dex TrebuchetQuickStep ROM
 * (lineage-18.1-20261205 Mi8937_4_19). Beda dari ekspektasi -> "!UNEXPECTED"
 * (artinya Trebuchet berubah, misal habis update ROM).
 * Hasil normal: OK=30 MISS=3 UNEXPECTED=0.
 */
final class HookProbe {

    static final String RV   = "com.android.quickstep.views.RecentsView";
    static final String TV   = "com.android.quickstep.views.TaskView";
    static final String LRV  = "com.android.quickstep.views.LauncherRecentsView";
    static final String FRV  = "com.android.quickstep.fallback.FallbackRecentsView";
    static final String RA   = "com.android.quickstep.RecentsActivity";
    static final String OAV  = "com.android.quickstep.views.OverviewActionsView";
    static final String CAB  = "com.android.quickstep.views.ClearAllButton";
    static final String PV   = "com.android.launcher3.PagedView";
    static final String WTL  = "com.android.launcher3.touch.WorkspaceTouchListener";
    static final String LAUNCHER = "com.android.launcher3.Launcher";

    private final ClassLoader cl;
    private int ok, miss, unexpected;

    HookProbe(ClassLoader cl) {
        this.cl = cl;
    }

    void runAll() {
        L.i("=== probe start ===");

        // Recents: stacking (fitur 3) + info RAM (fitur 4)
        m(RV, "updateCurveProperties", true);
        m(RV, "getTaskViewAt", true, int.class);
        m(RV, "getTaskViewAt", false, float.class, float.class); // memang nggak ada di A11
        m(RV, "getRunningTaskView", true);
        m(RV, "getCurrentPageTaskView", true);
        m(RV, "getTaskViewCount", true);
        m(RV, "getScrollOffset", true);
        m(RV, "getScrollOffset", true, int.class);
        m(RV, "onTouchEvent", true, MotionEvent.class);
        m(RV, "onLayout", true, boolean.class, int.class, int.class, int.class, int.class);
        m(RV, "onAttachedToWindow", true);
        m(RV, "dismissTask", true, TV, boolean.class, boolean.class);
        m(RV, "removeItemAt", false, int.class);
        m(PV, "computeScroll", true);       // dideklarasi di PagedView, bukan RecentsView
        m(PV, "getPageSpacing", true);
        m(TV, "resetViewTransforms", true);
        m(TV, "setCurveScale", true, float.class);
        m(TV, "getCurveScale", true);
        c(LRV, true);
        c(FRV, true);
        m(RA, "onCreate", true, Bundle.class);
        m(OAV, "onFinishInflate", true);
        c(CAB, true);

        // Home: double tap (fitur 2) + opsional ukuran ikon
        m(WTL, "onTouch", true, View.class, MotionEvent.class);
        m(WTL, "onLongPress", true, MotionEvent.class);
        m(WTL, "canHandleLongPress", true);
        m(LAUNCHER, "onCreate", true, Bundle.class);
        c("com.android.launcher3.DeviceProfile", true);
        c("com.android.launcher3.InvariantDeviceProfile", true);
        c("com.android.launcher3.BubbleTextView", true);
        c("com.android.launcher3.model.AllAppsList", true);
        c("com.android.launcher3.qsb.QsbContainerView", true);

        // Kontrol negatif: harus MISS di A11
        c("com.android.launcher3.taskbar.StashedHandleView", false);

        L.i("=== probe done: OK=" + ok + " MISS=" + miss + " UNEXPECTED=" + unexpected + " ===");
    }

    /** Hook pasif (cuma log) buat buktiin hook beneran ke-trigger. */
    void installPassiveHooks() {
        Hooks.hook(cl, LAUNCHER, "onCreate", Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                L.i("HIT Launcher.onCreate");
            }
        });
        Hooks.hook(cl, RV, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                L.i("HIT RecentsView attached -> " + param.thisObject.getClass().getName());
            }
        });
    }

    private void c(String cls, boolean expect) {
        report(Hooks.hasClass(cl, cls), expect, "class " + Hooks.shortName(cls));
    }

    private void m(String cls, String method, boolean expect, Object... params) {
        report(Hooks.hasMethod(cl, cls, method, params), expect,
                Hooks.id(cls, method, params, params.length));
    }

    private void report(boolean found, boolean expect, String what) {
        if (found) ok++; else miss++;
        String tag = found ? "OK   " : "MISS ";
        if (found != expect) {
            unexpected++;
            tag += "!UNEXPECTED ";
        }
        L.i("probe " + tag + what);
    }
}
