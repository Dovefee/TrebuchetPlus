package id.dovefee.trebuchetplus;

import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;

/**
 * Fitur: info RAM + suhu baterai + suhu CPU di recents, di atas baris tombol bawah
 * (OverviewActionsView). Teksnya jadi child OverviewActionsView, jadi muncul/hilang
 * ngikutin baris tombol itu (alpha-nya diatur Trebuchet sendiri).
 *
 * Update tiap 2 detik, cuma kalau lagi kelihatan. Suhu CPU dibaca dari
 * /sys/class/thermal; kalau nggak kebaca (SELinux), bagian CPU otomatis nggak tampil.
 *
 * Setting:
 *   matiin   : adb shell settings put global trebuchetplus_info 0
 *   nyalain  : adb shell settings delete global trebuchetplus_info
 *   zona CPU : adb shell settings put global trebuchetplus_info_cpu_zone <N>   (-1 = sembunyiin CPU)
 *   otomatis : adb shell settings delete global trebuchetplus_info_cpu_zone
 */
final class RecentsInfo {

    static final String KEY_ON = "trebuchetplus_info";
    static final String KEY_ZONE = "trebuchetplus_info_cpu_zone";
    static final String OAV = "com.android.quickstep.views.OverviewActionsView";
    static final long PERIOD_MS = 2000;

    private static int sAutoZone = -2;   // -2 = belum dicari, -1 = nggak ketemu
    private static boolean sErrLogged;

    private RecentsInfo() {}

    static void install(ClassLoader cl) {
        Hooks.hook(cl, OAV, "onFinishInflate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    attach((FrameLayout) param.thisObject);
                } catch (Throwable t) {
                    L.e("info: gagal pasang teks", t);
                }
            }
        });
    }

    private static void attach(FrameLayout actions) {
        Context ctx = actions.getContext();
        TextView tv = new TextView(ctx);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setShadowLayer(dp(ctx, 3), 0, dp(ctx, 1), 0x99000000);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        tv.setClickable(false);
        tv.setFocusable(false);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        actions.addView(tv, lp);

        // Taruh di ATAS baris tombol (di luar batas OverviewActionsView), jadi clipping dimatiin
        actions.setClipChildren(false);
        actions.setClipToPadding(false);
        final int gap = (int) dp(ctx, 6);
        tv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setTranslationY(-(b - t) - gap));

        Handler h = new Handler(Looper.getMainLooper());
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                try {
                    update(actions, tv);
                } catch (Throwable t) {
                    if (!sErrLogged) {
                        sErrLogged = true;
                        L.e("info: error update (dilog sekali)", t);
                    }
                }
                h.postDelayed(this, PERIOD_MS);
            }
        };
        tv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                // parent-nya OverviewActionsView juga harus nggak nge-clip, biar teks di atas kelihatan
                Object gp = actions.getParent();
                if (gp instanceof ViewGroup) ((ViewGroup) gp).setClipChildren(false);
                h.removeCallbacks(tick);
                h.post(tick);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                h.removeCallbacks(tick);
            }
        });
        L.i("info: teks dipasang di OverviewActionsView");
    }

    private static void update(FrameLayout actions, TextView tv) {
        ContentResolver cr = tv.getContext().getContentResolver();
        if (Settings.Global.getInt(cr, KEY_ON, 1) == 0) {
            tv.setVisibility(View.GONE);
            return;
        }
        tv.setVisibility(View.VISIBLE);
        if (!actions.isShown() || actions.getAlpha() < 0.01f) return; // lagi nggak kelihatan: skip

        Context ctx = tv.getContext();
        StringBuilder sb = new StringBuilder();
        Locale loc = ctx.getResources().getConfiguration().getLocales().get(0);
        String lang = loc.getLanguage();
        boolean indo = "in".equals(lang) || "id".equals(lang);

        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            double gb = 1024.0 * 1024 * 1024;
            long freeMb = mi.availMem / (1024L * 1024L);
            sb.append(String.format(loc, indo ? "RAM bebas %d MB / %.1f GB" : "Free RAM %d MB / %.1f GB", freeMb, mi.totalMem / gb));
        }

        Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bat != null) {
            int t = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            if (t != Integer.MIN_VALUE) sb.append(String.format(loc, indo ? "  ·  Baterai %.0f°C" : "  ·  Battery %.0f°C", t / 10f));
        }

        int zone = Settings.Global.getInt(cr, KEY_ZONE, -2);
        if (zone == -2) zone = autoZone();
        if (zone >= 0) {
            float c = readZone(zone);
            if (!Float.isNaN(c)) sb.append(String.format(loc, "  ·  CPU %.0f°C", c));
        }

        CharSequence s = sb.toString();
        if (!s.equals(tv.getText())) tv.setText(s);
    }

    /** Cari zona thermal CPU sekali, sambil nge-log semua zona yang kebaca. */
    private static int autoZone() {
        if (sAutoZone != -2) return sAutoZone;
        int pick = -1, fallback = -1;
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < 64; i++) {
            File dir = new File("/sys/class/thermal/thermal_zone" + i);
            if (!dir.exists()) break;
            String type = readLine(new File(dir, "type"));
            float c = readZone(i);
            all.append(' ').append(i).append('=').append(type).append(':')
                    .append(Float.isNaN(c) ? "x" : String.format(Locale.US, "%.0f", c));
            if (Float.isNaN(c) || type == null) continue;
            String tl = type.toLowerCase(Locale.US);
            if (pick < 0 && (tl.contains("cpu") || tl.contains("apc"))) pick = i;
            if (fallback < 0 && tl.contains("tsens")) fallback = i;
        }
        sAutoZone = pick >= 0 ? pick : fallback;
        L.i("info: thermal zones" + (all.length() == 0 ? " (nggak ada / nggak kebaca)" : all)
                + " -> pakai " + sAutoZone);
        return sAutoZone;
    }

    private static float readZone(int i) {
        String s = readLine(new File("/sys/class/thermal/thermal_zone" + i + "/temp"));
        if (s == null) return Float.NaN;
        try {
            float v = Float.parseFloat(s.trim());
            if (Math.abs(v) >= 1000f) v /= 1000f;   // millidegree
            return (v < -40f || v > 150f) ? Float.NaN : v;
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    private static String readLine(File f) {
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            return r.readLine();
        } catch (Throwable t) {
            return null;
        }
    }

    private static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }
}
