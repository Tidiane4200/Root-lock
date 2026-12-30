package dev.flexy.verticalstack;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

public final class VerticalStackHook {
    private static final String CLS_STACK_RV =
            "com.honeyspace.ui.honeypots.stackedwidget.presentation.StackedWidgetFastRecyclerView";
    private static final String CLS_STACK_CONTAINER =
            "com.honeyspace.ui.honeypots.stackedwidget.presentation.StackedWidgetContainer";
    private static final String CLS_FAST_RV =
            "com.honeyspace.ui.common.FastRecyclerView";

    private static final String EXTRA_REMAPPED = "vs_remapped_ev";
    private static final WeakHashMap<View, TouchState> STATES = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> TOUCHED_CHILDREN = new WeakHashMap<>();
    private static volatile Field rectField;
    private static volatile boolean rectFieldSearched = false;

    private static final class TouchState {
        float downX;
        float downY;
        int lockedAxis; // 0 = undecided, 1 = vertical (widget stack), 2 = horizontal (workspace page)
        int touchSlop;
    }

    private static TouchState getState(View v) {
        TouchState st = STATES.get(v);
        if (st == null) {
            st = new TouchState();
            st.touchSlop = ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
            STATES.put(v, st);
        }
        return st;
    }

    private static void expandTouchBoundsRect(Object stackRv) {
        try {
            if (!rectFieldSearched) {
                rectFieldSearched = true;
                for (Field f : stackRv.getClass().getDeclaredFields()) {
                    if (f.getType() == Rect.class) {
                        f.setAccessible(true);
                        rectField = f;
                        break;
                    }
                }
            }
            Field f = rectField;
            if (f != null) {
                Rect r = (Rect) f.get(stackRv);
                if (r != null) {
                    r.set(-50000, -50000, 50000, 50000);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static MotionEvent remapVerticalToHorizontal(MotionEvent ev, TouchState st, View v, Settings cfg) {
        MotionEvent copy = MotionEvent.obtain(ev);
        float w = Math.max(1f, (float) v.getWidth());
        float h = Math.max(1f, (float) v.getHeight());
        float ratio = Math.max(0.55f, Math.min(2.8f, w / h));
        float sign = cfg.invert ? -1f : 1f;
        float dy = ev.getY() - st.downY;
        float mappedX = st.downX + (dy * ratio * sign);
        float mappedY = st.downY;
        copy.setLocation(mappedX, mappedY);
        return copy;
    }

    public static void install(ClassLoader cl) {
        Class<?> stackRvCls = XposedHelpers.findClassIfExists(CLS_STACK_RV, cl);
        if (stackRvCls == null) {
            XposedBridge.log("VerticalStack: StackedWidgetFastRecyclerView not found");
            return;
        }
        Class<?> fastRvCls = XposedHelpers.findClassIfExists(CLS_FAST_RV, cl);
        Class<?> containerCls = XposedHelpers.findClassIfExists(CLS_STACK_CONTAINER, cl);

        // 1. Touch interception: vertical swipe -> widget stack, horizontal swipe -> workspace page
        try {
            XposedHelpers.findAndHookMethod(stackRvCls, "onInterceptTouchEvent", MotionEvent.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        ViewGroup v = (ViewGroup) param.thisObject;
                        Settings cfg = RemoteSettings.get(v.getContext());
                        if (!cfg.enabled || !cfg.verticalMode) return;
                        MotionEvent ev = (MotionEvent) param.args[0];
                        if (ev == null) return;

                        TouchState st = getState(v);
                        int action = ev.getActionMasked();
                        if (action == MotionEvent.ACTION_DOWN) {
                            st.downX = ev.getX();
                            st.downY = ev.getY();
                            st.lockedAxis = 0;
                            return;
                        }
                        if (action == MotionEvent.ACTION_MOVE) {
                            if (st.lockedAxis == 0) {
                                float dx = Math.abs(ev.getX() - st.downX);
                                float dy = Math.abs(ev.getY() - st.downY);
                                float slop = Math.max(8f, st.touchSlop * 0.65f);
                                if (dy > slop && dy > dx * 1.15f) {
                                    st.lockedAxis = 1;
                                    ViewParent p = v.getParent();
                                    if (p != null) {
                                        p.requestDisallowInterceptTouchEvent(true);
                                        if (p instanceof View) {
                                            ((View) p).cancelLongPress();
                                        }
                                    }
                                    expandTouchBoundsRect(v);
                                } else if (cfg.horizPage && dx > slop && dx > dy * 1.15f) {
                                    st.lockedAxis = 2;
                                    param.setResult(Boolean.FALSE);
                                    return;
                                } else {
                                    MotionEvent still = MotionEvent.obtain(ev);
                                    still.setLocation(st.downX, st.downY);
                                    param.setObjectExtra(EXTRA_REMAPPED, still);
                                    param.args[0] = still;
                                    return;
                                }
                            }
                            if (st.lockedAxis == 2) {
                                param.setResult(Boolean.FALSE);
                                return;
                            }
                            if (st.lockedAxis == 1) {
                                expandTouchBoundsRect(v);
                                MotionEvent mapped = remapVerticalToHorizontal(ev, st, v, cfg);
                                param.setObjectExtra(EXTRA_REMAPPED, mapped);
                                param.args[0] = mapped;
                            }
                        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                            if (st.lockedAxis == 1) {
                                MotionEvent mapped = remapVerticalToHorizontal(ev, st, v, cfg);
                                param.setObjectExtra(EXTRA_REMAPPED, mapped);
                                param.args[0] = mapped;
                            }
                            st.lockedAxis = 0;
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("VerticalStack: onInterceptTouchEvent err: " + t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        MotionEvent mapped = (MotionEvent) param.getObjectExtra(EXTRA_REMAPPED);
                        if (mapped != null) mapped.recycle();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("VerticalStack: hook onInterceptTouchEvent failed: " + t);
        }

        // 2. Touch handling: feed remapped vertical motion into FastRecyclerView
        try {
            XposedHelpers.findAndHookMethod(stackRvCls, "onTouchEvent", MotionEvent.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        ViewGroup v = (ViewGroup) param.thisObject;
                        Settings cfg = RemoteSettings.get(v.getContext());
                        if (!cfg.enabled || !cfg.verticalMode) return;
                        MotionEvent ev = (MotionEvent) param.args[0];
                        if (ev == null) return;

                        TouchState st = getState(v);
                        int action = ev.getActionMasked();
                        if (action == MotionEvent.ACTION_DOWN) {
                            st.downX = ev.getX();
                            st.downY = ev.getY();
                            st.lockedAxis = 0;
                            return;
                        }
                        if (st.lockedAxis == 0 && action == MotionEvent.ACTION_MOVE) {
                            float dx = Math.abs(ev.getX() - st.downX);
                            float dy = Math.abs(ev.getY() - st.downY);
                            float slop = Math.max(8f, st.touchSlop * 0.65f);
                            if (dy > slop && dy > dx * 1.15f) {
                                st.lockedAxis = 1;
                                ViewParent p = v.getParent();
                                if (p != null) {
                                    p.requestDisallowInterceptTouchEvent(true);
                                    if (p instanceof View) {
                                        ((View) p).cancelLongPress();
                                    }
                                }
                            } else if (cfg.horizPage && dx > slop && dx > dy * 1.15f) {
                                st.lockedAxis = 2;
                                param.setResult(Boolean.FALSE);
                                return;
                            }
                        }
                        if (st.lockedAxis == 2) {
                            param.setResult(Boolean.FALSE);
                            return;
                        }
                        if (st.lockedAxis == 1) {
                            expandTouchBoundsRect(v);
                            MotionEvent mapped = remapVerticalToHorizontal(ev, st, v, cfg);
                            param.setObjectExtra(EXTRA_REMAPPED, mapped);
                            param.args[0] = mapped;
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("VerticalStack: onTouchEvent err: " + t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        MotionEvent mapped = (MotionEvent) param.getObjectExtra(EXTRA_REMAPPED);
                        if (mapped != null) mapped.recycle();
                        MotionEvent ev = (MotionEvent) param.args[0];
                        if (ev != null) {
                            int action = ev.getActionMasked();
                            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                                getState((View) param.thisObject).lockedAxis = 0;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("VerticalStack: hook onTouchEvent failed: " + t);
        }

        // 3. Apply vertical or horizontal stack transforms right before draw
        if (fastRvCls != null) {
            try {
                XposedHelpers.findAndHookMethod(fastRvCls, "dispatchDraw", Canvas.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            if (!stackRvCls.isInstance(param.thisObject)) return;
                            applyVerticalTransforms((ViewGroup) param.thisObject);
                        } catch (Throwable t) {
                            XposedBridge.log("VerticalStack: dispatchDraw err: " + t);
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log("VerticalStack: hook dispatchDraw failed: " + t);
            }
        }

        // 4. Keep transforms crisp on scroll callbacks
        try {
            XposedHelpers.findAndHookMethod(stackRvCls, "onScrollChanged", int.class, int.class, int.class, int.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        applyVerticalTransforms((ViewGroup) param.thisObject);
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedHelpers.findAndHookMethod(stackRvCls, "onEndPageScrolling", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        applyVerticalTransforms((ViewGroup) param.thisObject);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("VerticalStack: hook scroll callbacks failed: " + t);
        }

        // 5. Optional vertical iOS-style page indicator on right edge of StackedWidgetContainer
        if (containerCls != null) {
            try {
                XposedHelpers.findAndHookMethod(View.class, "layout", int.class, int.class, int.class, int.class, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (!containerCls.isInstance(param.thisObject)) return;
                            updateIndicatorOrientation((ViewGroup) param.thisObject);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log("VerticalStack: hook indicator layout failed: " + t);
            }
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

    private static void applyVerticalTransforms(ViewGroup rv) {
        Settings cfg = RemoteSettings.get(rv.getContext());
        int count = rv.getChildCount();
        if (count <= 0) return;

        if (!cfg.enabled) {
            for (int i = 0; i < count; i++) {
                View c = rv.getChildAt(i);
                if (c != null && Boolean.TRUE.equals(TOUCHED_CHILDREN.remove(c))) {
                    resetChild(c);
                }
            }
            return;
        }

        int w = rv.getMeasuredWidth();
        int h = rv.getMeasuredHeight();
        if (w <= 0 || h <= 0) return;

        // Always clip children strictly inside the widget bounds in BOTH vertical and horizontal modes
        // so adjacent widgets in the horizontal FastRecyclerView strip can NEVER bleed side-by-side.
        if (!rv.getClipChildren()) rv.setClipChildren(true);
        if (!rv.getClipToPadding()) rv.setClipToPadding(true);

        int scrollX = rv.getScrollX();
        int[] pageScrolls = getPageScrolls(rv, count);

        // Only treat children with visibility == VISIBLE && measuredWidth > 0 as real stack items
        int minScroll = Integer.MAX_VALUE;
        int maxScroll = Integer.MIN_VALUE;
        int realCount = 0;
        int firstRealScroll = 0;
        int secondRealScroll = 0;
        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE || child.getMeasuredWidth() <= 0) {
                continue;
            }
            int ps = getScrollForChild(rv, pageScrolls, i, child);
            if (realCount == 0) firstRealScroll = ps;
            else if (realCount == 1) secondRealScroll = ps;
            if (ps < minScroll) minScroll = ps;
            if (ps > maxScroll) maxScroll = ps;
            realCount++;
        }
        if (realCount <= 0 || minScroll == Integer.MAX_VALUE) return;

        float pageSpan = w;
        if (realCount > 1) {
            int diff = Math.abs(secondRealScroll - firstRealScroll);
            if (diff > 0) pageSpan = diff;
        }

        boolean wrappingHigh = realCount >= 2 && scrollX > maxScroll;
        boolean wrappingLow = realCount >= 2 && scrollX < minScroll;
        float wrapFracHigh = wrappingHigh ? Math.max(0f, Math.min(1f, (scrollX - maxScroll) / pageSpan)) : 0f;
        float wrapFracLow = wrappingLow ? Math.max(0f, Math.min(1f, (minScroll - scrollX) / pageSpan)) : 0f;

        float density = rv.getResources().getDisplayMetrics().density;
        float cameraDist = 18000f * density;
        float intensity = cfg.intensity / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE || child.getMeasuredWidth() <= 0) {
                continue;
            }
            TOUCHED_CHILDREN.put(child, Boolean.TRUE);

            int ps = getScrollForChild(rv, pageScrolls, i, child);
            float p; // 0 = centered, +1 = next, -1 = prev
            if (wrappingHigh) {
                if (ps == maxScroll) {
                    p = -wrapFracHigh;
                } else if (ps == minScroll) {
                    p = 1f - wrapFracHigh;
                } else {
                    p = (ps - scrollX) / pageSpan;
                }
            } else if (wrappingLow) {
                if (ps == minScroll) {
                    p = wrapFracLow;
                } else if (ps == maxScroll) {
                    p = -1f + wrapFracLow;
                } else {
                    p = (ps - scrollX) / pageSpan;
                }
            } else {
                p = (ps - scrollX) / pageSpan;
            }

            float absP = Math.abs(p);

            // Centered idle page -> exact identity transform!
            if (absP < 0.002f) {
                resetChild(child);
                continue;
            }

            // Off-screen or resting neighbor pages (absP >= 0.995f):
            // Hide completely (alpha = 0f) so the next widget NEVER peeks or bleeds side-by-side when idle.
            // During wrap-around, both active pages have absP strictly < 1.0f once scroll begins.
            if (absP >= 0.995f) {
                float cw0 = child.getMeasuredWidth();
                float ch0 = child.getMeasuredHeight();
                if (cfg.verticalMode) {
                    applyProps(child, cameraDist, cw0 * 0.5f, ch0 * 0.5f,
                            scrollX - ps, p > 0f ? h * 2f : -h * 2f,
                            1f, 1f, 0f, 0f, 0f, 0f);
                } else {
                    applyProps(child, cameraDist, cw0 * 0.5f, ch0 * 0.5f,
                            0f, 0f, 1f, 1f, 0f, 0f, 0f, 0f);
                }
                continue;
            }

            float clampedP = Math.max(-1f, Math.min(1f, p));
            float clampedAbs = Math.min(1f, absP);
            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();

            float px = cw * 0.5f;
            float py = ch * 0.5f;
            float tx = 0f;
            float ty = 0f;
            float sx = 1f;
            float sy = 1f;
            float rx = 0f;
            float ry = 0f;
            float rot = 0f;
            float alpha = 1f;

            if (cfg.verticalMode) {
                // Exact horizontal cancellation: drawnX = (child.left - scrollX) + (scrollX - ps) = child.left - ps
                tx = scrollX - ps;
                ty = clampedP * h;

                switch (cfg.style) {
                    case Settings.STYLE_IOS_STACK: {
                        float scale = Math.max(0.75f, 1f - (0.11f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        ty = clampedP * h * 0.95f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_BARREL_3D: {
                        rx = Math.max(-55f, Math.min(55f, -clampedP * 42f * intensity));
                        float scale = Math.max(0.72f, 1f - (0.14f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        ty = clampedP * h * 0.88f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_DEPTH_DECK: {
                        if (clampedP <= 0f) {
                            float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                            float scale = Math.max(0.72f, 1f - (0.16f * intensity * ease));
                            sx = scale;
                            sy = scale;
                            ty = clampedP * h * 0.25f;
                            if (cfg.fade) {
                                alpha = Math.max(0.05f, 1f - 0.95f * ease);
                            }
                        } else {
                            ty = clampedP * h;
                        }
                        break;
                    }
                    case Settings.STYLE_CUBE_3D: {
                        py = clampedP < 0f ? ch : 0f;
                        rx = Math.max(-55f, Math.min(55f, -clampedP * 55f * intensity));
                        ty = clampedP * h;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_FLIP_3D: {
                        ty = 0f;
                        rx = Math.max(-89f, Math.min(89f, -clampedP * 180f));
                        float scale = 1f - (0.10f * clampedAbs);
                        sx = scale;
                        sy = scale;
                        alpha = clampedAbs >= 0.5f ? 0f : 1f - clampedAbs * 0.5f;
                        break;
                    }
                    case Settings.STYLE_ACCORDION: {
                        py = clampedP < 0f ? 0f : ch;
                        sy = Math.max(0.05f, 1f - clampedAbs * Math.min(1.0f, intensity));
                        ty = 0f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_PARALLAX_ZOOM: {
                        float scale = Math.max(0.65f, 1f - (0.24f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        ty = clampedP * h * 0.78f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.90f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_CLEAN_SLIDE:
                    default: {
                        ty = clampedP * h;
                        if (cfg.fade) {
                            alpha = Math.max(0.15f, 1f - 0.70f * clampedAbs);
                        }
                        break;
                    }
                }
            } else {
                // Horizontal mode: keep native horizontal scroll, apply all 8 animations horizontally
                switch (cfg.style) {
                    case Settings.STYLE_IOS_STACK: {
                        float scale = Math.max(0.75f, 1f - (0.11f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        tx = -clampedP * w * 0.05f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_BARREL_3D: {
                        ry = Math.max(-55f, Math.min(55f, clampedP * 42f * intensity));
                        float scale = Math.max(0.72f, 1f - (0.14f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        tx = -clampedP * w * 0.12f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_DEPTH_DECK: {
                        if (clampedP <= 0f) {
                            float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                            float scale = Math.max(0.72f, 1f - (0.16f * intensity * ease));
                            sx = scale;
                            sy = scale;
                            tx = -clampedP * pageSpan * 0.75f;
                            if (cfg.fade) {
                                alpha = Math.max(0.05f, 1f - 0.95f * ease);
                            }
                        }
                        break;
                    }
                    case Settings.STYLE_CUBE_3D: {
                        px = clampedP < 0f ? cw : 0f;
                        ry = Math.max(-55f, Math.min(55f, clampedP * 55f * intensity));
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_FLIP_3D: {
                        tx = -clampedP * pageSpan;
                        ry = Math.max(-89f, Math.min(89f, clampedP * 180f));
                        float scale = 1f - (0.10f * clampedAbs);
                        sx = scale;
                        sy = scale;
                        alpha = clampedAbs >= 0.5f ? 0f : 1f - clampedAbs * 0.5f;
                        break;
                    }
                    case Settings.STYLE_ACCORDION: {
                        px = clampedP < 0f ? cw : 0f;
                        sx = Math.max(0.05f, 1f - clampedAbs * Math.min(1.0f, intensity));
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.85f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_PARALLAX_ZOOM: {
                        float scale = Math.max(0.65f, 1f - (0.24f * intensity * clampedAbs));
                        sx = scale;
                        sy = scale;
                        tx = -clampedP * w * 0.22f;
                        if (cfg.fade) {
                            alpha = Math.max(0.05f, 1f - 0.90f * clampedAbs);
                        }
                        break;
                    }
                    case Settings.STYLE_CLEAN_SLIDE:
                    default: {
                        if (cfg.fade) {
                            alpha = Math.max(0.15f, 1f - 0.70f * clampedAbs);
                        }
                        break;
                    }
                }
            }

            applyProps(child, cameraDist, px, py, tx, ty, sx, sy, rx, ry, rot, alpha);
        }
    }

    private static void applyProps(View child, float cameraDist,
                                   float px, float py,
                                   float tx, float ty,
                                   float sx, float sy,
                                   float rx, float ry, float rot,
                                   float alpha) {
        if (Math.abs(child.getCameraDistance() - cameraDist) > 1f) child.setCameraDistance(cameraDist);
        if (Math.abs(child.getPivotX() - px) > 0.5f) child.setPivotX(px);
        if (Math.abs(child.getPivotY() - py) > 0.5f) child.setPivotY(py);
        if (Math.abs(child.getTranslationX() - tx) > 0.1f) child.setTranslationX(tx);
        if (Math.abs(child.getTranslationY() - ty) > 0.1f) child.setTranslationY(ty);
        if (Math.abs(child.getScaleX() - sx) > 0.001f) child.setScaleX(sx);
        if (Math.abs(child.getScaleY() - sy) > 0.001f) child.setScaleY(sy);
        if (Math.abs(child.getRotationX() - rx) > 0.05f) child.setRotationX(rx);
        if (Math.abs(child.getRotationY() - ry) > 0.05f) child.setRotationY(ry);
        if (Math.abs(child.getRotation() - rot) > 0.05f) child.setRotation(rot);
        if (Math.abs(child.getAlpha() - alpha) > 0.001f) child.setAlpha(alpha);
    }

    private static void resetChild(View child) {
        if (child == null) return;
        float cx = child.getMeasuredWidth() * 0.5f;
        float cy = child.getMeasuredHeight() * 0.5f;
        if (cx > 0f && Math.abs(child.getPivotX() - cx) > 0.5f) child.setPivotX(cx);
        if (cy > 0f && Math.abs(child.getPivotY() - cy) > 0.5f) child.setPivotY(cy);
        if (Math.abs(child.getTranslationX()) > 0.1f) child.setTranslationX(0f);
        if (Math.abs(child.getTranslationY()) > 0.1f) child.setTranslationY(0f);
        if (Math.abs(child.getScaleX() - 1f) > 0.001f) child.setScaleX(1f);
        if (Math.abs(child.getScaleY() - 1f) > 0.001f) child.setScaleY(1f);
        if (Math.abs(child.getRotationX()) > 0.05f) child.setRotationX(0f);
        if (Math.abs(child.getRotationY()) > 0.05f) child.setRotationY(0f);
        if (Math.abs(child.getRotation()) > 0.05f) child.setRotation(0f);
        if (Math.abs(child.getAlpha() - 1f) > 0.001f) child.setAlpha(1f);
    }

    private static void updateIndicatorOrientation(ViewGroup container) {
        Settings cfg = RemoteSettings.get(container.getContext());
        int cw = container.getMeasuredWidth();
        int ch = container.getMeasuredHeight();
        if (cw <= 0 || ch <= 0) return;

        // Keep StackedWidgetContainer clipped so neighbor widgets can never bleed outside the card
        if (!container.getClipChildren()) container.setClipChildren(true);
        if (!container.getClipToPadding()) container.setClipToPadding(true);

        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child == null) continue;
            String name = child.getClass().getSimpleName();
            if (name.contains("PageIndicator")) {
                if (cfg.enabled && cfg.verticalMode && cfg.verticalIndicator) {
                    float density = container.getResources().getDisplayMetrics().density;
                    float px = child.getMeasuredWidth() * 0.5f;
                    float py = child.getMeasuredHeight() * 0.5f;
                    if (Math.abs(child.getPivotX() - px) > 0.5f) child.setPivotX(px);
                    if (Math.abs(child.getPivotY() - py) > 0.5f) child.setPivotY(py);
                    if (Math.abs(child.getRotation() - 90f) > 0.1f) child.setRotation(90f);
                    float targetCenterX = cw - (5f * density);
                    float targetCenterY = ch * 0.5f;
                    float curCenterX = child.getLeft() + px;
                    float curCenterY = child.getTop() + py;
                    float tx = targetCenterX - curCenterX;
                    float ty = targetCenterY - curCenterY;
                    if (Math.abs(child.getTranslationX() - tx) > 0.5f) child.setTranslationX(tx);
                    if (Math.abs(child.getTranslationY() - ty) > 0.5f) child.setTranslationY(ty);
                } else {
                    if (Math.abs(child.getRotation()) > 0.1f) child.setRotation(0f);
                    if (Math.abs(child.getTranslationX()) > 0.5f) child.setTranslationX(0f);
                    if (Math.abs(child.getTranslationY()) > 0.5f) child.setTranslationY(0f);
                }
                break;
            }
        }
    }
}
