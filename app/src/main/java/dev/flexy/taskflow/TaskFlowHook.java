package dev.flexy.taskflow;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public final class TaskFlowHook {
    private static final String CLS_TASK_VIEW =
            "com.honeyspace.ui.honeypots.tasklist.presentation.TaskView";
    private static final String CLS_DESK_TASK_VIEW =
            "com.honeyspace.ui.honeypots.tasklist.presentation.DeskTaskView";
    private static final String CLS_RECYCLER_VIEW =
            "androidx.recyclerview.widget.RecyclerView";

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
        float normSpan = Math.max(1f, rvW * 0.62f);
        float density = rv.getResources().getDisplayMetrics().density;
        float cameraDist = 13500f * density;
        float intensity = cfg.intensity / 100f;
        float minScale = cfg.sideScale / 100f;
        float minAlpha = cfg.sideAlpha / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;
            if (!taskViewCls.isInstance(child) && (deskTaskCls == null || !deskTaskCls.isInstance(child))) {
                continue;
            }

            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();
            if (cw <= 0 || ch <= 0) continue;

            // Use layout center + Samsung's horizontal stack translation so it works on Stack, Tilt, List, Grid!
            float childCenter = (child.getLeft() + child.getRight()) * 0.5f + child.getTranslationX();
            float p = (childCenter - centerRv) / normSpan; // 0 = centered card, <0 = left, >0 = right
            float clampedP = Math.max(-1.6f, Math.min(1.6f, p));
            float absP = Math.min(1f, Math.abs(p));

            // Preserve Samsung's own translationX (used by StackLayoutManager) and swipe-to-dismiss translationY
            // Only adjust visual 3D rotation, pivot, scale, alpha, and subtle curve Y when not being swiped away
            boolean beingDismissed = Math.abs(child.getTranslationY()) > ch * 0.14f;
            if (beingDismissed) {
                continue;
            }

            child.setCameraDistance(cameraDist);
            child.setPivotX(cw * 0.5f);
            child.setPivotY(ch * 0.5f);

            float targetScale = 1f - ((1f - minScale) * absP);
            float targetAlpha = 1f - ((1f - minAlpha) * absP);
            float rot = 0f;
            float rotX = 0f;
            float rotY = 0f;
            float curveY = 0f;
            float sx = targetScale;
            float sy = targetScale;

            switch (cfg.style) {
                case Settings.STYLE_COVERFLOW: {
                    rotY = -clampedP * 34f * intensity;
                    rotY = Math.max(-68f, Math.min(68f, rotY));
                    break;
                }
                case Settings.STYLE_WHEEL: {
                    child.setPivotY(ch * 1.45f);
                    rot = clampedP * 18f * intensity;
                    curveY = absP * absP * rvH * 0.055f * intensity;
                    break;
                }
                case Settings.STYLE_DEPTH_FAN: {
                    rot = clampedP * 10f * intensity;
                    rotY = -clampedP * 18f * intensity;
                    float extra = 1f - (0.08f * intensity * absP);
                    sx *= extra;
                    sy *= extra;
                    break;
                }
                case Settings.STYLE_CUBE_3D: {
                    child.setPivotX(clampedP < 0f ? cw : 0f);
                    rotY = clampedP * 48f * intensity;
                    rotY = Math.max(-80f, Math.min(80f, rotY));
                    break;
                }
                case Settings.STYLE_ARCH: {
                    child.setPivotY(-ch * 0.35f);
                    rot = -clampedP * 16f * intensity;
                    curveY = -absP * absP * rvH * 0.045f * intensity;
                    break;
                }
                case Settings.STYLE_TILT_PERSPECTIVE: {
                    rotY = -clampedP * 24f * intensity;
                    rotX = absP * 12f * intensity;
                    break;
                }
                case Settings.STYLE_ZOOM_FOCUS: {
                    float focusScale = Math.max(0.60f, 1f - ((1f - minScale) * 1.35f * intensity * absP));
                    sx = focusScale;
                    sy = focusScale;
                    break;
                }
                case Settings.STYLE_WAVE: {
                    curveY = (float) Math.sin(clampedP * Math.PI) * rvH * 0.055f * intensity;
                    rotY = clampedP * 16f * intensity;
                    break;
                }
                case Settings.STYLE_FLIP_3D: {
                    rotY = -clampedP * 62f * intensity;
                    rotY = Math.max(-82f, Math.min(82f, rotY));
                    break;
                }
                case Settings.STYLE_ACCORDION:
                default: {
                    child.setPivotX(clampedP < 0f ? cw : 0f);
                    sx = Math.max(0.45f, 1f - (0.35f * intensity * absP));
                    rotY = -clampedP * 14f * intensity;
                    break;
                }
            }

            child.setRotation(rot);
            child.setRotationX(rotX);
            child.setRotationY(rotY);
            child.setScaleX(Math.max(0.45f, sx));
            child.setScaleY(Math.max(0.45f, sy));
            child.setTranslationY(curveY);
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
        if (child.getAlpha() != 1f) child.setAlpha(1f);
    }
}
