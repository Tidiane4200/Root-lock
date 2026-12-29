package dev.flexy.pageflow;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public final class PageFlowHook {
    private static final String CLS_FAST_RV =
            "com.honeyspace.ui.common.FastRecyclerView";
    private static final String CLS_WORKSPACE_RV =
            "com.honeyspace.ui.honeypots.workspace.presentation.WorkspaceFastRecyclerView";
    private static final String CLS_APPLIST_RV =
            "com.honeyspace.ui.honeypots.applist.presentation.ApplistFastRecyclerView";

    public static void install(ClassLoader cl) {
        Class<?> fastRvCls = XposedHelpers.findClassIfExists(CLS_FAST_RV, cl);
        if (fastRvCls == null) {
            XposedBridge.log("PageFlow: FastRecyclerView not found");
            return;
        }
        final Class<?> workspaceCls = XposedHelpers.findClassIfExists(CLS_WORKSPACE_RV, cl);
        final Class<?> applistCls = XposedHelpers.findClassIfExists(CLS_APPLIST_RV, cl);

        try {
            XposedHelpers.findAndHookMethod(fastRvCls, "dispatchDraw", Canvas.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object self = param.thisObject;
                        boolean isHome = workspaceCls != null && workspaceCls.isInstance(self);
                        boolean isDrawer = applistCls != null && applistCls.isInstance(self);
                        if (!isHome && !isDrawer) return;
                        applyPageTransition((ViewGroup) self, isHome, isDrawer);
                    } catch (Throwable t) {
                        XposedBridge.log("PageFlow: dispatchDraw err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("PageFlow: hook dispatchDraw failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(fastRvCls, "onEndPageScrolling", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object self = param.thisObject;
                        boolean isHome = workspaceCls != null && workspaceCls.isInstance(self);
                        boolean isDrawer = applistCls != null && applistCls.isInstance(self);
                        if (!isHome && !isDrawer) return;
                        resetAll((ViewGroup) self);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("PageFlow: hook onEndPageScrolling failed: " + t);
        }
    }

    private static int[] getPageScrolls(ViewGroup rv, int count) {
        try {
            Object arr = XposedHelpers.getObjectField(rv, "pageScrolls");
            if (arr instanceof int[] && ((int[]) arr).length >= count) {
                return (int[]) arr;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static int getScrollForChild(ViewGroup rv, int[] pageScrolls, int i, View child) {
        if (pageScrolls != null && i < pageScrolls.length) {
            return pageScrolls[i];
        }
        return child.getLeft() - rv.getPaddingLeft();
    }

    private static void applyPageTransition(ViewGroup rv, boolean isHome, boolean isDrawer) {
        Settings cfg = RemoteSettings.get(rv.getContext());
        int count = rv.getChildCount();
        if (count <= 0) return;

        boolean active = cfg.enabled && ((isHome && cfg.applyHome) || (isDrawer && cfg.applyDrawer));
        if (!active) {
            resetAll(rv);
            return;
        }

        // Do not interfere when launcher is zoomed out in Edit / Overview mode
        if (rv.getScaleX() < 0.96f || rv.getScaleY() < 0.96f) {
            return;
        }

        int w = rv.getMeasuredWidth();
        int h = rv.getMeasuredHeight();
        if (w <= 0 || h <= 0) return;

        int scrollX = rv.getScrollX();
        int[] pageScrolls = getPageScrolls(rv, count);
        float pageSpan = w;
        if (count > 1 && pageScrolls != null) {
            int diff = Math.abs(pageScrolls[1] - pageScrolls[0]);
            if (diff > 0) pageSpan = diff;
        }

        // Check if we are sitting idle right on a page scroll position
        boolean atRest = false;
        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;
            int ps = getScrollForChild(rv, pageScrolls, i, child);
            if (Math.abs(ps - scrollX) <= 1) {
                atRest = true;
                break;
            }
        }
        if (atRest) {
            resetAll(rv);
            return;
        }

        float density = rv.getResources().getDisplayMetrics().density;
        float cameraDist = 14000f * density;
        float intensity = cfg.intensity / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;

            int ps = getScrollForChild(rv, pageScrolls, i, child);
            float dx = ps - scrollX;
            float p = dx / pageSpan; // 0 = centered, -1 = left, +1 = right

            // Handle infinite loop wrap-around cleanly
            if (count > 2) {
                if (p > count * 0.5f) p -= count;
                else if (p < -count * 0.5f) p += count;
            }

            float absP = Math.abs(p);
            if (absP < 0.001f || absP > 1.25f) {
                resetChild(child);
                continue;
            }

            float clampedP = Math.max(-1f, Math.min(1f, p));
            float clampedAbs = Math.min(1f, absP);
            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();

            child.setCameraDistance(cameraDist);
            child.setPivotX(cw * 0.5f);
            child.setPivotY(ch * 0.5f);
            child.setTranslationX(0f);
            child.setTranslationY(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setRotation(0f);
            child.setRotationX(0f);
            child.setRotationY(0f);
            child.setAlpha(1f);

            switch (cfg.style) {
                case Settings.STYLE_CUBE_OUT: {
                    child.setPivotX(clampedP < 0f ? cw : 0f);
                    child.setPivotY(ch * 0.5f);
                    float angle = clampedP * 68f * intensity;
                    child.setRotationY(Math.max(-88f, Math.min(88f, angle)));
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.25f, 1f - 0.45f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_CUBE_IN: {
                    child.setPivotX(clampedP < 0f ? cw : 0f);
                    child.setPivotY(ch * 0.5f);
                    float angle = -clampedP * 68f * intensity;
                    child.setRotationY(Math.max(-88f, Math.min(88f, angle)));
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.25f, 1f - 0.45f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_DEPTH_STACK: {
                    if (clampedP <= 0f) {
                        float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                        float scale = 1f - (0.14f * intensity * ease);
                        child.setScaleX(Math.max(0.72f, scale));
                        child.setScaleY(Math.max(0.72f, scale));
                        child.setTranslationX(-clampedP * pageSpan * 0.72f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.35f, 1f - 0.65f * ease));
                        }
                    } else {
                        child.setTranslationX(0f);
                        child.setAlpha(1f);
                    }
                    break;
                }
                case Settings.STYLE_WHEEL: {
                    child.setPivotX(cw * 0.5f);
                    child.setPivotY(ch * 1.45f);
                    child.setRotation(clampedP * 22f * intensity);
                    child.setTranslationY(clampedAbs * clampedAbs * h * 0.08f * intensity);
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.2f, 1f - 0.55f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_ACCORDION: {
                    child.setPivotX(clampedP < 0f ? cw : 0f);
                    float sx = Math.max(0.04f, 1f - clampedAbs * Math.min(1.1f, intensity));
                    child.setScaleX(sx);
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.2f, 1f - 0.45f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_FLIP_3D: {
                    child.setTranslationX(-clampedP * pageSpan);
                    float angle = clampedP * 180f;
                    child.setRotationY(Math.max(-90f, Math.min(90f, angle)));
                    float scale = 1f - (0.14f * intensity * clampedAbs);
                    child.setScaleX(Math.max(0.7f, scale));
                    child.setScaleY(Math.max(0.7f, scale));
                    child.setAlpha(clampedAbs >= 0.5f ? 0f : 1f - clampedAbs * 0.5f);
                    break;
                }
                case Settings.STYLE_ZOOM_OUT: {
                    float scale = 1f - (0.20f * intensity * clampedAbs);
                    child.setScaleX(Math.max(0.65f, scale));
                    child.setScaleY(Math.max(0.65f, scale));
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.15f, 1f - 0.70f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_WINDMILL: {
                    child.setPivotX(cw * 0.5f);
                    child.setPivotY(-ch * 0.35f);
                    child.setRotation(-clampedP * 20f * intensity);
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.2f, 1f - 0.55f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_TABLET: {
                    float angle = -clampedP * 32f * intensity;
                    child.setRotationY(Math.max(-65f, Math.min(65f, angle)));
                    float scale = 1f - (0.10f * intensity * clampedAbs);
                    child.setScaleX(Math.max(0.75f, scale));
                    child.setScaleY(Math.max(0.75f, scale));
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.25f, 1f - 0.45f * clampedAbs));
                    }
                    break;
                }
                case Settings.STYLE_WAVE:
                default: {
                    float waveY = (float) Math.sin(clampedP * Math.PI) * h * 0.06f * intensity;
                    child.setTranslationY(waveY);
                    child.setRotationY(clampedP * 18f * intensity);
                    float scale = 1f - (0.12f * intensity * clampedAbs);
                    child.setScaleX(Math.max(0.75f, scale));
                    child.setScaleY(Math.max(0.75f, scale));
                    if (cfg.fade) {
                        child.setAlpha(Math.max(0.2f, 1f - 0.5f * clampedAbs));
                    }
                    break;
                }
            }
        }
    }

    private static void resetAll(ViewGroup rv) {
        int count = rv.getChildCount();
        for (int i = 0; i < count; i++) {
            resetChild(rv.getChildAt(i));
        }
    }

    private static void resetChild(View child) {
        if (child == null) return;
        float cx = child.getMeasuredWidth() * 0.5f;
        float cy = child.getMeasuredHeight() * 0.5f;
        if (cx > 0f && child.getPivotX() != cx) child.setPivotX(cx);
        if (cy > 0f && child.getPivotY() != cy) child.setPivotY(cy);
        if (child.getTranslationX() != 0f) child.setTranslationX(0f);
        if (child.getTranslationY() != 0f) child.setTranslationY(0f);
        if (child.getScaleX() != 1f) child.setScaleX(1f);
        if (child.getScaleY() != 1f) child.setScaleY(1f);
        if (child.getRotation() != 0f) child.setRotation(0f);
        if (child.getRotationX() != 0f) child.setRotationX(0f);
        if (child.getRotationY() != 0f) child.setRotationY(0f);
        if (child.getAlpha() != 1f) child.setAlpha(1f);
    }
}
