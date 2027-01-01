package id.dovefee.trebuchetplus;

import android.content.ContentResolver;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * Positions recents task cards as a stack using the scroll position and
 * dismissal gesture state provided by Launcher3.
 */
final class StackingRecents {

    static final String KEY_ON = "trebuchetplus_stack";
    static final String KEY_SPACING = "trebuchetplus_stack_spacing";
    static final String KEY_TIGHT = "trebuchetplus_stack_tight";
    static final String KEY_MODE = "trebuchetplus_stack_mode";
    static final String KEY_PEEK = "trebuchetplus_ios_peek";

    static final float DEF_PEEK = 0.36f;
    static final float RIGHT_GAP = 0.875f;
    static final float DEF_SPACING = 4.7f;
    static final float DEF_TIGHT = 0.72f;

    static final String RV = "com.android.quickstep.views.RecentsView";
    static final String TV = "com.android.quickstep.views.TaskView";
    static final String OH = "com.android.launcher3.touch.PagedOrientationHandler";

    private static final String OFFSET_FIELD = "tp_stack_offset";
    private static final String DEPTH_FIELD = "tp_stack_z";

    private static Class<?> sTaskViewClass;
    private static Method sOrientationHandlerMethod;
    private static Method sPrimaryScrollMethod;
    private static Method sMeasuredSizeMethod;

    private static long sLastConfigRead;
    private static boolean sEnabled = true;
    private static int sMode = 1;
    private static float sSpacing = DEF_SPACING;
    private static float sTightness = DEF_TIGHT;
    private static float sPeek = DEF_PEEK;
    private static boolean sFirstLayoutLogged;
    private static boolean sErrorLogged;
    private static View sRunningTask;

    private StackingRecents() {}

