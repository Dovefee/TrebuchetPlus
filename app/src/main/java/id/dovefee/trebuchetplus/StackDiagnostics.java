package id.dovefee.trebuchetplus;

import android.content.ContentResolver;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Opt-in, bounded diagnostics for visible recents-card transforms. */
final class StackDiagnostics {
    static final String KEY_ENABLED = "trebuchetplus_stack_diag";

    private static final long MAX_CAPTURE_MS = 12_000L;
    private static final long SETTING_POLL_MS = 250L;
    private static final int BUFFER_SIZE = 720;
    private static final String OFFSET_FIELD = "tp_stack_offset";
    private static final String DEPTH_FIELD = "tp_stack_z";

    private static final WeakHashMap<View, CardIdentity> IDENTITIES = new WeakHashMap<>();
    private static final WeakHashMap<View, CardSample> SAMPLES = new WeakHashMap<>();
    private static final WeakHashMap<ViewGroup, CaptureListener> LISTENERS = new WeakHashMap<>();

    private static Field sTaskOffsetField;
    private static Field sFillDismissGapField;
    private static Method sGetTaskMethod;
    private static Method sGetRunningTaskViewMethod;
    private static volatile boolean sCaptureActive;
    private static long sLastEnableCheck;
    private static boolean sEnabled;
    private static int sOffsetCalls;
    private static int sGapCalls;
    private static long sLastCallerCaptureUptime;
    private static boolean sFieldsReady;
    private static boolean sErrorLogged;

    private StackDiagnostics() {}

    static void install(ClassLoader classLoader, Class<?> taskViewClass) {
        resolveNativeMembers(taskViewClass);
        hookNativeWriters(classLoader, taskViewClass);
    }

    static void ensureCapture(ViewGroup recents) {
        long now = SystemClock.uptimeMillis();
        if (sLastEnableCheck == 0L || now - sLastEnableCheck >= SETTING_POLL_MS) {
            sLastEnableCheck = now;
            sEnabled = Settings.Global.getInt(
                    recents.getContext().getContentResolver(), KEY_ENABLED, 0) != 0;
        }
        if (!sEnabled) {
            CaptureListener old = LISTENERS.remove(recents);
            if (old != null) old.detach();
            return;
        }
        CaptureListener listener = LISTENERS.get(recents);
        if (listener == null) {
            listener = new CaptureListener(recents);
            LISTENERS.put(recents, listener);
        }
        listener.ensureInstalled();
    }

    static void onDetached(View view) {
        if (!(view instanceof ViewGroup)) return;
        CaptureListener listener = LISTENERS.remove((ViewGroup) view);
        if (listener != null) listener.detach();
    }

    static void onTransformReset(View card) {
        if (!isCapturing()) return;
        markWrite(card, "resetViewTransforms");
    }

    static void onCustomTransform(View card, String source) {
        if (!isCapturing()) return;
        markWrite(card, source);
    }

    static void updateCard(View card, int childIndex, float progress, float weight,
                           float pull, float virtualDistance, float expectedX,
                           float expectedScaleX, float expectedScaleY) {
        if (!isCapturing()) return;
        CardSample sample = sampleFor(card);
        sample.childIndex = childIndex;
        sample.progress = progress;
        sample.weight = weight;
        sample.pull = pull;
        sample.virtualDistance = virtualDistance;
        sample.expectedX = expectedX;
        sample.expectedScaleX = expectedScaleX;
        sample.expectedScaleY = expectedScaleY;
    }

    private static boolean isCapturing() {
        return sCaptureActive;
    }

    private static void resolveNativeMembers(Class<?> taskViewClass) {
        try {
            sTaskOffsetField = findField(taskViewClass, "mTaskOffsetTranslationX");
            sFillDismissGapField = findField(taskViewClass, "mFillDismissGapTranslationX");
            sGetTaskMethod = findMethod(taskViewClass, "getTask");
            Class<?> recentsClass = Hooks.cls(taskViewClass.getClassLoader(),
                    StackingRecents.RV);
            if (recentsClass != null) {
                sGetRunningTaskViewMethod = findMethod(recentsClass, "getRunningTaskView");
            }
        } catch (Throwable t) {
            logErrorOnce("stackdiag: native member lookup failed", t);
        } finally {
            sFieldsReady = true;
        }
    }

