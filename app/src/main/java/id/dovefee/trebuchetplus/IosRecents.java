package id.dovefee.trebuchetplus;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Fitur: tampilan recents ala iOS (bagian yang aman di Android 11).
 *   1. Tombol "Clear all" di samping tombol Screenshot (RecentsView#dismissAllTasks bawaan, private)
 *   2. Sudut kartu lebih bulat (constructor TaskView$FullscreenDrawParams; TaskCornerRadius#get
 *      ke-inline di ROM jadi hook-nya nggak pernah kepanggil)
 *   3. Ikon app pindah ke kiri atas kartu + nama app (cuma kartu fokus yang nampilin nama)
 *   4. Background recents lebih gelap (OverviewState#getOverviewScrimAlpha, bawaan 0.5)
 *   5. Kartu lebih kecil (BaseActivityInterface#calculateTaskSizeInternal) -> lebih banyak kartu kelihatan
 *   6. Ikon + nama di ATAS kartu (translationY), long press kartu = buka menu
 *   7. Menu long press lebih ringkas (lebar 70%, tanpa header, baris horizontal, sudut bulat)
 *   8. Clear all lama di ujung kanan disembunyiin (mDisallowScrollToClearAll)
 * Nggak nyentuh scroll/layout/touch RecentsView (biar nggak geter kayak v4).
 *
 * Setting (settings global). (R) = baru kepakai setelah launcher restart:
 *   trebuchetplus_ios           0 = matiin semua bagian iOS (R)
 *   trebuchetplus_ios_clearall  0 = tanpa tombol Clear all (R)
 *   trebuchetplus_ios_radius    sudut kartu (dp), default 20, 0 = bawaan (R)
 *   trebuchetplus_ios_label     0 = ikon kayak bawaan, tanpa nama (R)
 *   trebuchetplus_ios_scrim     gelap background 0..1, default 0.8, -1 = bawaan (pas recents dibuka lagi)
 *   trebuchetplus_ios_card      ukuran kartu 0.6..1, default 0.85, 1 = bawaan (R)
 *   trebuchetplus_ios_iconpos   1 = ikon di atas kartu (default), 0 = setengah di kartu (R)
 *   trebuchetplus_ios_menu      0 = menu long press bawaan (langsung)
 *   trebuchetplus_ios_oldclear  1 = tampilin lagi Clear all lama di ujung (R)
 *   trebuchetplus_ios_hold      lama tahan kartu buat buka menu (ms), default 300 (R)
 *   trebuchetplus_ios_iconsize  ukuran ikon 0.5..1, default 0.8 (R)
 *   trebuchetplus_ios_card_y    geser kartu ke bawah (dp), default 24, 0 = tengah (R)
 * Restart launcher: adb shell am force-stop com.android.launcher3
 */
final class IosRecents {

    static final String KEY_ON = "trebuchetplus_ios";
    static final String KEY_CLEAR = "trebuchetplus_ios_clearall";
    static final String KEY_RADIUS = "trebuchetplus_ios_radius";
    static final String KEY_LABEL = "trebuchetplus_ios_label";
    static final String KEY_SCRIM = "trebuchetplus_ios_scrim";
    static final String KEY_CARD = "trebuchetplus_ios_card";
    static final float DEF_CARD = 0.85f;
    static final String KEY_ICONPOS = "trebuchetplus_ios_iconpos";
    static final String KEY_MENU = "trebuchetplus_ios_menu";
    static final String KEY_OLDCLEAR = "trebuchetplus_ios_oldclear";
    static final String KEY_HOLD = "trebuchetplus_ios_hold";
    static final String KEY_ICONSIZE = "trebuchetplus_ios_iconsize";
    static final String KEY_CARD_Y = "trebuchetplus_ios_card_y";
    static final float DEF_ICONSIZE = 0.8f;
    static final int DEF_CARD_Y_DP = 24;
    static final int MENU_RADIUS_DP = 14;
    private static final String F_MENU_SHIFT = "tp_ios_menu_shift";
    private static final String F_MENU_BASEX = "tp_ios_menu_basex";
    static final String TMV = "com.android.quickstep.views.TaskMenuView";
    static final String CAB = "com.android.quickstep.views.ClearAllButton";
    private static Class<?> sMenuCls;
    static final int DEF_RADIUS_DP = 36;
    static final float DEF_SCRIM = 0.8f;

    static final String RV = "com.android.quickstep.views.RecentsView";
    static final String TV = "com.android.quickstep.views.TaskView";
    static final String OAV = "com.android.quickstep.views.OverviewActionsView";
    static final String FDP = "com.android.quickstep.views.TaskView$FullscreenDrawParams";
    static final String BAI = "com.android.quickstep.BaseActivityInterface";
    static final String DP = "com.android.launcher3.DeviceProfile";
    static final String ROS = "com.android.quickstep.util.RecentsOrientedState";
    static final String OVS = "com.android.launcher3.uioverrides.states.OverviewState";
    static final String LAUNCHER = "com.android.launcher3.Launcher";

    private static final String F_RV = "tp_ios_rv";
    private static final String F_LABEL = "tp_ios_label";
    private static final String F_LABEL_OK = "tp_ios_label_ok";
    private static final String F_LABEL_BASE = "tp_ios_label_base";
    private static final String F_LABEL_FOCUS = "tp_ios_label_focus";

    private static java.lang.reflect.Method sDismissAll;

    private static final Map<String, String> sLabels = new HashMap<>();
    private static boolean sRadiusLogged, sScrimLogged, sPlaceLogged, sCardLogged, sMenuLogged;
    private static final String F_ICON_UP = "tp_ios_icon_up";

    private IosRecents() {}

    static void install(ClassLoader cl) {
        // 1. Clear all di samping Screenshot. dismissAllTasks itu PRIVATE di RecentsView,
        //    jadi harus diambil langsung dari class RecentsView (callMethod nggak nemu).
        Class<?> rvCls = Hooks.cls(cl, RV);
        if (rvCls != null) {
            sDismissAll = XposedHelpers.findMethodExactIfExists(rvCls, "dismissAllTasks", View.class);
            if (sDismissAll != null) sDismissAll.setAccessible(true);
            L.i((sDismissAll != null ? "OK   " : "MISS ") + "RecentsView#dismissAllTasks(View) (ios)");
        }
        Hooks.hook(cl, RV, "onAttachedToWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object av = XposedHelpers.getObjectField(param.thisObject, "mActionsView");
                if (av != null) XposedHelpers.setAdditionalInstanceField(av, F_RV, param.thisObject);
                Context c = ((View) param.thisObject).getContext();
                if (hideOldClear(c)) {
                    XposedHelpers.setBooleanField(param.thisObject, "mDisallowScrollToClearAll", true);
                    Object cab = XposedHelpers.getObjectField(param.thisObject, "mClearAllButton");
                    if (cab instanceof View) ghost((View) cab);
                }
            }
        });
        Hooks.hook(cl, OAV, "onFinishInflate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    addClearAll((FrameLayout) param.thisObject);
                } catch (Throwable t) {
                    L.e("ios: gagal pasang Clear all", t);
                }
            }
        });

        // 2. Sudut kartu (dibaca sekali waktu kartu dibikin)
        Hooks.hookCtor(cl, FDP, Context.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Context c = (Context) param.args[0];
                if (c == null || !on(c)) return;
                int dp = gi(c, KEY_RADIUS, DEF_RADIUS_DP);
                if (dp <= 0) return;
                float px = dp(c, dp);
                float orig = XposedHelpers.getFloatField(param.thisObject, "mCornerRadius");
                if (px > orig) {
                    XposedHelpers.setFloatField(param.thisObject, "mCornerRadius", px);
                    XposedHelpers.setFloatField(param.thisObject, "mCurrentDrawnCornerRadius", px);
                }
                if (!sRadiusLogged) {
                    sRadiusLogged = true;
                    L.i("ios: sudut kartu " + orig + "px -> " + Math.max(px, orig) + "px");
                }
            }
        });

        // 5. Ukuran kartu
        Hooks.hook(cl, BAI, "calculateTaskSizeInternal", Context.class, DP, float.class, float.class,
                float.class, float.class, android.graphics.Rect.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Context c = (Context) param.args[0];
                android.graphics.Rect r = (android.graphics.Rect) param.args[6];
                if (c == null || r == null || r.isEmpty() || !on(c)) return;
                float f = gf(c, KEY_CARD, DEF_CARD);
                if (f < 0.6f || f > 1f) f = 1f;
                int dy = Math.round(dp(c, gi(c, KEY_CARD_Y, DEF_CARD_Y_DP)));
                if (f == 1f && dy == 0) return;
                int w0 = r.width(), h0 = r.height();
                int w = Math.round(w0 * f), hh = Math.round(h0 * f);
                int left = r.centerX() - w / 2, top = r.centerY() - hh / 2 + dy;
                r.set(left, top, left + w, top + hh);
                if (!sCardLogged) {
                    sCardLogged = true;
                    L.i("ios: ukuran kartu " + w0 + "x" + h0 + " -> " + w + "x" + hh + ", turun " + dy + "px");
                }
            }
        });

        // 3. Ikon kiri atas + nama app
        Hooks.hook(cl, TV, "onFinishInflate", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    addLabel((FrameLayout) param.thisObject);
                } catch (Throwable t) {
                    L.e("ios: gagal pasang label", t);
                }
            }
        });
        Hooks.hook(cl, TV, "setOrientationState", ROS, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    placeIcon((FrameLayout) param.thisObject);
                } catch (Throwable t) {
                    L.e("ios: gagal atur posisi ikon", t);
                }
            }
        });
        Hooks.hook(cl, TV, "setIcon", Drawable.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                TextView label = label(param.thisObject);
                if (label == null) return;
                if (param.args[0] == null) {
                    label.setText("");
                    return;
                }
                try {
                    label.setText(appName(label.getContext(), param.thisObject));
                } catch (Throwable t) {
                    label.setText("");
                }
            }
        });
        Hooks.hook(cl, TV, "setIconScaleAndDim", float.class, boolean.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                float base = clamp((Float) param.args[0]);
                XposedHelpers.setAdditionalInstanceField(param.thisObject, F_LABEL_BASE, base);
                applyLabelAlpha(param.thisObject);
            }
        });
        Hooks.hook(cl, TV, "setFullscreenProgress", float.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                TextView label = label(param.thisObject);
                if (label == null) return;
                Object ok = XposedHelpers.getAdditionalInstanceField(param.thisObject, F_LABEL_OK);
                View icon = (View) XposedHelpers.getObjectField(param.thisObject, "mIconView");
                boolean show = Boolean.TRUE.equals(ok) && icon != null && icon.getVisibility() == View.VISIBLE;
                label.setVisibility(show ? View.VISIBLE : View.INVISIBLE);
                // ikon di luar batas kartu: jangan di-clip (Trebuchet nyalain clip lagi tiap progress berubah)
                if (Boolean.TRUE.equals(XposedHelpers.getAdditionalInstanceField(param.thisObject, F_ICON_UP))
                        && (Float) param.args[0] == 0f) {
                    ((ViewGroup) param.thisObject).setClipChildren(false);
                }
            }
        });

        // 8. Clear all lama: nggak bisa di-scroll ke situ + nggak kelihatan
        Hooks.hook(cl, RV, "setDisallowScrollToClearAll", boolean.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (hideOldClear(((View) param.thisObject).getContext())) param.args[0] = true;
            }
        });
        Hooks.hook(cl, CAB, "updateAlpha", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View b = (View) param.thisObject;
                if (hideOldClear(b.getContext())) ghost(b);
            }
        });

        // 6b. Long press kartu = buka menu (ikonnya pindah ke luar kartu, jadi tap ikon bisa nggak kena)
        sMenuCls = Hooks.cls(cl, TMV);
        // 7. Menu long press
        Hooks.hook(cl, TMV, "orientAroundTaskView", TV, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    styleMenu((ViewGroup) param.thisObject);
                } catch (Throwable t) {
                    L.e("ios: gagal rapihin menu", t);
                }
            }
        });

        // 7b. Sudut menu waktu animasi buka/tutup (radius bawaannya ikut sudut kartu asli 3.5px)
        Hooks.hook(cl, TMV, "createOpenCloseOutlineProvider", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Context c = ((View) param.thisObject).getContext();
                Object p = param.getResult();
                if (p == null || !on(c) || gi(c, KEY_MENU, 1) == 0) return;
                float r = dp(c, MENU_RADIUS_DP);
                XposedHelpers.setFloatField(p, "mStartRadius", r);
                XposedHelpers.setFloatField(p, "mEndRadius", r);
            }
        });
        // 7c. Menu di tengah kartu: setPosition nge-set X absolut, jadi geser ulang tiap dipanggil
        Hooks.hook(cl, TMV, "setPosition", float.class, float.class, "com.android.launcher3.touch.PagedOrientationHandler",
                new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                View m = (View) param.thisObject;
                XposedHelpers.setAdditionalInstanceField(m, F_MENU_BASEX, m.getX());
                Object s = XposedHelpers.getAdditionalInstanceField(m, F_MENU_SHIFT);
                if (s instanceof Float) m.setX(m.getX() + (Float) s);
            }
        });

        // 4. Background lebih gelap
        Hooks.hook(cl, OVS, "getOverviewScrimAlpha", LAUNCHER, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Context c = (Context) param.args[0];
                if (c == null || !on(c)) return;
                float v = gf(c, KEY_SCRIM, DEF_SCRIM);
                if (v < 0f || v > 1f) return;
                if (!sScrimLogged) {
                    sScrimLogged = true;
                    L.i("ios: gelap background " + param.getResult() + " -> " + v);
                }
                param.setResult(v);
            }
        });
    }

    // ---------------------------------------------------------------- Clear all

    private static void addClearAll(FrameLayout av) {
        Context c = av.getContext();
        if (!on(c) || gi(c, KEY_CLEAR, 1) == 0) return;
        Resources res = c.getResources();
        String pkg = c.getPackageName();
        int ssId = res.getIdentifier("action_screenshot", "id", pkg);
        View ss = ssId != 0 ? av.findViewById(ssId) : null;
        if (!(ss instanceof TextView) || !(ss.getParent() instanceof LinearLayout)) {
            L.i("MISS ios: tombol action_screenshot nggak ketemu, Clear all dilewati");
            return;
        }
        TextView src = (TextView) ss;
        LinearLayout row = (LinearLayout) ss.getParent();

        Button b = new Button(c, null, 0, 0);
        Drawable bg = src.getBackground();
        if (bg != null && bg.getConstantState() != null) {
            b.setBackground(bg.getConstantState().newDrawable(res).mutate());
        }
        if (src.getTextColors() != null) b.setTextColor(src.getTextColors());
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, src.getTextSize());
        b.setTypeface(src.getTypeface());
        b.setAllCaps(src.isAllCaps());
        b.setLetterSpacing(src.getLetterSpacing());
        b.setGravity(src.getGravity());
        b.setMinHeight(src.getMinHeight());
        b.setMinimumHeight(src.getMinimumHeight());
        b.setPaddingRelative(src.getPaddingStart(), src.getPaddingTop(), src.getPaddingEnd(), src.getPaddingBottom());
        b.setStateListAnimator(null);
        int txt = res.getIdentifier("recents_clear_all", "string", pkg);
        b.setText(txt != 0 ? res.getString(txt) : "Clear all");

        ViewGroup.LayoutParams slp = ss.getLayoutParams();
        LinearLayout.LayoutParams lp = slp instanceof LinearLayout.LayoutParams
                ? new LinearLayout.LayoutParams((LinearLayout.LayoutParams) slp)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(lp.getMarginStart() + (int) dp(c, 16));
        row.addView(b, row.indexOfChild(ss) + 1, lp);

        b.setOnClickListener(v -> {
            Object rv = XposedHelpers.getAdditionalInstanceField(av, F_RV);
            if (rv == null) {
                L.i("ios: Clear all ditap, tapi RecentsView belum ketemu");
                return;
            }
            try {
                if (sDismissAll != null) {
                    sDismissAll.invoke(rv, v);
                    L.i("ios: Clear all ditap -> dismissAllTasks");
                } else {
                    // cadangan: klik tombol Clear all bawaan di ujung
                    Object cab = XposedHelpers.getObjectField(rv, "mClearAllButton");
                    if (cab instanceof View) ((View) cab).performClick();
                    L.i("ios: Clear all ditap -> tombol bawaan");
                }
            } catch (Throwable t) {
                L.e("ios: Clear all gagal", t);
            }
        });
        L.i("ios: tombol Clear all dipasang");
    }

    // ---------------------------------------------------------------- ikon + nama

    private static void addLabel(FrameLayout tv) {
        Context c = tv.getContext();
        if (!on(c) || gi(c, KEY_LABEL, 1) == 0) return;
        Resources res = c.getResources();
        int mId = res.getIdentifier("task_thumbnail_top_margin", "dimen", c.getPackageName());
        int h = mId != 0 ? res.getDimensionPixelSize(mId) : (int) dp(c, 24);

        TextView label = new TextView(c);
        label.setTextColor(Color.WHITE);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setShadowLayer(dp(c, 3), 0, dp(c, 1), 0x99000000);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        label.setIncludeFontPadding(false);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        label.setClickable(false);
        label.setFocusable(false);
        label.setVisibility(View.INVISIBLE);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, h, Gravity.TOP | Gravity.START);
        tv.addView(label, lp);
        XposedHelpers.setAdditionalInstanceField(tv, F_LABEL, label);

        if (gi(c, KEY_ICONPOS, 1) != 0 && sMenuCls != null) {
            tv.setOnLongClickListener(v -> openMenu(v));
            final int hold = Math.max(150, gi(c, KEY_HOLD, 300));
            final float slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
            final boolean[] fired = {false};
            final float[] down = new float[2];
            final Runnable trigger = () -> {
                fired[0] = true;
                tv.cancelLongPress();          // biar long press bawaan nggak ikut jalan
                openMenu(tv);
            };
            tv.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        fired[0] = false;
                        down[0] = e.getRawX();
                        down[1] = e.getRawY();
                        v.postDelayed(trigger, hold);
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - down[0]) > slop || Math.abs(e.getRawY() - down[1]) > slop) {
                            v.removeCallbacks(trigger);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                        v.removeCallbacks(trigger);
                        if (fired[0]) {        // menu udah kebuka: jangan dianggap tap (buka app)
                            fired[0] = false;
                            v.setPressed(false);
                            return true;
                        }
                        break;
                    case android.view.MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(trigger);
                        fired[0] = false;
                        break;
                    default:
                        break;
                }
                return false;
            });
        }
    }

    private static void placeIcon(FrameLayout tv) {
        TextView label = label(tv);
        if (label == null) return;
        View icon = (View) XposedHelpers.getObjectField(tv, "mIconView");
        if (icon == null) return;
        if (icon.getRotation() != 0f || !(icon.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            // landscape / layout aneh: biarin bawaan, label disembunyiin
            XposedHelpers.setAdditionalInstanceField(tv, F_LABEL_OK, false);
            label.setVisibility(View.INVISIBLE);
            return;
        }
        FrameLayout.LayoutParams ilp = (FrameLayout.LayoutParams) icon.getLayoutParams();
        ilp.gravity = Gravity.TOP | Gravity.START;
        ilp.leftMargin = 0;
        ilp.rightMargin = 0;
        // ukuran ikon: simpen ukuran asli sekali, biar nggak makin kecil tiap dipanggil
        Object w0o = XposedHelpers.getAdditionalInstanceField(tv, "tp_ios_icon_w0");
        int w0, h0;
        if (w0o instanceof Integer) {
            w0 = (Integer) w0o;
            h0 = (Integer) XposedHelpers.getAdditionalInstanceField(tv, "tp_ios_icon_h0");
        } else {
            w0 = ilp.width;
            h0 = ilp.height;
            XposedHelpers.setAdditionalInstanceField(tv, "tp_ios_icon_w0", w0);
            XposedHelpers.setAdditionalInstanceField(tv, "tp_ios_icon_h0", h0);
        }
        float isz = gf(tv.getContext(), KEY_ICONSIZE, DEF_ICONSIZE);
        if (isz < 0.5f || isz > 1f) isz = 1f;
        if (w0 > 0) ilp.width = Math.round(w0 * isz);
        if (h0 > 0) ilp.height = Math.round(h0 * isz);
        icon.setLayoutParams(ilp);

        int iconW = ilp.width > 0 ? ilp.width : (int) dp(tv.getContext(), 48);
        FrameLayout.LayoutParams llp = (FrameLayout.LayoutParams) label.getLayoutParams();
        llp.leftMargin = iconW + (int) dp(tv.getContext(), 6);
        label.setLayoutParams(llp);
        boolean up = gi(tv.getContext(), KEY_ICONPOS, 1) != 0;
        int iconH = ilp.height > 0 ? ilp.height : iconW;
        int labelH = llp.height > 0 ? llp.height : iconH / 2;
        if (up) {
            // geser ikon sampai bawahnya 4dp di atas kartu; nama sejajar tengah ikon
            int topMargin = labelH;   // label tingginya = margin atas thumbnail
            float shift = iconH - topMargin + dp(tv.getContext(), 4);
            icon.setTranslationY(-shift);
            label.setTranslationY(iconH / 2f - shift - labelH / 2f);
            tv.setClipChildren(false);
        } else {
            icon.setTranslationY(0f);
            label.setTranslationY(0f);
        }
        XposedHelpers.setAdditionalInstanceField(tv, F_ICON_UP, up);
        XposedHelpers.setAdditionalInstanceField(tv, F_LABEL_OK, true);
        label.setVisibility(icon.getVisibility() == View.VISIBLE ? View.VISIBLE : View.INVISIBLE);
        if (!sPlaceLogged) {
            sPlaceLogged = true;
            L.i("ios: ikon dipindah ke kiri atas (lebar " + iconW + "px, di atas kartu=" + up + "), label nama dipasang");
        }
    }

    private static boolean openMenu(View taskView) {
        try {
            taskView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            XposedHelpers.callStaticMethod(sMenuCls, "showForTask", taskView);
            return true;
        } catch (Throwable t) {
            L.e("ios: long press menu gagal", t);
            return false;
        }
    }

    /** Tiap langkah dibungkus sendiri: kalau satu gagal, sisanya tetap jalan. */
    private static void styleMenu(ViewGroup menu) {
        Context c = menu.getContext();
        if (!on(c) || gi(c, KEY_MENU, 1) == 0) return;
        int ok = 0;

        // 2. header (ikon + nama) dibuang. JANGAN setVisibility ke ikon: IconView#setAlpha
        //    manggil setVisibility, plus LayoutTransition -> loop sampai StackOverflow (v0.6.2).
        try {
            Object icon = XposedHelpers.getObjectField(menu, "mTaskIcon");
            Object name = XposedHelpers.getObjectField(menu, "mTaskName");
            for (Object o : new Object[]{icon, name}) {
                if (!(o instanceof View)) continue;
                View v = (View) o;
                if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).setLayoutTransition(null);
                ViewGroup.LayoutParams l = v.getLayoutParams();
                if (l != null) {
                    l.height = 0;
                    if (l instanceof ViewGroup.MarginLayoutParams) {
                        ((ViewGroup.MarginLayoutParams) l).topMargin = 0;
                        ((ViewGroup.MarginLayoutParams) l).bottomMargin = 0;
                    }
                    v.setLayoutParams(l);
                }
                v.setPadding(0, 0, 0, 0);
                if (v instanceof TextView) ((TextView) v).setText("");
            }
            ok++;
        } catch (Throwable t) {
            L.e("ios: menu header", t);
        }

        // 3. latar sudut bulat
        try {
            boolean night = (c.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setCornerRadius(dp(c, MENU_RADIUS_DP));
            bg.setColor(night ? 0xF22C2C2E : 0xF7FFFFFF);
            menu.setBackground(bg);
            menu.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
            menu.setClipToOutline(true);
            ok++;
        } catch (Throwable t) {
            L.e("ios: menu latar", t);
        }

        // 4. tiap opsi jadi baris: ikon kiri, teks kanan; garis pemisah dibuang
        try {
            Object opts = XposedHelpers.getObjectField(menu, "mOptionLayout");
            if (opts instanceof ViewGroup) {
                ViewGroup og = (ViewGroup) opts;
                og.setLayoutTransition(null);
                og.setPadding(0, 0, 0, 0);
                if (og instanceof LinearLayout) ((LinearLayout) og).setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
                ViewGroup.LayoutParams olp = og.getLayoutParams();
                if (olp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) olp).topMargin = 0;
                    ((ViewGroup.MarginLayoutParams) olp).bottomMargin = 0;
                    og.setLayoutParams(olp);
                }
                // menu nempel ke isi: padding atas = bawah
                int pv = (int) dp(c, 6);
                menu.setPadding(menu.getPaddingLeft(), pv, menu.getPaddingRight(), pv);
                int padH = (int) dp(c, 16), padV = (int) dp(c, 11), icon22 = (int) dp(c, 22);
                for (int i = 0; i < og.getChildCount(); i++) {
                    View row = og.getChildAt(i);
                    if (!(row instanceof LinearLayout)) continue;
                    LinearLayout ll = (LinearLayout) row;
                    ll.setOrientation(LinearLayout.HORIZONTAL);
                    ll.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                    ll.setPadding(padH, padV, padH, padV);
                    ll.setMinimumHeight(0);
                    for (int j = 0; j < ll.getChildCount(); j++) {
                        View ch = ll.getChildAt(j);
                        ViewGroup.LayoutParams clp = ch.getLayoutParams();
                        if (ch instanceof TextView) {
                            ((TextView) ch).setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                            if (clp instanceof LinearLayout.LayoutParams) {
                                LinearLayout.LayoutParams l2 = (LinearLayout.LayoutParams) clp;
                                l2.width = 0;
                                l2.weight = 1f;
                                l2.topMargin = 0;
                                l2.setMarginStart((int) dp(c, 12));
                                ch.setLayoutParams(l2);
                            }
                        } else if (clp != null) {
                            clp.width = icon22;
                            clp.height = icon22;
                            if (clp instanceof ViewGroup.MarginLayoutParams) {
                                ((ViewGroup.MarginLayoutParams) clp).topMargin = 0;
                                ((ViewGroup.MarginLayoutParams) clp).bottomMargin = 0;
                            }
                            ch.setLayoutParams(clp);
                        }
                    }
                }
            }
            ok++;
        } catch (Throwable t) {
            L.e("ios: menu opsi", t);
        }

        // 5. lebar ngikutin isi (maks 70% kartu) + posisi di tengah kartu
        try {
            ViewGroup.LayoutParams lp = menu.getLayoutParams();
            if (lp != null && lp.width > 0) {
                Object base = XposedHelpers.getAdditionalInstanceField(menu, "tp_ios_menu_w");
                Object last = XposedHelpers.getAdditionalInstanceField(menu, "tp_ios_menu_w_set");
                int full = lp.width;
                if (base instanceof Integer && last instanceof Integer && full == (Integer) last) full = (Integer) base;
                XposedHelpers.setAdditionalInstanceField(menu, "tp_ios_menu_w", full);
                int content = menuContentWidth(menu, c);
                int max = Math.round(full * 0.7f);
                int w = content > 0 ? Math.max((int) dp(c, 170), Math.min(max, content)) : max;
                lp.width = w;
                menu.setLayoutParams(lp);
                XposedHelpers.setAdditionalInstanceField(menu, "tp_ios_menu_w_set", w);
                float shift = (full - w) / 2f;
                XposedHelpers.setAdditionalInstanceField(menu, F_MENU_SHIFT, shift);
                Object bx = XposedHelpers.getAdditionalInstanceField(menu, F_MENU_BASEX);
                float baseX = bx instanceof Float ? (Float) bx : menu.getX();
                XposedHelpers.setAdditionalInstanceField(menu, F_MENU_BASEX, baseX);
                menu.setX(baseX + shift);
            }
            ok++;
        } catch (Throwable t) {
            L.e("ios: menu lebar/posisi", t);
        }

        if (!sMenuLogged) {
            sMenuLogged = true;
            L.i("ios: menu long press dirapihin (" + ok + "/5 langkah OK)");
        }
    }

    /** Lebar yang dibutuhin opsi terpanjang: padding + ikon + jarak + teks. */
    private static int menuContentWidth(ViewGroup menu, Context c) {
        Object opts = XposedHelpers.getObjectField(menu, "mOptionLayout");
        if (!(opts instanceof ViewGroup)) return 0;
        ViewGroup og = (ViewGroup) opts;
        float maxText = 0f;
        for (int i = 0; i < og.getChildCount(); i++) {
            View row = og.getChildAt(i);
            if (!(row instanceof ViewGroup)) continue;
            ViewGroup rg = (ViewGroup) row;
            for (int j = 0; j < rg.getChildCount(); j++) {
                View ch = rg.getChildAt(j);
                if (ch instanceof TextView) {
                    TextView t = (TextView) ch;
                    maxText = Math.max(maxText, t.getPaint().measureText(String.valueOf(t.getText())));
                }
            }
        }
        if (maxText <= 0f) return 0;
        return Math.round(dp(c, 16) * 2 + dp(c, 22) + dp(c, 12) + maxText + dp(c, 24));
    }

    /** Tombol Clear all lama: nggak kelihatan & nggak bisa diklik, apa pun alpha-nya. */
    private static void ghost(View b) {
        b.setAlpha(0f);
        b.setClickable(false);
        b.setEnabled(false);
        if (b instanceof TextView) ((TextView) b).setTextColor(Color.TRANSPARENT);
        b.setBackground(null);
    }

    private static boolean hideOldClear(Context c) {
        return on(c) && gi(c, KEY_OLDCLEAR, 0) == 0 && gi(c, KEY_CLEAR, 1) != 0;
    }

    private static String appName(Context c, Object taskView) {
        Object task = XposedHelpers.callMethod(taskView, "getTask");
        if (task == null) return "";
        String pkg = null;
        try {
            Object key = XposedHelpers.getObjectField(task, "key");
            Object cn = key != null ? XposedHelpers.callMethod(key, "getComponent") : null;
            if (cn instanceof ComponentName) pkg = ((ComponentName) cn).getPackageName();
        } catch (Throwable ignored) {
        }
        if (pkg != null) {
            String cached = sLabels.get(pkg);
            if (cached != null) return cached;
            try {
                PackageManager pm = c.getPackageManager();
                String name = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
                sLabels.put(pkg, name);
                return name;
            } catch (Throwable ignored) {
            }
        }
        Object td = XposedHelpers.getObjectField(task, "titleDescription");
        return td instanceof String ? (String) td : "";
    }

    /** Dipanggil StackingRecents: 1 = kartu fokus (nama tampil), 0 = kartu samping (nama hilang). */
    static void setLabelFocus(Object tv, float f) {
        if (label(tv) == null) return;
        XposedHelpers.setAdditionalInstanceField(tv, F_LABEL_FOCUS, clamp(f));
        applyLabelAlpha(tv);
    }

    private static void applyLabelAlpha(Object tv) {
        TextView label = label(tv);
        if (label == null) return;
        Object b = XposedHelpers.getAdditionalInstanceField(tv, F_LABEL_BASE);
        Object f = XposedHelpers.getAdditionalInstanceField(tv, F_LABEL_FOCUS);
        float a = (b instanceof Float ? (Float) b : 1f) * (f instanceof Float ? (Float) f : 1f);
        if (label.getAlpha() != a) label.setAlpha(a);
    }

    private static TextView label(Object tv) {
        Object l = XposedHelpers.getAdditionalInstanceField(tv, F_LABEL);
        return l instanceof TextView ? (TextView) l : null;
    }

    // ---------------------------------------------------------------- util

    private static boolean on(Context c) {
        return gi(c, KEY_ON, 1) != 0;
    }

    private static int gi(Context c, String k, int def) {
        return Settings.Global.getInt(c.getContentResolver(), k, def);
    }

    private static float gf(Context c, String k, float def) {
        return Settings.Global.getFloat(c.getContentResolver(), k, def);
    }

    private static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    private static float clamp(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