    static void install(ClassLoader classLoader) {
        sTaskViewClass = Hooks.cls(classLoader, TV);
        Class<?> recentsClass = Hooks.cls(classLoader, RV);
        Class<?> orientationClass = Hooks.cls(classLoader, OH);
        if (sTaskViewClass == null || recentsClass == null || orientationClass == null) {
            L.i("MISS stack: class RecentsView/TaskView/PagedOrientationHandler nggak lengkap");
            return;
        }

        sOrientationHandlerMethod = findMethod(recentsClass, "getPagedOrientationHandler");
        sPrimaryScrollMethod = findMethod(orientationClass, "getPrimaryScroll", View.class);
        sMeasuredSizeMethod = findMethod(orientationClass, "getMeasuredSize", View.class);
        if (sOrientationHandlerMethod == null || sPrimaryScrollMethod == null || sMeasuredSizeMethod == null) {
            L.i("stack: dibatalin, method orientasi nggak lengkap");
            return;
        }

        StackDiagnostics.install(classLoader, sTaskViewClass);

        Hooks.hook(classLoader, RV, "updateCurveProperties", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                try {
                    updateCards((ViewGroup) param.thisObject);
                } catch (Throwable t) {
                    if (!sErrorLogged) {
                        sErrorLogged = true;
                        L.e("stack: error di updateCurveProperties (dilog sekali)", t);
                    }
                }
            }
        });

        Hooks.hook(classLoader, TV, "resetViewTransforms", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!sEnabled) return;
                View card = (View) param.thisObject;
                Object savedDepth = XposedHelpers.getAdditionalInstanceField(card, DEPTH_FIELD);
                Object savedOffset = XposedHelpers.getAdditionalInstanceField(card, OFFSET_FIELD);
                if (savedDepth instanceof Float) card.setTranslationZ((Float) savedDepth);
                if (savedOffset instanceof Float) card.setTranslationX((Float) savedOffset);
                StackDiagnostics.onTransformReset(card);
            }
        });

        Hooks.hook(classLoader, "android.view.View", "onDetachedFromWindow", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                StackDiagnostics.onDetached((View) param.thisObject);
            }
        });
    }

    private static Method findMethod(Class<?> owner, String name, Object... parameterTypes) {
        Method method = XposedHelpers.findMethodExactIfExists(owner, name, parameterTypes);
        L.i((method != null ? "OK   " : "MISS ")
                + Hooks.id(owner.getName(), name, parameterTypes, parameterTypes.length) + " (stack)");
        if (method != null) method.setAccessible(true);
        return method;
    }

    private static void refreshSettings(ContentResolver resolver) {
        long now = SystemClock.uptimeMillis();
        if (sLastConfigRead != 0 && now - sLastConfigRead < 1000) return;
        sLastConfigRead = now;

        boolean enabled = Settings.Global.getInt(resolver, KEY_ON, 1) != 0;
        float spacing = Settings.Global.getFloat(resolver, KEY_SPACING, DEF_SPACING);
        float tightness = Settings.Global.getFloat(resolver, KEY_TIGHT, DEF_TIGHT);
        int mode = Settings.Global.getInt(resolver, KEY_MODE, 1);
        float peek = Settings.Global.getFloat(resolver, KEY_PEEK, DEF_PEEK);
        if (peek < 0.1f || peek > 0.8f) peek = DEF_PEEK;

        if (enabled != sEnabled || spacing != sSpacing || tightness != sTightness
                || mode != sMode || peek != sPeek || !sFirstLayoutLogged) {
            L.i("stack: " + (enabled ? "ON" : "OFF") + " mode=" + (mode == 0 ? "v3" : "ios")
                    + " spacing=" + spacing + " tight=" + tightness + " peek=" + peek);
        }
        sEnabled = enabled;
        sSpacing = spacing;
        sTightness = tightness;
        sMode = mode;
        sPeek = peek;
    }

    private static void updateCards(ViewGroup recents) throws Exception {
        refreshSettings(recents.getContext().getContentResolver());
        StackDiagnostics.ensureCapture(recents);
        if (!sEnabled) {
            clearCardOffsets(recents);
            return;
        }

        Object orientation = sOrientationHandlerMethod.invoke(recents);
        if (orientation == null) return;
        int scroll = (Integer) sPrimaryScrollMethod.invoke(orientation, recents);
        int viewportSize = (Integer) sMeasuredSizeMethod.invoke(orientation, recents);
        if (viewportSize <= 0) return;

        List<View> cards = taskCards(recents);
        if (cards.isEmpty()) return;
        if (!sFirstLayoutLogged) {
            sFirstLayoutLogged = true;
            L.i("stack: jalan, kartu=" + cards.size() + " size=" + viewportSize);
        }

        float step = cardStep(cards, viewportSize);
        View runningTask = runningTask(recents);
        sRunningTask = runningTask;
        CardState[] states = measureCardStates(cards, runningTask, scroll + viewportSize / 2f);

        if (sMode == 0) {
            applyV3Layout(states, cards.size(), viewportSize, step, sSpacing, sTightness);
        } else {
            applyIosLayout(states, cards.size(), step, sPeek, runningTask);
        }
    }

    private static List<View> taskCards(ViewGroup recents) {
        List<View> cards = new ArrayList<>();
        for (int i = 0; i < recents.getChildCount(); i++) {
            View child = recents.getChildAt(i);
            if (child != null && sTaskViewClass.isInstance(child)) cards.add(child);
        }
        return cards;
    }

    private static float cardStep(List<View> cards, int viewportSize) {
        float step = viewportSize * 0.55f;
        if (cards.size() >= 2) {
            float measured = Math.abs(cards.get(1).getLeft() - cards.get(0).getLeft());
            if (measured > 10f) step = measured;
        }
        return step;
    }

    private static View runningTask(ViewGroup recents) {
        try {
            Object task = XposedHelpers.callMethod(recents, "getRunningTaskView");
            return task instanceof View ? (View) task : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static CardState[] measureCardStates(List<View> cards, View runningTask, float viewportCenter) {
        CardState[] states = new CardState[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            View card = cards.get(i);
            float distance = card.getLeft() + card.getWidth() / 2f - viewportCenter;
            float progress;
            float weight;

            if (card == runningTask && Math.abs(card.getTranslationY()) < 1f) {
                progress = 0f;
                weight = 1f;
            } else {
                float drag = dismissalCurve(clamp(
                        Math.abs(card.getTranslationY()) / Math.max(1f, card.getHeight() * 0.65f),
                        0f, 1f));
                float fade = card.getAlpha() < 0.98f && Math.abs(card.getTranslationY()) > 1f
                        ? dismissalCurve(clamp(1f - card.getAlpha(), 0f, 1f))
                        : 0f;
                progress = Math.max(drag, fade);
                weight = card.getVisibility() == View.VISIBLE && card.getAlpha() >= 0.05f
                        ? 1f - progress : 0f;
            }
            states[i] = new CardState(card, distance, progress, weight);
        }
        return states;
    }

    private static void applyV3Layout(CardState[] states, int cardCount, int viewportSize,
                                      float step, float spacing, float tightness) {
        for (int i = 0; i < cardCount; i++) {
            CardState current = states[i];
            View card = current.card;
            float distance = current.distance;
            IosRecents.setLabelFocus(card, 1f);

            if (shouldClearTransform(current)) {
                StackDiagnostics.updateCard(card, childIndex(card), current.progress,
                        current.weight, 0f, current.distance, card.getLeft(),
                        card.getScaleX(), card.getScaleY());
                rememberTransform(card, 0f, 0f);
                continue;
            }

            float offset;
            float measuredPull = 0f;
            float virtualDistance;
            float expectedScale;
            if (distance <= 0f) {
                float rank = 0f;
                float pull = 0f;
                for (int j = 0; j < cardCount; j++) {
                    CardState other = states[j];
                    if (j == i || other.distance <= distance) continue;
                    if (other.weight > 0.01f) {
                        float rankWeight = clamp((other.distance - 40f) / 80f, 0f, 1f);
                        if (rankWeight < 1f) rank += other.weight * (1f - rankWeight);
                    }
                    if (other.distance < 60f && other.progress > pull) pull = other.progress;
                }

                measuredPull = pull;
                virtualDistance = Math.min(0f, distance + pull * step);
                float absoluteDistance = Math.abs(virtualDistance);
                float peek = clamp(14f * spacing, viewportSize * 0.03f, viewportSize * 0.12f);
                float stackTarget = -rank * peek;
                float base = 55f * spacing;
                float exponent = 0.8f * tightness + 1.2f + rank * 0.05f;
                float hill = (float) (1.0 / (1.0 + Math.pow(absoluteDistance / base, exponent)));
                float target = Math.min(0f,
                        virtualDistance * hill + (1f - hill) * stackTarget);
                offset = target - distance;

                float progress = Math.min(1f, absoluteDistance / (viewportSize * 2.5f));
                float scale = 1f - progress * 0.2f;
                expectedScale = scale;
                card.setScaleX(scale);
                card.setScaleY(scale);
                if (current.weight > 0.98f && card != sRunningTask) {
                    card.setAlpha(1f - 0.2f * progress);
                }
                float depth = 100f - rank;
                saveDepth(card, depth);
            } else {
                float pull = 0f;
                for (int j = 0; j < cardCount; j++) {
                    CardState other = states[j];
                    if (j != i && other.distance < distance && other.distance >= -40f
                            && other.progress > pull) {
                        pull = other.progress;
                    }
                }

                measuredPull = pull;
                virtualDistance = Math.max(0f, distance - pull * step);
                float absoluteDistance = Math.abs(virtualDistance);
                float depth = i == cardCount - 1 ? 200f : 150f - i;
                saveDepth(card, depth);
                float rightPeek = clamp(35f * spacing, viewportSize * 0.08f, viewportSize * 0.25f);
                float decay = Math.min(1f, absoluteDistance / (viewportSize * 0.8f));
                float target = Math.max(0f, virtualDistance - rightPeek * decay);
                offset = target - distance;

                float progress = Math.min(1f, absoluteDistance / (viewportSize * 1.5f));
                float scale = 1f + 0.04f * progress;
                expectedScale = scale;
                card.setScaleX(scale);
                card.setScaleY(scale);
                if (current.weight > 0.98f && card != sRunningTask) {
                    card.setAlpha(1f - 0.02f * progress);
                }
            }
            StackDiagnostics.updateCard(card, childIndex(card), current.progress,
                    current.weight, measuredPull, virtualDistance, card.getLeft() + offset,
                    expectedScale, expectedScale);
            saveOffset(card, offset);
        }
    }

    private static void applyIosLayout(CardState[] states, int cardCount, float step,
                                       float peek, View runningTask) {
        for (int i = 0; i < cardCount; i++) {
            CardState current = states[i];
            View card = current.card;
            float distance = current.distance;
            if (shouldClearTransform(current)) {
                StackDiagnostics.updateCard(card, childIndex(card), current.progress,
                        current.weight, 0f, current.distance, card.getLeft(),
                        card.getScaleX(), card.getScaleY());
                rememberTransform(card, 0f, 0f);
                continue;
            }

            float width = card.getWidth();
            if (width <= 0f || step <= 0f) continue;

            float virtualDistance;
            float measuredPull;
            if (distance <= 0f) {
                float pull = 0f;
                for (int j = 0; j < cardCount; j++) {
                    CardState other = states[j];
                    if (j != i && other.distance > distance && other.distance < 60f
                            && other.progress > pull) {
                        pull = other.progress;
                    }
                }
                measuredPull = pull;
                virtualDistance = Math.min(0f, distance + pull * step);
            } else {
                float pull = 0f;
                for (int j = 0; j < cardCount; j++) {
                    CardState other = states[j];
                    if (j != i && other.distance < distance && other.distance >= -40f
                            && other.progress > pull) {
                        pull = other.progress;
                    }
                }
                measuredPull = pull;
                virtualDistance = Math.max(0f, distance - pull * step);
            }

            float position = virtualDistance / step;
            float target;
            float scale;
            if (position >= 0f) {
                target = position * RIGHT_GAP * width;
                scale = 1f;
            } else {
                float leftProgress = -position;
                target = -width * peek * (1f - (float) Math.exp(-1.1f * leftProgress));
                scale = 1f - 0.04f * Math.min(leftProgress, 4f);
            }
            float offset = target - distance;

            StackDiagnostics.updateCard(card, childIndex(card), current.progress,
                    current.weight, measuredPull, virtualDistance, card.getLeft() + offset,
                    scale, scale);
            card.setScaleX(scale);
            card.setScaleY(scale);
            if (current.weight > 0.98f && card != runningTask && card.getAlpha() != 1f) {
                card.setAlpha(1f);
            }
            float depth = 100f + 10f * clamp(position, -9f, 9f);
            saveTransform(card, offset, depth);
            IosRecents.setLabelFocus(card, 1f - Math.abs(position) * 2f);
        }
    }

    private static boolean shouldClearTransform(CardState state) {
        View card = state.card;
        return state.weight <= 0f
                && (card.getVisibility() != View.VISIBLE || card.getAlpha() < 0.01f);
    }

    private static void saveTransform(View card, float offset, float depth) {
        saveDepth(card, depth);
        saveOffset(card, offset);
    }

    private static void rememberTransform(View card, float offset, float depth) {
        XposedHelpers.setAdditionalInstanceField(card, DEPTH_FIELD, depth);
        XposedHelpers.setAdditionalInstanceField(card, OFFSET_FIELD, offset);
    }

    private static void saveOffset(View card, float offset) {
        XposedHelpers.setAdditionalInstanceField(card, OFFSET_FIELD, offset);
        card.setTranslationX(offset);
        StackDiagnostics.onCustomTransform(card, "stack.saveOffset");
    }

    private static void saveDepth(View card, float depth) {
        XposedHelpers.setAdditionalInstanceField(card, DEPTH_FIELD, depth);
        card.setTranslationZ(depth);
        StackDiagnostics.onCustomTransform(card, "stack.saveDepth");
    }

    private static int childIndex(View card) {
        return card.getParent() instanceof ViewGroup
                ? ((ViewGroup) card.getParent()).indexOfChild(card) : -1;
    }

    static boolean isTaskView(View card) {
        return sTaskViewClass != null && sTaskViewClass.isInstance(card);
    }

    private static void clearCardOffsets(ViewGroup recents) {
        for (int i = 0; i < recents.getChildCount(); i++) {
            View card = recents.getChildAt(i);
            if (card == null || !sTaskViewClass.isInstance(card)) continue;
            Object offset = XposedHelpers.getAdditionalInstanceField(card, OFFSET_FIELD);
            if (offset instanceof Float && (Float) offset != 0f) {
                card.setTranslationX(0f);
                card.setTranslationZ(0f);
            }
            XposedHelpers.removeAdditionalInstanceField(card, OFFSET_FIELD);
            XposedHelpers.removeAdditionalInstanceField(card, DEPTH_FIELD);
        }
    }

    private static float dismissalCurve(float value) {
        float bounded = clamp(value, 0f, 1f);
        return bounded * bounded * (2.5f - 1.5f * bounded);
    }

    private static float clamp(float value, float minimum, float maximum) {
        return value < minimum ? minimum : (value > maximum ? maximum : value);
    }

    private static final class CardState {
        final View card;
        final float distance;
        final float progress;
        final float weight;

        CardState(View card, float distance, float progress, float weight) {
            this.card = card;
            this.distance = distance;
            this.progress = progress;
            this.weight = weight;
        }
    }
}
