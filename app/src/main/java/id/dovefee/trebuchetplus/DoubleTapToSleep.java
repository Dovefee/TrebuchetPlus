package id.dovefee.trebuchetplus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Fitur: double tap di area kosong home -> kunci layar.
 *
 * Jalan di proses launcher. WorkspaceTouchListener cuma nerima sentuhan yang NGGAK
 * diambil ikon/widget/folder, jadi otomatis cuma area kosong. Kita cuma "ngintip"
 * event (before hook, nggak pernah consume), jadi long press, swipe halaman, dan
 * swipe ke drawer tetap jalan kayak biasa.
 *
 * Kunci layarnya dikerjain ActionService di proses app TrebuchetPlus (lewat LockReceiver),
 * karena proses launcher nggak punya izin buat matiin layar.
 *
 * Toggle (dibaca tiap double tap, nggak perlu restart):
 *   matiin : adb shell settings put global trebuchetplus_dt2s 0
 *   nyalain: adb shell settings delete global trebuchetplus_dt2s
 */
final class DoubleTapToSleep {

    static final String KEY_ENABLED = "trebuchetplus_dt2s";
    static final String WTL = "com.android.launcher3.touch.WorkspaceTouchListener";
    static final String STATE = "com.android.launcher3.LauncherState";
    private static final String EXTRA = "tp_dt2s_detector";

    private static Object sNormalState;
    private static boolean sErrorLogged;

    private DoubleTapToSleep() {}

    static void install(ClassLoader cl) {
        try {
            Class<?> st = Hooks.cls(cl, STATE);
            if (st != null) sNormalState = XposedHelpers.getStaticObjectField(st, "NORMAL");
        } catch (Throwable t) {
            L.i("dt2s: LauncherState.NORMAL nggak ketemu, cek state dilewati");
        }

        Hooks.hook(cl, WTL, "onTouch", View.class, MotionEvent.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    GestureDetector gd = (GestureDetector)
                            XposedHelpers.getAdditionalInstanceField(param.thisObject, EXTRA);
                    if (gd == null) {
                        View v = (View) param.args[0];
                        Object launcher = XposedHelpers.getObjectField(param.thisObject, "mLauncher");
                        gd = new GestureDetector(v.getContext(), new GestureDetector.SimpleOnGestureListener() {
                            @Override
                            public boolean onDoubleTap(MotionEvent e) {
                                onDoubleTapped(v.getContext(), launcher);
                                return false;
                            }
                        });
                        gd.setIsLongpressEnabled(false); // long press tetap diurus Trebuchet
                        XposedHelpers.setAdditionalInstanceField(param.thisObject, EXTRA, gd);
                        L.i("dt2s: detector siap");
                    }
                    gd.onTouchEvent((MotionEvent) param.args[1]);
                } catch (Throwable t) {
                    if (!sErrorLogged) {
                        sErrorLogged = true;
                        L.e("dt2s: error di onTouch (dilog sekali)", t);
                    }
                }
            }
        });
    }

    private static void onDoubleTapped(Context ctx, Object launcher) {
        if (Settings.Global.getInt(ctx.getContentResolver(), KEY_ENABLED, 1) == 0) {
            L.i("dt2s: double tap, tapi fitur OFF");
            return;
        }
        if (sNormalState != null) {
            try {
                Object inNormal = XposedHelpers.callMethod(launcher, "isInState", sNormalState);
                if (!Boolean.TRUE.equals(inNormal)) {
                    L.i("dt2s: double tap diabaikan (bukan di home normal)");
                    return;
                }
            } catch (Throwable t) {
                L.i("dt2s: cek state gagal (" + t.getClass().getSimpleName() + "), lanjut lock");
            }
        }
        Intent i = new Intent(LockReceiver.ACTION_LOCK)
                .setComponent(new ComponentName(BuildConfig.APPLICATION_ID, LockReceiver.class.getName()))
                .putExtra("from", "dt2s")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        ctx.sendBroadcast(i);
        L.i("dt2s: double tap -> kirim LOCK");
    }
}
