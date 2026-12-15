package id.dovefee.trebuchetplus;

import android.os.Build;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    static final String TARGET = "com.android.launcher3";
    private static boolean loaded;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!TARGET.equals(lpparam.packageName)) return;
        if (!TARGET.equals(lpparam.processName)) return; // cuma proses utama launcher
        if (loaded) return;
        loaded = true;

        L.i("v" + BuildConfig.VERSION_NAME + " loaded | SDK " + Build.VERSION.SDK_INT
                + " | apk " + (lpparam.appInfo != null ? lpparam.appInfo.sourceDir : "?"));
        try {
            HookProbe probe = new HookProbe(lpparam.classLoader);
            probe.runAll();
            probe.installPassiveHooks();
            // Tiap fitur dipasang terpisah: kalau satu gagal, yang lain tetap jalan.
            install("dt2s", () -> DoubleTapToSleep.install(lpparam.classLoader));
            install("stack", () -> StackingRecents.install(lpparam.classLoader));
            install("info", () -> RecentsInfo.install(lpparam.classLoader));
            install("ios", () -> IosRecents.install(lpparam.classLoader));
        } catch (Throwable t) {
            // Jangan pernah bikin launcher crash gara-gara module
            L.e("init gagal", t);
        }
    }

    private static void install(String name, Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            L.e("fitur " + name + " gagal dipasang", t);
        }
    }
}
