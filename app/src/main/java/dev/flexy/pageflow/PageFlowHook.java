package dev.flexy.pageflow;

import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class PageFlowHook {
    private static final String CLS_FAST_RV =
            "com.honeyspace.ui.common.FastRecyclerView";
    private static final String CLS_WORKSPACE_RV =
            "com.honeyspace.ui.honeypots.workspace.presentation.WorkspaceFastRecyclerView";
    private static final String CLS_APPLIST_RV =
            "com.honeyspace.ui.honeypots.applist.presentation.ApplistFastRecyclerView";
    private static final float EPS = 0.001f;

    private static final Set<View> TOUCHED_PAGES =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());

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
                        resetTouched((ViewGroup) self);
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
            if (!TOUCHED_PAGES.isEmpty()) {
                resetTouched(rv);
            }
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

        // At rest -> only reset previously touched pages once, zero work while idle!
        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;
            int ps = getScrollForChild(rv, pageScrolls, i, child);
            if (Math.abs(ps - scrollX) <= 1) {
                if (!TOUCHED_PAGES.isEmpty()) {
                    resetTouched(rv);
                }
                return;
            }
        }

        float density = rv.getResources().getDisplayMetrics().density;
        // High camera distance prevents near-plane GPU culling of AppWidgetHostViews inside CellLayout!
        float cameraDist = 20000f * density;
        float intensity = cfg.intensity / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null) continue;
            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();
            if (cw <= 0f || ch <= 0f) continue;

            int ps = getScrollForChild(rv, pageScrolls, i, child);
            float p = (ps - scrollX) / pageSpan;

            if (count > 2) {
                if (p > count * 0.5f) p -= count;
                else if (p < -count * 0.5f) p += count;
            }

            float absP = Math.abs(p);
            if (absP < 0.002f || absP > 1.15f) {
                if (TOUCHED_PAGES.remove(child)) {
                    resetChild(child);
                }
                continue;
            }

            TOUCHED_PAGES.add(child);

            float clampedP = Math.max(-1f, Math.min(1f, p));
            float clampedAbs = Math.min(1f, absP);

            float pivX = cw * 0.5f;
            float pivY = ch * 0.5f;
            float tx = 0f;
            float ty = 0f;
            float sx = 1f;
            float sy = 1f;
            float rot = 0f;
            float rx = 0f;
            float ry = 0f;
            float alpha = 1f;

            switch (cfg.style) {
                case Settings.STYLE_CUBE_OUT: {
                    pivX = clampedP < 0f ? cw : 0f;
                    // Clamp to ±52° to prevent hardware RenderNode widget culling
                    ry = Math.max(-52f, Math.min(52f, clampedP * 48f * intensity));
                    if (cfg.fade) alpha = Math.max(0.32f, 1f - 0.42f * clampedAbs);
                    break;
                }
                case Settings.STYLE_CUBE_IN: {
                    pivX = clampedP < 0f ? cw : 0f;
                    ry = Math.max(-52f, Math.min(52f, -clampedP * 48f * intensity));
                    if (cfg.fade) alpha = Math.max(0.32f, 1f - 0.42f * clampedAbs);
                    break;
                }
                case Settings.STYLE_DEPTH_STACK: {
                    if (clampedP <= 0f) {
                        float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                        float sc = Math.max(0.76f, 1f - (0.14f * intensity * ease));
                        sx = sc;
                        sy = sc;
                        tx = -clampedP * pageSpan * 0.72f;
                        if (cfg.fade) alpha = Math.max(0.35f, 1f - 0.65f * ease);
                    }
                    break;
                }
                case Settings.STYLE_WHEEL: {
                    pivY = ch * 1.45f;
                    rot = clampedP * 20f * intensity;
                    ty = clampedAbs * clampedAbs * h * 0.07f * intensity;
                    if (cfg.fade) alpha = Math.max(0.25f, 1f - 0.50f * clampedAbs);
                    break;
                }
                case Settings.STYLE_ACCORDION: {
                    pivX = clampedP < 0f ? cw : 0f;
                    sx = Math.max(0.08f, 1f - clampedAbs * Math.min(0.92f, intensity));
                    if (cfg.fade) alpha = Math.max(0.25f, 1f - 0.42f * clampedAbs);
                    break;
                }
                case Settings.STYLE_FLIP_3D: {
                    tx = -clampedP * pageSpan;
                    ry = Math.max(-78f, Math.min(78f, clampedP * 156f));
                    float sc = Math.max(0.74f, 1f - (0.14f * intensity * clampedAbs));
                    sx = sc;
                    sy = sc;
                    alpha = clampedAbs >= 0.48f ? 0f : Math.max(0f, 1f - (clampedAbs / 0.48f) * 0.65f);
                    break;
                }
                case Settings.STYLE_ZOOM_OUT: {
                    float sc = Math.max(0.68f, 1f - (0.18f * intensity * clampedAbs));
                    sx = sc;
                    sy = sc;
                    if (cfg.fade) alpha = Math.max(0.22f, 1f - 0.62f * clampedAbs);
                    break;
                }
                case Settings.STYLE_WINDMILL: {
                    pivY = -ch * 0.35f;
                    rot = -clampedP * 18f * intensity;
                    if (cfg.fade) alpha = Math.max(0.25f, 1f - 0.50f * clampedAbs);
                    break;
                }
                case Settings.STYLE_TABLET: {
                    ry = Math.max(-46f, Math.min(46f, -clampedP * 30f * intensity));
                    float sc = Math.max(0.78f, 1f - (0.10f * intensity * clampedAbs));
                    sx = sc;
                    sy = sc;
                    if (cfg.fade) alpha = Math.max(0.30f, 1f - 0.42f * clampedAbs);
                    break;
                }
                case Settings.STYLE_WAVE:
                default: {
                    ty = (float) Math.sin(clampedP * Math.PI) * h * 0.055f * intensity;
                    ry = Math.max(-36f, Math.min(36f, clampedP * 18f * intensity));
                    float sc = Math.max(0.78f, 1f - (0.11f * intensity * clampedAbs));
                    sx = sc;
                    sy = sc;
                    if (cfg.fade) alpha = Math.max(0.28f, 1f - 0.45f * clampedAbs);
                    break;
                }
            }

            if (Math.abs(child.getCameraDistance() - cameraDist) > 1f) child.setCameraDistance(cameraDist);
            if (Math.abs(child.getPivotX() - pivX) > EPS) child.setPivotX(pivX);
            if (Math.abs(child.getPivotY() - pivY) > EPS) child.setPivotY(pivY);
            if (Math.abs(child.getTranslationX() - tx) > EPS) child.setTranslationX(tx);
            if (Math.abs(child.getTranslationY() - ty) > EPS) child.setTranslationY(ty);
            if (Math.abs(child.getScaleX() - sx) > EPS) child.setScaleX(sx);
            if (Math.abs(child.getScaleY() - sy) > EPS) child.setScaleY(sy);
            if (Math.abs(child.getRotation() - rot) > EPS) child.setRotation(rot);
            if (Math.abs(child.getRotationX() - rx) > EPS) child.setRotationX(rx);
            if (Math.abs(child.getRotationY() - ry) > EPS) child.setRotationY(ry);
            if (Math.abs(child.getAlpha() - alpha) > EPS) child.setAlpha(alpha);
        }
    }

    private static void resetTouched(ViewGroup rv) {
        int count = rv.getChildCount();
        for (int i = 0; i < count; i++) {
            View c = rv.getChildAt(i);
            if (c != null && TOUCHED_PAGES.remove(c)) {
                resetChild(c);
            }
        }
    }

    private static void resetChild(View child) {
        if (child == null) return;
        float cx = child.getMeasuredWidth() * 0.5f;
        float cy = child.getMeasuredHeight() * 0.5f;
        if (cx > 0f && Math.abs(child.getPivotX() - cx) > EPS) child.setPivotX(cx);
        if (cy > 0f && Math.abs(child.getPivotY() - cy) > EPS) child.setPivotY(cy);
        if (Math.abs(child.getTranslationX()) > EPS) child.setTranslationX(0f);
        if (Math.abs(child.getTranslationY()) > EPS) child.setTranslationY(0f);
        if (Math.abs(child.getScaleX() - 1f) > EPS) child.setScaleX(1f);
        if (Math.abs(child.getScaleY() - 1f) > EPS) child.setScaleY(1f);
        if (Math.abs(child.getRotationX()) > EPS) child.setRotationX(0f);
        if (Math.abs(child.getRotationY()) > EPS) child.setRotationY(0f);
        if (Math.abs(child.getRotation()) > EPS) child.setRotation(0f);
        if (Math.abs(child.getAlpha() - 1f) > EPS) child.setAlpha(1f);
    }
}