    private static Field findField(Class<?> owner, String name) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> owner, String name) {
        for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (name.equals(method.getName()) && method.getParameterTypes().length == 0) {
                    method.setAccessible(true);
                    return method;
                }
            }
        }
        return null;
    }

    private static void hookNativeWriters(ClassLoader classLoader, Class<?> taskViewClass) {
        for (Method method : taskViewClass.getDeclaredMethods()) {
            String name = method.getName();
            if (!"applyTranslationX".equals(name)
                    && !"setTaskOffsetTranslationX".equals(name)
                    && !"setFillDismissGapTranslationX".equals(name)) continue;
            Object[] args = new Object[method.getParameterTypes().length + 1];
            System.arraycopy(method.getParameterTypes(), 0, args, 0,
                    method.getParameterTypes().length);
            args[args.length - 1] = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    recordNativeWrite((View) param.thisObject, name);
                }
            };
            Hooks.hook(classLoader, StackingRecents.TV, name, args);
        }
    }

    private static void recordNativeWrite(View card, String source) {
        if (!isCapturing()) return;
        if ("setTaskOffsetTranslationX".equals(source)) sOffsetCalls++;
        if ("setFillDismissGapTranslationX".equals(source)) sGapCalls++;
        markWrite(card, source);
        if ("applyTranslationX".equals(source)) captureCallerIfOffsetDiffers(card);
    }

    private static void captureCallerIfOffsetDiffers(View card) {
        Object value = XposedHelpers.getAdditionalInstanceField(card, OFFSET_FIELD);
        if (!(value instanceof Float)
                || Math.abs(card.getTranslationX() - (Float) value) <= 1f) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastCallerCaptureUptime < 500L) return;
        sLastCallerCaptureUptime = now;
        StackTraceElement[] frames = Thread.currentThread().getStackTrace();
        for (StackTraceElement frame : frames) {
            String className = frame.getClassName();
            if (className.startsWith("java.") || className.startsWith("de.robv.android.xposed.")
                    || className.equals(StackDiagnostics.class.getName())) continue;
            sampleFor(card).lastCaller = className + "#" + frame.getMethodName();
            return;
        }
    }

    private static void markWrite(View card, String source) {
        CardSample sample = sampleFor(card);
        sample.lastWrite = source;
        sample.lastWriteTranslation = card.getTranslationX();
    }

    private static CardSample sampleFor(View card) {
        CardSample sample = SAMPLES.get(card);
        if (sample == null) {
            sample = new CardSample();
            SAMPLES.put(card, sample);
        }
        return sample;
    }

    private static String taskIdentity(View card) {
        if (!sFieldsReady || sGetTaskMethod == null) return "?";
        Object task;
        try {
            task = sGetTaskMethod.invoke(card);
        } catch (Throwable ignored) {
            return "?";
        }
        CardIdentity cached = IDENTITIES.get(card);
        if (cached != null && cached.task == task) return cached.identity;
        String identity = "?";
        try {
            if (task != null) {
                Object key = XposedHelpers.getObjectField(task, "key");
                Object id = key != null ? XposedHelpers.getObjectField(key, "id") : null;
                Object component = key != null
                        ? XposedHelpers.callMethod(key, "getComponent") : null;
                identity = String.valueOf(id) + ":"
                        + (component != null ? component.toString() : "?");
            }
        } catch (Throwable ignored) {
        }
        IDENTITIES.put(card, new CardIdentity(task, identity));
        return identity;
    }

    private static Object fieldValue(Field field, View card) {
        if (field == null) return null;
        try {
            return field.get(card);
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    private static void logErrorOnce(String message, Throwable t) {
        if (sErrorLogged) return;
        sErrorLogged = true;
        L.e(message, t);
    }

    private static final class CaptureListener implements ViewTreeObserver.OnPreDrawListener {
        final ViewGroup recents;
        final String[] buffer = new String[BUFFER_SIZE];
        ViewTreeObserver observer;
        int next;
        int count;
        long startUptime;
        long lastSettingCheck;
        long frameId;
        boolean capturing;
        boolean installed;
        boolean exhausted;

        CaptureListener(ViewGroup recents) {
            this.recents = recents;
        }

        void ensureInstalled() {
            long now = SystemClock.uptimeMillis();
            if (lastSettingCheck == 0L || now - lastSettingCheck >= SETTING_POLL_MS) {
                lastSettingCheck = now;
                boolean enabled = Settings.Global.getInt(
                        recents.getContext().getContentResolver(), KEY_ENABLED, 0) != 0;
                if (!enabled) {
                    exhausted = false;
                    if (installed) removeListener();
                    finish("disabled");
                    return;
                }
            }
            if (exhausted) return;
            if (installed || !recents.isAttachedToWindow()) return;
            observer = recents.getViewTreeObserver();
            if (!observer.isAlive()) return;
            observer.addOnPreDrawListener(this);
            installed = true;
            start(now);
        }

        void detach() {
            if (observer != null && observer.isAlive() && installed) {
                observer.removeOnPreDrawListener(this);
            }
            installed = false;
            observer = null;
            finish("detached");
        }

        @Override
        public boolean onPreDraw() {
            long now = SystemClock.uptimeMillis();
            if (now - lastSettingCheck >= SETTING_POLL_MS) {
                lastSettingCheck = now;
                ContentResolver resolver = recents.getContext().getContentResolver();
                boolean enabled = Settings.Global.getInt(resolver, KEY_ENABLED, 0) != 0;
                sEnabled = enabled;
                if (enabled && !capturing) start(now);
                else if (!enabled && capturing) {
                    finish("disabled");
                    exhausted = false;
                    removeListener();
                    return true;
                }
            }
            if (!capturing) return true;
            if (now - startUptime >= MAX_CAPTURE_MS) {
                finish("duration-limit");
                exhausted = true;
                removeListener();
                return true;
            }
            captureFrame(now);
            return true;
        }

        private void start(long now) {
            capturing = true;
            sCaptureActive = true;
            startUptime = now;
            next = 0;
            count = 0;
            frameId = 0;
            sOffsetCalls = 0;
            sGapCalls = 0;
            L.i("stackdiag v" + BuildConfig.VERSION_NAME + " capture-start duration="
                    + (MAX_CAPTURE_MS / 1000) + "s");
        }

        private void captureFrame(long now) {
            StringBuilder line = new StringBuilder(512);
            line.append("stackdiag frame=").append(++frameId)
                    .append(" tNanos=").append(System.nanoTime())
                    .append(" elapsedMs=").append(now - startUptime)
                    .append(" gestureWrites=").append(sOffsetCalls).append(',')
                    .append(sGapCalls)
                    .append(" scroll=").append(recents.getScrollX()).append(',')
                    .append(recents.getScrollY());
            sOffsetCalls = 0;
            sGapCalls = 0;

            View running = null;
            if (sGetRunningTaskViewMethod != null) {
                try {
                    Object value = sGetRunningTaskViewMethod.invoke(recents);
                    if (value instanceof View) running = (View) value;
                } catch (Throwable ignored) {
                }
            }
            String runningId = running != null ? taskIdentity(running) : "?";
            line.append(" running=").append(runningId);
            if (running != null) {
                line.append("{a=").append(round(running.getAlpha()))
                        .append(",ty=").append(round(running.getTranslationY()))
                        .append(",vis=").append(running.getVisibility()).append('}');
            }

            int childIndex = 0;
            for (int i = 0; i < recents.getChildCount(); i++) {
                View card = recents.getChildAt(i);
                if (card == null || !StackingRecents.isTaskView(card)) continue;
                CardSample sample = sampleFor(card);
                float custom = floatField(card, OFFSET_FIELD);
                float actualX = card.getLeft() + card.getTranslationX();
                float expectedX = sample.expectedX;
                boolean unexpected = Math.abs(actualX - expectedX) > 1f
                        || Math.abs(card.getScaleX() - sample.expectedScaleX) > 0.01f
                        || Math.abs(card.getScaleY() - sample.expectedScaleY) > 0.01f;
                int zRank = 0;
                for (int j = 0; j < recents.getChildCount(); j++) {
                    View other = recents.getChildAt(j);
                    if (other != null && StackingRecents.isTaskView(other)
                            && (other.getZ() > card.getZ()
                            || (other.getZ() == card.getZ()
                            && recents.indexOfChild(other) < recents.indexOfChild(card)))) {
                        zRank++;
                    }
                }
                line.append(" | c").append(childIndex++)
                        .append("[").append(taskIdentity(card)).append('#')
                        .append(sample.childIndex)
                        .append(running == card ? ",RUN" : "")
                        .append(" zRank=").append(zRank)
                        .append(" p=").append(round(sample.progress))
                        .append(" w=").append(round(sample.weight))
                        .append(" pull=").append(round(sample.pull))
                        .append(" vd=").append(round(sample.virtualDistance))
                        .append(" tx=").append(round(card.getTranslationX()))
                        .append(" native=").append(value(fieldValue(sTaskOffsetField, card)))
                        .append('+').append(value(fieldValue(sFillDismissGapField, card)))
                        .append(" custom=").append(round(custom))
                        .append(" x=").append(round(actualX))
                        .append("/exp=").append(round(expectedX))
                        .append(" sx=").append(round(card.getScaleX()))
                        .append("/exp=").append(round(sample.expectedScaleX))
                        .append(" sy=").append(round(card.getScaleY()))
                        .append("/exp=").append(round(sample.expectedScaleY))
                        .append(" tz=").append(round(card.getTranslationZ()))
                        .append(" elev=").append(round(card.getElevation()))
                        .append(" z=").append(round(card.getZ()))
                        .append(" a=").append(round(card.getAlpha()))
                        .append(" vis=").append(card.getVisibility())
                        .append(unexpected ? " UNEXPECTED" : "")
                        .append(" write=").append(sample.lastWrite)
                        .append(" caller=").append(sample.lastCaller)
                        .append('@').append(round(sample.lastWriteTranslation)).append(']');
            }
            buffer[next] = line.toString();
            next = (next + 1) % BUFFER_SIZE;
            count = Math.min(BUFFER_SIZE, count + 1);
        }

        private void finish(String reason) {
            if (!capturing) return;
            capturing = false;
            sCaptureActive = false;
            int first = (next - count + BUFFER_SIZE) % BUFFER_SIZE;
            String[] records = new String[count];
            for (int i = 0; i < count; i++) {
                records[i] = buffer[(first + i) % BUFFER_SIZE];
            }
            int frameCount = count;
            next = 0;
            count = 0;
            Thread logger = new Thread(() -> {
                for (String line : records) {
                    if (line != null) L.i(line);
                }
                L.i("stackdiag capture-end reason=" + reason + " frames=" + frameCount);
            }, "TrebuchetPlus-StackDiag");
            logger.start();
        }

        private void removeListener() {
            if (observer != null && observer.isAlive() && installed) {
                observer.removeOnPreDrawListener(this);
            }
            installed = false;
            observer = null;
        }

        private float floatField(View card, String name) {
            Object value = XposedHelpers.getAdditionalInstanceField(card, name);
            return value instanceof Float ? (Float) value : 0f;
        }

        private String value(Object value) {
            return value instanceof Number ? round(((Number) value).floatValue()) : "?";
        }
    }

    private static String round(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) return String.valueOf(value);
        return String.valueOf(Math.round(value * 100f) / 100f);
    }

    private static final class CardIdentity {
        final Object task;
        final String identity;

        CardIdentity(Object task, String identity) {
            this.task = task;
            this.identity = identity;
        }
    }

    private static final class CardSample {
        int childIndex = -1;
        float progress;
        float weight;
        float pull;
        float virtualDistance;
        float expectedX;
        float expectedScaleX = 1f;
        float expectedScaleY = 1f;
        float lastWriteTranslation;
        String lastWrite = "none";
        String lastCaller = "?";
    }
}
