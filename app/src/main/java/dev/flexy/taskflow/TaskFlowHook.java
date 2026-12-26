package dev.flexy.taskflow;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.WeakHashMap;

public final class TaskFlowHook {
    private static final String CLS_TASK_VIEW =
            "com.honeyspace.ui.honeypots.tasklist.presentation.TaskView";
    private static final String CLS_DESK_TASK_VIEW =
            "com.honeyspace.ui.honeypots.tasklist.presentation.DeskTaskView";
    private static final String CLS_RECYCLER_VIEW =
            "androidx.recyclerview.widget.RecyclerView";

    // Tracks only the curve translationY applied by TaskFlow so we never fight Samsung's swipe-to-dismiss
    private static final WeakHashMap<View, Float> APPLIED_CURVE_Y = new WeakHashMap<>();

    public static void install(ClassLoader cl) {
        final Class<?> taskViewCls = XposedHelpers.findClassIfExists(CLS_TASK_VIEW, cl);
        final Class<?> deskTaskCls = XposedHelpers.findClassIfExists(CLS_DESK_TASK_VIEW, cl);
        final Class<?> rvCls = XposedHelpers.findClassIfExists(CLS_RECYCLER_VIEW, cl);
        if (taskViewCls == null || rvCls == null) {
            XposedBridge.log("TaskFlow: TaskView or RecyclerView not found");
            return;
        }

        try {
            XposedHelpers.findAndHookMethod(ViewGroup.class, "dispatchDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (!rvCls.isInstance(param.thisObject)) return;
                        ViewGroup rv = (ViewGroup) param.thisObject;
                        if (rv.getVisibility() != View.VISIBLE || !rv.isLaidOut()) return;
                        // Do not interfere during recents entry/exit alpha transitions
                        if (rv.getAlpha() < 0.98f) return;

                        int count = rv.getChildCount();
                        if (count <= 0) return;

                        boolean hasTasks = false;
                        for (int i = 0; i < count; i++) {
                            View c = rv.getChildAt(i);
                            if (c != null && (taskViewCls.isInstance(c) || (deskTaskCls != null && deskTaskCls.isInstance(c)))) {
                                hasTasks = true;
                                break;
                            }
                        }
                        if (!hasTasks) return;

                        applyTaskTransforms(rv, taskViewCls, deskTaskCls);
                    } catch (Throwable t) {
                        XposedBridge.log("TaskFlow: dispatchDraw err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("TaskFlow: hook dispatchDraw failed: " + t);
        }
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    private static void applyTaskTransforms(ViewGroup rv, Class<?> taskViewCls, Class<?> deskTaskCls) {
        Settings cfg = RemoteSettings.get(rv.getContext());
        int count = rv.getChildCount();
        int rvW = rv.getMeasuredWidth();
        int rvH = rv.getMeasuredHeight();
        if (rvW <= 0 || rvH <= 0) return;

        if (!cfg.enabled) {
            for (int i = 0; i < count; i++) {
                View c = rv.getChildAt(i);
                if (c != null && (taskViewCls.isInstance(c) || (deskTaskCls != null && deskTaskCls.isInstance(c)))) {
                    resetCard(c);
                }
            }
            return;
        }

        float centerRv = rvW * 0.5f;
        float normSpan = Math.max(1f, rvW * 0.65f);
        float density = rv.getResources().getDisplayMetrics().density;
        float cameraDist = 14000f * density;
        float intensity = cfg.intensity / 100f;
        float minScale = cfg.sideScale / 100f;
        float minAlpha = cfg.sideAlpha / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;
            if (!taskViewCls.isInstance(child) && (deskTaskCls == null || !deskTaskCls.isInstance(child))) {
                continue;
            }
            if (child.getVisibility() != View.VISIBLE) continue;
            // Skip cards currently hidden or in Samsung's entry/exit fade
            if (child.getAlpha() < 0.05f) continue;

            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();
            if (cw <= 0f || ch <= 0f) continue;

            // Detect Samsung swipe-to-dismiss: compare current translationY against our last applied curveY
            Float lastCurve = APPLIED_CURVE_Y.get(child);
            float expectedY = lastCurve != null ? lastCurve : 0f;
            float curY = child.getTranslationY();
            boolean externalYMotion = Math.abs(curY - expectedY) > ch * 0.03f;
            boolean beingDismissed = externalYMotion || Math.abs(curY) > ch * 0.14f;
            if (beingDismissed) {
                APPLIED_CURVE_Y.remove(child);
                continue;
            }

            // Pure layout center (never feed translationX back in — avoids feedback jitter with StackLayoutManager)
            float childCenter = (child.getLeft() + child.getRight()) * 0.5f;
            float p = (childCenter - centerRv) / normSpan; // 0 = centered card, <0 = left, >0 = right
            float absRawP = Math.abs(p);

            // Centered card deadzone: cleanly reset without any twitch or flicker
            if (absRawP < 0.02f) {
                resetCard(child);
                continue;
            }

            float clampedP = Math.max(-1.5f, Math.min(1.5f, p));
            float absP = Math.min(1f, absRawP);
            // Smooth C1 ramp from 0 at absP<=0.02 to 1 at absP>=0.25 so crossing center never flickers
            float weight = smoothstep(0.02f, 0.25f, absP);
            float gentleP = absP * weight; // strictly monotonic, zero-slope at center

            child.setCameraDistance(cameraDist);
            float pivotX = cw * 0.5f;
            float pivotY = ch * 0.5f;

            // Gentle, monotonic scale & alpha
            float targetScale = 1f - ((1f - minScale) * gentleP);
            float targetAlpha = 1f - ((1f - minAlpha) * gentleP);
            float rot = 0f;
            float rotX = 0f;
            float rotY = 0f;
            float curveY = 0f;
            float sx = targetScale;
            float sy = targetScale;

            switch (cfg.style) {
                case Settings.STYLE_COVERFLOW: {
                    rotY = -clampedP * 32f * intensity * weight;
                    rotY = Math.max(-64f, Math.min(64f, rotY));
                    break;
                }
                case Settings.STYLE_WHEEL: {
                    pivotY = ch * 1.45f;
                    rot = clampedP * 17f * intensity * weight;
                    curveY = gentleP * absP * rvH * 0.052f * intensity;
                    break;
                }
                case Settings.STYLE_DEPTH_FAN: {
                    rot = clampedP * 10f * intensity * weight;
                    rotY = -clampedP * 18f * intensity * weight;
                    float extra = 1f - (0.07f * intensity * gentleP);
                    sx *= extra;
                    sy *= extra;
                    break;
                }
                case Settings.STYLE_CUBE_3D: {
                    pivotX = clampedP < 0f ? cw : 0f;
                    rotY = clampedP * 44f * intensity * weight;
                    rotY = Math.max(-74f, Math.min(74f, rotY));
                    break;
                }
                case Settings.STYLE_ARCH: {
                    pivotY = -ch * 0.35f;
                    rot = -clampedP * 15f * intensity * weight;
                    curveY = -gentleP * absP * rvH * 0.042f * intensity;
                    break;
                }
                case Settings.STYLE_TILT_PERSPECTIVE: {
                    rotY = -clampedP * 22f * intensity * weight;
                    rotX = gentleP * 11f * intensity;
                    break;
                }
                case Settings.STYLE_ZOOM_FOCUS: {
                    float focusScale = Math.max(0.65f, 1f - ((1f - minScale) * 1.25f * intensity * gentleP));
                    sx = focusScale;
                    sy = focusScale;
                    break;
                }
                case Settings.STYLE_WAVE: {
                    curveY = (float) Math.sin(clampedP * Math.PI) * rvH * 0.050f * intensity * weight;
                    rotY = clampedP * 15f * intensity * weight;
                    break;
                }
                case Settings.STYLE_FLIP_3D: {
                    rotY = -clampedP * 56f * intensity * weight;
                    rotY = Math.max(-76f, Math.min(76f, rotY));
                    break;
                }
                case Settings.STYLE_ACCORDION:
                default: {
                    pivotX = clampedP < 0f ? cw : 0f;
                    sx = Math.max(0.55f, 1f - (0.30f * intensity * gentleP));
                    rotY = -clampedP * 14f * intensity * weight;
                    break;
                }
            }

            // Cap curveY so our vertical curve can never trigger swipe-to-dismiss heuristics
            float maxCurve = ch * 0.09f;
            curveY = Math.max(-maxCurve, Math.min(maxCurve, curveY));

            child.setPivotX(pivotX);
            child.setPivotY(pivotY);
            child.setRotation(rot);
            child.setRotationX(rotX);
            child.setRotationY(rotY);
            child.setScaleX(Math.max(0.55f, Math.min(1f, sx)));
            child.setScaleY(Math.max(0.55f, Math.min(1f, sy)));
            // Never touch translationX — Samsung's StackLayoutManager owns it
            child.setTranslationY(curveY);
            if (Math.abs(curveY) > 0.01f) {
                APPLIED_CURVE_Y.put(child, curveY);
            } else {
                APPLIED_CURVE_Y.remove(child);
            }
            child.setAlpha(Math.max(0.20f, Math.min(1f, targetAlpha)));
        }
    }

    private static void resetCard(View child) {
        float cx = child.getMeasuredWidth() * 0.5f;
        float cy = child.getMeasuredHeight() * 0.5f;
        if (cx > 0f && child.getPivotX() != cx) child.setPivotX(cx);
        if (cy > 0f && child.getPivotY() != cy) child.setPivotY(cy);
        if (child.getRotation() != 0f) child.setRotation(0f);
        if (child.getRotationX() != 0f) child.setRotationX(0f);
        if (child.getRotationY() != 0f) child.setRotationY(0f);
        if (child.getScaleX() != 1f) child.setScaleX(1f);
        if (child.getScaleY() != 1f) child.setScaleY(1f);
        if (child.getTranslationY() != 0f) child.setTranslationY(0f);
        APPLIED_CURVE_Y.remove(child);
        if (child.getAlpha() != 1f) child.setAlpha(1f);
    }
}
