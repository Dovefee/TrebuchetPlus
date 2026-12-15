package id.dovefee.trebuchetplus;

import android.content.ContentResolver;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Fitur: stacking recents ala iOS.
 *
 * Port dari mod AOSPStackingRecent A10-A11 v3 Custom (yang udah lancar di HP), yang aslinya
 * turunan C70246247/AOSPStackingRecent (BuildSession). Rumus & angka disamain sama v3
 * (hasil bongkar dex v3). Di Android 11 yang beneran jalan dari v3 cuma 2 hook ini:
 *   - RecentsView#updateCurveProperties()  (after)  -> atur posisi/skala/alpha/z tiap kartu
 *   - TaskView#resetViewTransforms()       (after)  -> pasang ulang posisi & z setelah di-reset
 * Hook lain di v3 (getPageSpacing, onMeasure, getTaskViewAt(float,float)) nggak kepasang di A11
 * karena method-nya nggak dideklarasi di RecentsView, jadi sengaja nggak dibawa.
 * Juga sengaja NGGAK nge-hook computeScroll/onLayout/touch (biar nggak geter kayak v4).
 *
 * Setting (dibaca ulang tiap ~1 detik, nggak perlu restart):
 *   matiin  : adb shell settings put global trebuchetplus_stack 0
 *   nyalain : adb shell settings delete global trebuchetplus_stack
 *   jarak   : adb shell settings put global trebuchetplus_stack_spacing 4.7   (default v3)
 *   rapet   : adb shell settings put global trebuchetplus_stack_tight 0.72    (default v3)
 *   mode    : adb shell settings put global trebuchetplus_stack_mode 0   (0 = v3, 1 = iOS, default 1)
 *   iOS     : adb shell settings put global trebuchetplus_ios_peek 0.36  (lebar tumpukan kiri, x lebar kartu)
 *   gesture : adb shell settings put global trebuchetplus_stack_live 0   (0 = layout bawaan selama
 *             swipe-up ditahan lalu transisi 250ms; default 1 = tumpukan iOS juga selama gesture)
 *
 * PENTING (v0.6.8): posisi X kartu = mTaskOffsetTranslationX + mFillDismissGapTranslationX + offset kita.
 * Trebuchet nulis setTranslationX lewat TaskView#applyTranslationX tiap frame animasi gesture, jadi
 * offset kita WAJIB ditambahin di hook after applyTranslationX, jangan setTranslationX langsung
 * (dulu dua-duanya saling timpa -> kartu kedip/ketuker).
 *   debug   : adb shell settings put global trebuchetplus_stack_dbg 1    (log siapa yang ngubah posisi kartu)
 *
 * Mode iOS: posisi kartu = fungsi langsung dari posisi scroll (nggak ada smoothing antar frame,
 * jadi nggak bisa geter). Kanan nutup kartu fokus ~12%, kiri numpuk makin rapet.
 * Kartu fokus (tengah) offset-nya 0, jadi transisi swipe-up dari app tetap mulus.
 */
final class StackingRecents {

    static final String KEY_ON = "trebuchetplus_stack";
    static final String KEY_SPACING = "trebuchetplus_stack_spacing";
    static final String KEY_TIGHT = "trebuchetplus_stack_tight";
    static final String KEY_MODE = "trebuchetplus_stack_mode";
    static final String KEY_PEEK = "trebuchetplus_ios_peek";
    static final float DEF_PEEK = 0.36f;
    static final float RIGHT_GAP = 0.875f;   // kartu kanan mulai di 87.5% lebar kartu fokus
    static final float DEF_SPACING = 4.7f;
    static final float DEF_TIGHT = 0.72f;

    static final String RV = "com.android.quickstep.views.RecentsView";
    static final String TV = "com.android.quickstep.views.TaskView";
    static final String OH = "com.android.launcher3.touch.PagedOrientationHandler";

    private static final String F_OFFSET = "tp_stack_offset";
    private static final String F_Z = "tp_stack_z";

    private static Class<?> sTaskView;
    private static Method sGetHandler, sPrimaryScroll, sMeasuredSize;

