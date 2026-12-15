package id.dovefee.trebuchetplus;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Helper hook dengan log OK/MISS. Semua fitur WAJIB lewat sini, biar tiap hook
 * kelihatan statusnya di log dan kegagalan satu hook nggak bikin launcher crash.
 *
 * Catatan: findAndHookMethod cuma nyari method yang DIDEKLARASI di class itu
 * (bukan warisan). Contoh: computeScroll() dideklarasi di PagedView, bukan RecentsView.
 */
final class Hooks {

    private Hooks() {}

    static Class<?> cls(ClassLoader cl, String name) {
        return XposedHelpers.findClassIfExists(name, cl);
    }

    static boolean hasClass(ClassLoader cl, String name) {
        return cls(cl, name) != null;
    }

    /** params: tipe parameter (Class atau nama class String). */
    static boolean hasMethod(ClassLoader cl, String clsName, String method, Object... params) {
        Class<?> k = cls(cl, clsName);
        if (k == null) return false;
        try {
            return XposedHelpers.findMethodExactIfExists(k, method, params) != null;
        } catch (Throwable t) {
            return false; // tipe parameter nggak ke-resolve
        }
    }

    /**
     * Hook method + log "OK   Class#method(params)" / "MISS Class#method(params) (alasan)".
     * Argumen terakhir harus XC_MethodHook. Return null kalau MISS.
     */
    static XC_MethodHook.Unhook hook(ClassLoader cl, String clsName, String method, Object... paramsAndCallback) {
        String id = id(clsName, method, paramsAndCallback, paramsAndCallback.length - 1);
        Class<?> k = cls(cl, clsName);
        if (k == null) {
            L.i("MISS " + id + " (class nggak ada)");
            return null;
        }
        try {
            XC_MethodHook.Unhook u = XposedHelpers.findAndHookMethod(k, method, paramsAndCallback);
            L.i("OK   " + id);
            return u;
        } catch (Throwable t) {
            L.i("MISS " + id + " (" + t.getClass().getSimpleName() + ")");
            return null;
        }
    }

    /** Hook constructor + log OK/MISS. Argumen terakhir harus XC_MethodHook. */
    static XC_MethodHook.Unhook hookCtor(ClassLoader cl, String clsName, Object... paramsAndCallback) {
        String id = id(clsName, "<init>", paramsAndCallback, paramsAndCallback.length - 1);
        Class<?> k = cls(cl, clsName);
        if (k == null) {
            L.i("MISS " + id + " (class nggak ada)");
            return null;
        }
        try {
            XC_MethodHook.Unhook u = XposedHelpers.findAndHookConstructor(k, paramsAndCallback);
            L.i("OK   " + id);
            return u;
        } catch (Throwable t) {
            L.i("MISS " + id + " (" + t.getClass().getSimpleName() + ")");
            return null;
        }
    }

    static String id(String clsName, String method, Object[] params, int count) {
        StringBuilder sb = new StringBuilder(shortName(clsName)).append('#').append(method).append('(');
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            Object p = params[i];
            sb.append(p instanceof Class ? ((Class<?>) p).getSimpleName() : shortName(String.valueOf(p)));
        }
        return sb.append(')').toString();
    }

    static String shortName(String cls) {
        int i = cls.lastIndexOf('.');
        return i < 0 ? cls : cls.substring(i + 1);
    }
}
