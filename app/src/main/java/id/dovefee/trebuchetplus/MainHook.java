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
            // Fitur nanti dipasang di sini, masing-masing pakai toggle + try/catch sendiri.
        } catch (Throwable t) {
            // Jangan pernah bikin launcher crash gara-gara module
            L.e("init gagal", t);
        }
    }
}