    private static long sCfgAt;
    private static boolean sOn = true;
    private static float sSpacing = DEF_SPACING, sTight = DEF_TIGHT, sPeek = DEF_PEEK;
    private static int sMode = 1;
    private static boolean sRunLogged, sErrLogged;
    /** Kartu app yang lagi jalan. Alpha-nya diatur Trebuchet (0 selama gesture = live tile). */
    private static View sRunning;
    private static long sDbgAt;
    private static int sDbgLeft;
    private static final String F_ORDER = "tp_stack_order";
    static final String KEY_LIVE = "trebuchetplus_stack_live";
    static final String KEY_DBG = "trebuchetplus_stack_dbg";
    static final long BLEND_MS = 250;
    private static int sLiveMode;
    private static boolean sDbg, sLiveNow, sInApply, sWasLive, sLiveLogged;
    private static long sLiveEndAt, sDbgAt2;
    private static final String F_ORDER_ON = "tp_stack_order_on";
    private static Class<?> sRvCls;
    private static Method sApplyTx;
    private static boolean sOrderLogged;

    private StackingRecents() {}

    static void install(ClassLoader cl) {
        sTaskView = Hooks.cls(cl, TV);
        Class<?> rv = Hooks.cls(cl, RV);
        Class<?> oh = Hooks.cls(cl, OH);
        if (sTaskView == null || rv == null || oh == null) {
            L.i("MISS stack: class RecentsView/TaskView/PagedOrientationHandler nggak lengkap");
            return;
        }
        sRvCls = rv;
        // Urutan gambar kartu diatur sendiri. translationZ ternyata nggak bisa diandelin: kalau Z
        // kartu sempet 0 (reset), Android gambar sesuai index anak -> kartu kiri jauh nongol di depan.
        Hooks.hook(cl, "android.view.ViewGroup", "getChildDrawingOrder", int.class, int.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!sRvCls.isInstance(param.thisObject)) return;
                Object o = XposedHelpers.getAdditionalInstanceField(param.thisObject, F_ORDER);
                if (!(o instanceof int[])) return;
                int[] order = (int[]) o;
                int count = (Integer) param.args[0], pos = (Integer) param.args[1];
                if (order.length == count && pos >= 0 && pos < count) param.setResult(order[pos]);
            }
        });
        sGetHandler = method(rv, "getPagedOrientationHandler");
        sPrimaryScroll = method(oh, "getPrimaryScroll", View.class);
        sMeasuredSize = method(oh, "getMeasuredSize", View.class);
        if (sGetHandler == null || sPrimaryScroll == null || sMeasuredSize == null) {
            L.i("stack: dibatalin, method orientasi nggak lengkap");
            return;
        }

        Hooks.hook(cl, RV, "updateCurveProperties", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    sInApply = true;
                    try {
                        apply((ViewGroup) param.thisObject);
                    } finally {
                        sInApply = false;
                    }
                } catch (Throwable t) {
                    if (!sErrLogged) {
                        sErrLogged = true;
                        L.e("stack: error di updateCurveProperties (dilog sekali)", t);
                    }
                }
            }
        });

        Hooks.hook(cl, TV, "resetViewTransforms", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!sOn) return;
                View child = (View) param.thisObject;
                Object z = XposedHelpers.getAdditionalInstanceField(child, F_Z);
                Object off = XposedHelpers.getAdditionalInstanceField(child, F_OFFSET);
                if (off instanceof Float) setOffset(child, (Float) off);
            }
        });
        // Trebuchet: applyTranslationX() = setTranslationX(taskOffset + fillDismissGap). Offset kita ditambah di sini.
        sApplyTx = XposedHelpers.findMethodExactIfExists(sTaskView, "applyTranslationX");
        if (sApplyTx != null) sApplyTx.setAccessible(true);
        Hooks.hook(cl, TV, "applyTranslationX", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!sOn) return;
                View c = (View) param.thisObject;
                Object off = XposedHelpers.getAdditionalInstanceField(c, F_OFFSET);
                if (off instanceof Float && (Float) off != 0f) {
                    sInApply = true;
                    try {
                        c.setTranslationX(c.getTranslationX() + (Float) off);
                    } finally {
                        sInApply = false;
                    }
                }
            }
        });
        installDebug(cl);
    }

    /** Simpen offset kita, lalu suruh Trebuchet ngitung ulang X (base dia + offset kita lewat hook). */
    private static void setOffset(View c, float offset) {
        XposedHelpers.setAdditionalInstanceField(c, F_OFFSET, offset);
        if (sApplyTx != null) {
            try {
                sApplyTx.invoke(c);
                return;
            } catch (Throwable ignored) {
            }
        }
        c.setTranslationX(offset);   // cadangan kalau applyTranslationX nggak ada
    }

    /** Debug: siapa (selain kita) yang ngubah posisi/skala kartu selama swipe-up ditahan. */
    static void installDebug(ClassLoader cl) {
        XC_MethodHook dbg = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (!sDbg || !sLiveNow || sInApply) return;
                if (sTaskView == null || !sTaskView.isInstance(param.thisObject)) return;
                long now = SystemClock.uptimeMillis();
                if (now - sDbgAt2 < 300) return;
                sDbgAt2 = now;
                StringBuilder sb = new StringBuilder();
                int k = 0;
                for (StackTraceElement e : new Throwable().getStackTrace()) {
                    String cn = e.getClassName();
                    if (!cn.startsWith("com.android.")) continue;
                    if (k++ > 0) sb.append(" <- ");
                    sb.append(Hooks.shortName(cn)).append('.').append(e.getMethodName());
                    if (k >= 4) break;
                }
                L.i("stack dbg2: " + param.method.getName() + "(" + param.args[0] + ") oleh " + sb);
            }
        };
        Hooks.hook(cl, "android.view.View", "setTranslationX", float.class, dbg);
        Hooks.hook(cl, "android.view.View", "setScaleX", float.class, dbg);
    }

    private static Method method(Class<?> k, String name, Object... params) {
        Method m = XposedHelpers.findMethodExactIfExists(k, name, params);
        L.i((m != null ? "OK   " : "MISS ") + Hooks.id(k.getName(), name, params, params.length) + " (stack)");
        if (m != null) m.setAccessible(true);
        return m;
    }

    private static void readConfig(ContentResolver cr) {
        long now = SystemClock.uptimeMillis();
        if (now - sCfgAt < 1000 && sCfgAt != 0) return;
        sCfgAt = now;
        boolean on = Settings.Global.getInt(cr, KEY_ON, 1) != 0;
        float sp = Settings.Global.getFloat(cr, KEY_SPACING, DEF_SPACING);
        float ti = Settings.Global.getFloat(cr, KEY_TIGHT, DEF_TIGHT);
        int mode = Settings.Global.getInt(cr, KEY_MODE, 1);
        float pk = Settings.Global.getFloat(cr, KEY_PEEK, DEF_PEEK);
        if (pk < 0.1f || pk > 0.8f) pk = DEF_PEEK;
        if (on != sOn || sp != sSpacing || ti != sTight || mode != sMode || pk != sPeek || !sRunLogged) {
            L.i("stack: " + (on ? "ON" : "OFF") + " mode=" + (mode == 0 ? "v3" : "ios")
                    + " spacing=" + sp + " tight=" + ti + " peek=" + pk);
        }
        sMode = mode;
        sLiveMode = Settings.Global.getInt(cr, KEY_LIVE, 1);
        sDbg = Settings.Global.getInt(cr, KEY_DBG, 0) != 0;
        sPeek = pk;
        sOn = on;
        sSpacing = sp;
        sTight = ti;
    }

    private static void apply(ViewGroup rv) throws Exception {
        readConfig(rv.getContext().getContentResolver());
        if (!sOn) {
            undo(rv);
            return;
        }
        Object handler = sGetHandler.invoke(rv);
        if (handler == null) return;
        final float spacing = sSpacing, tight = sTight;
        int scroll = (Integer) sPrimaryScroll.invoke(handler, rv);
        int size = (Integer) sMeasuredSize.invoke(handler, rv);
        if (size <= 0) return;
        float center = scroll + size / 2f;

        List<View> cards = new ArrayList<>();
        for (int i = 0; i < rv.getChildCount(); i++) {
            View c = rv.getChildAt(i);
            if (c != null && sTaskView.isInstance(c)) cards.add(c);
        }
        int n = cards.size();
        if (n == 0) return;
        if (!sRunLogged) {
            sRunLogged = true;
            L.i("stack: jalan, kartu=" + n + " size=" + size);
        }

        float step = size * 0.55f;
        if (n >= 2) {
            float d = Math.abs(cards.get(1).getLeft() - cards.get(0).getLeft());
            if (d > 10f) step = d;
        }

        // Kartu app yang lagi jalan sengaja dibikin transparan sama Trebuchet selama gesture
        // swipe-up (yang kelihatan itu jendela app aslinya, "live tile"). Dulu itu kebaca sebagai
        // "kartu lagi ditutup", jadi kartu kiri ketarik ke tengah lalu lompat pas gesture selesai.
        View running = null;
        try {
            Object r = XposedHelpers.callMethod(rv, "getRunningTaskView");
            if (r instanceof View) running = (View) r;
        } catch (Throwable ignored) {
        }
        sRunning = running;

        // Selama swipe-up dari app (live tile), scroll RecentsView belum tentu udah di halaman app
        // yang jalan, jadi titik tengah dari scroll bisa nunjuk kartu lain -> urutan tumpukan kiri
        // bolak-balik (kedip). Selama itu, titik tengah diambil dari kartu app yang lagi jalan.
        if (running != null && running.getParent() == rv) {
            float runCenter = running.getLeft() + running.getWidth() / 2f;
            boolean live = running.getAlpha() < 0.99f;
            int runIdx = cards.indexOf(running);
            if (live || (scroll == 0 && runIdx > 0)) {
                if (false && live && sDbgLeft > 0) {
                    long now = SystemClock.uptimeMillis();
                    if (now - sDbgAt > 250) {
                        sDbgAt = now;
                        sDbgLeft--;
                        L.i("stack dbg: live scroll=" + scroll + " centerScroll=" + Math.round(center)
                                + " centerRun=" + Math.round(runCenter) + " runIdx=" + runIdx + "/" + n);
                    }
                }
                center = runCenter;
            } else {
                sDbgLeft = 12;   // gesture berikutnya boleh nge-log lagi (maks 12 baris)
            }
        }

        float[] dist = new float[n], prog = new float[n], weight = new float[n];
        for (int i = 0; i < n; i++) {
            View c = cards.get(i);
            dist[i] = c.getLeft() + c.getWidth() / 2f - center;
            if (c == running && Math.abs(c.getTranslationY()) < 1f) {
                prog[i] = 0f;
                weight[i] = 1f;
                continue;
            }
            float drag = curve(clamp(Math.abs(c.getTranslationY()) / Math.max(1f, c.getHeight() * 0.65f), 0f, 1f));
            // alpha cuma dihitung kalau kartunya emang lagi gerak keluar (swipe tutup)
            float fade = (c.getAlpha() < 0.98f && Math.abs(c.getTranslationY()) > 1f)
                    ? curve(clamp(1f - c.getAlpha(), 0f, 1f)) : 0f;
            prog[i] = Math.max(drag, fade);
            weight[i] = (c.getVisibility() == View.VISIBLE && c.getAlpha() >= 0.05f) ? 1f - prog[i] : 0f;
        }

        if (sMode != 0) {
            boolean liveNow = running != null && running.getParent() == rv && running.getAlpha() < 0.99f;
            sLiveNow = liveNow;
            float g = blend(rv, liveNow, cards);
            if (g <= 0f) {
                applyDrawOrder(rv);
                return;
            }
            applyIos(cards, dist, prog, weight, step, g);
            applyDrawOrder(rv);
            return;
        }

        for (int i = 0; i < n; i++) {
            View c = cards.get(i);
            float d = dist[i];
            IosRecents.setLabelFocus(c, 1f);

            if (weight[i] <= 0f && (c.getVisibility() != View.VISIBLE || c.getAlpha() < 0.01f)) {
                XposedHelpers.setAdditionalInstanceField(c, F_OFFSET, 0f);
                XposedHelpers.setAdditionalInstanceField(c, F_Z, 0f);
                continue;
            }

            float offset;
            if (d <= 0f) {
                // kiri + tengah: numpuk ke kiri
                float rank = 0f, pull = 0f;
                for (int j = 0; j < n; j++) {
                    if (j == i || dist[j] <= d) continue;
                    if (weight[j] > 0.01f) {
                        float rw = clamp((dist[j] - 40f) / 80f, 0f, 1f);
                        if (rw < 1f) rank += weight[j] * (1f - rw);
                    }
                    if (dist[j] < 60f && prog[j] > pull) pull = prog[j];
                }
                float vd = Math.min(0f, d + pull * step);
                float avd = Math.abs(vd);
                float peek = clamp(14f * spacing, size * 0.03f, size * 0.12f);
                float stackTarget = -rank * peek;
                float baseK = 55f * spacing;
                float exponent = 0.8f * tight + 1.2f + rank * 0.05f;
                float hill = (float) (1.0 / (1.0 + Math.pow(avd / baseK, exponent)));
                float target = Math.min(0f, vd * hill + (1f - hill) * stackTarget);
                offset = target - d;

                float vp = Math.min(1f, avd / (size * 2.5f));
                float scale = 1f - vp * 0.2f;
                c.setScaleX(scale);
                c.setScaleY(scale);
                if (weight[i] > 0.98f && c != sRunning) c.setAlpha(1f - 0.2f * vp);
                float z = 100f - rank;
                XposedHelpers.setAdditionalInstanceField(c, F_Z, z);
                // urutan tumpukan diatur lewat getChildDrawingOrder, bukan translationZ
            } else {
                // kanan: nempel ke kartu tengah, numpuk di atas
                float pull = 0f;
                for (int j = 0; j < n; j++) {
                    if (j == i) continue;
                    if (dist[j] < d && dist[j] >= -40f && prog[j] > pull) pull = prog[j];
                }
                float vd = Math.max(0f, d - pull * step);
                float avd = Math.abs(vd);
                float z = (i == n - 1) ? 200f : 150f - i;
                XposedHelpers.setAdditionalInstanceField(c, F_Z, z);
                // urutan tumpukan diatur lewat getChildDrawingOrder, bukan translationZ
                float peekR = clamp(35f * spacing, size * 0.08f, size * 0.25f);
                float decay = Math.min(1f, avd / (size * 0.8f));
                float pos = Math.max(0f, vd - peekR * decay);
                offset = pos - d;

                float p = Math.min(1f, avd / (size * 1.5f));
                float scale = 1f + 0.04f * p;
                c.setScaleX(scale);
                c.setScaleY(scale);
                if (weight[i] > 0.98f && c != sRunning) c.setAlpha(1f - 0.02f * p);
            }
            setOffset(c, offset);
        }
        applyDrawOrder(rv);
    }

    /**
     * Susun urutan gambar: kunci = nilai z hitungan kita (makin gede makin depan).
     * Anak yang bukan kartu digambar paling belakang. Sort stabil, jadi z sama = urutan index.
     */
    private static void applyDrawOrder(ViewGroup rv) {
        int cc = rv.getChildCount();
        Integer[] idx = new Integer[cc];
        final float[] key = new float[cc];
        for (int i = 0; i < cc; i++) {
            idx[i] = i;
            View ch = rv.getChildAt(i);
            Object z = ch != null && sTaskView.isInstance(ch) ? XposedHelpers.getAdditionalInstanceField(ch, F_Z) : null;
            key[i] = z instanceof Float ? (Float) z : -1000f;
        }
        Arrays.sort(idx, (a, b) -> Float.compare(key[a], key[b]));
        int[] order = new int[cc];
        for (int i = 0; i < cc; i++) order[i] = idx[i];
        XposedHelpers.setAdditionalInstanceField(rv, F_ORDER, order);
        if (!Boolean.TRUE.equals(XposedHelpers.getAdditionalInstanceField(rv, F_ORDER_ON))) {
            XposedHelpers.callMethod(rv, "setChildrenDrawingOrderEnabled", true);
            XposedHelpers.setAdditionalInstanceField(rv, F_ORDER_ON, true);
            if (!sOrderLogged) {
                sOrderLogged = true;
                L.i("stack: urutan gambar kartu diatur sendiri (anak=" + cc + ")");
            }
        }
    }

    /** Mode iOS. Semua posisi dihitung ulang dari scroll tiap frame (tanpa lerp). */
    /**
     * Selama swipe-up dari app ditahan (live tile), tumpukan iOS dimatiin: posisi kartu diserahin ke
     * Trebuchet, jadi nggak ada yang rebutan. Begitu jari lepas, tumpukan masuk halus dalam 250ms.
     * Return 0 = jangan sentuh kartu, 1 = tumpukan penuh.
     */
    private static float blend(ViewGroup rv, boolean live, List<View> cards) {
        if (sLiveMode != 0) return 1f;
        long now = SystemClock.uptimeMillis();
        if (live) {
            if (!sWasLive) {
                sWasLive = true;
                for (View c : cards) {
                    setOffset(c, 0f);
                    c.setScaleX(1f);
                    c.setScaleY(1f);
                    IosRecents.setLabelFocus(c, 1f);
                }
                if (!sLiveLogged) {
                    sLiveLogged = true;
                    L.i("stack: gesture ditahan -> layout bawaan, transisi " + BLEND_MS + "ms pas jari lepas");
                }
            }
            return 0f;
        }
        if (sWasLive) {
            sWasLive = false;
            sLiveEndAt = now;
        }
        if (sLiveEndAt == 0) return 1f;
        float t = (now - sLiveEndAt) / (float) BLEND_MS;
        if (t >= 1f) {
            sLiveEndAt = 0;
            return 1f;
        }
        rv.postOnAnimation(() -> {
            try {
                XposedHelpers.callMethod(rv, "updateCurveProperties");
            } catch (Throwable ignored) {
            }
        });
        float u = 1f - (1f - t) * (1f - t);
        return Math.max(0.01f, u);
    }

    private static void applyIos(List<View> cards, float[] dist, float[] prog, float[] weight, float step, float g) {
        int n = cards.size();
        float peek = sPeek;
        for (int i = 0; i < n; i++) {
            View c = cards.get(i);
            float d = dist[i];
            if (weight[i] <= 0f && (c.getVisibility() != View.VISIBLE || c.getAlpha() < 0.01f)) {
                XposedHelpers.setAdditionalInstanceField(c, F_OFFSET, 0f);
                XposedHelpers.setAdditionalInstanceField(c, F_Z, 0f);
                continue;
            }
            float w = c.getWidth();
            if (w <= 0f || step <= 0f) continue;

            // "pull": kalau kartu di antara lagi di-swipe buat ditutup, kartu ini ikut geser ngisi
            float vd;
            if (d <= 0f) {
                float pull = 0f;
                for (int j = 0; j < n; j++) {
                    if (j != i && dist[j] > d && dist[j] < 60f && prog[j] > pull) pull = prog[j];
                }
                vd = Math.min(0f, d + pull * step);
            } else {
                float pull = 0f;
                for (int j = 0; j < n; j++) {
                    if (j != i && dist[j] < d && dist[j] >= -40f && prog[j] > pull) pull = prog[j];
                }
                vd = Math.max(0f, d - pull * step);
            }

            float p = vd / step;      // 0 = kartu fokus, 1 = satu kartu ke kanan, -1 = ke kiri
            float target, scale;
            if (p >= 0f) {
                target = p * RIGHT_GAP * w;
                scale = 1f;
            } else {
                float q = -p;
                target = -w * peek * (1f - (float) Math.exp(-1.1f * q));
                scale = 1f - 0.04f * Math.min(q, 4f);
            }
            float offset = (target - d) * g;
            scale = 1f + (scale - 1f) * g;

            c.setScaleX(scale);
            c.setScaleY(scale);
            if (weight[i] > 0.98f && c != sRunning && c.getAlpha() != 1f) c.setAlpha(1f);
            float z = 100f + 10f * clamp(p, -9f, 9f);   // kanan selalu di atas kiri
            XposedHelpers.setAdditionalInstanceField(c, F_Z, z);
            // urutan tumpukan diatur lewat getChildDrawingOrder, bukan translationZ
            setOffset(c, offset);
            IosRecents.setLabelFocus(c, 1f + ((1f - Math.abs(p) * 2f) - 1f) * g);
        }
    }

    /** Dipanggil kalau fitur dimatiin pas recents lagi kebuka: balikin posisi kartu. */
    private static void undo(ViewGroup rv) {
        if (XposedHelpers.getAdditionalInstanceField(rv, F_ORDER) != null) {
            XposedHelpers.removeAdditionalInstanceField(rv, F_ORDER);
            XposedHelpers.removeAdditionalInstanceField(rv, F_ORDER_ON);
            try {
                XposedHelpers.callMethod(rv, "setChildrenDrawingOrderEnabled", false);
            } catch (Throwable ignored) {
            }
        }
        for (int i = 0; i < rv.getChildCount(); i++) {
            View c = rv.getChildAt(i);
            if (c == null || !sTaskView.isInstance(c)) continue;
            Object off = XposedHelpers.getAdditionalInstanceField(c, F_OFFSET);
            XposedHelpers.removeAdditionalInstanceField(c, F_OFFSET);
            XposedHelpers.removeAdditionalInstanceField(c, F_Z);
            if (off instanceof Float && (Float) off != 0f) {
                if (sApplyTx != null) {
                    try {
                        sApplyTx.invoke(c);
                    } catch (Throwable ignored) {
                        c.setTranslationX(0f);
                    }
                } else {
                    c.setTranslationX(0f);
                }
            }
        }
    }

    /** Sama kayak customCurve di v3: c^2 * (2.5 - 1.5c). */
    private static float curve(float x) {
        float c = clamp(x, 0f, 1f);
        return c * c * (2.5f - 1.5f * c);
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }
}
