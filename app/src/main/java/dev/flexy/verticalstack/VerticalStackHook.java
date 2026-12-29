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
                resetChild(rv.getChildAt(i));
            }
            return;
        }

        int w = rv.getMeasuredWidth();
        int h = rv.getMeasuredHeight();
        if (w <= 0 || h <= 0) return;

        // Clip children cleanly inside the widget bounds during vertical transitions
        if (cfg.verticalMode) {
            if (!rv.getClipChildren()) rv.setClipChildren(true);
            if (!rv.getClipToPadding()) rv.setClipToPadding(true);
        }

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
        float cameraDist = 11000f * density;
        float intensity = cfg.intensity / 100f;

        for (int i = 0; i < count; i++) {
            View child = rv.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE || child.getMeasuredWidth() <= 0) {
                continue;
            }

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

            // Off-screen pages (do not hide prematurely at 1.0f during wrap-around)
            if (absP > 1.02f) {
                if (cfg.verticalMode) {
                    child.setAlpha(0f);
                    child.setTranslationX(scrollX - ps);
                    child.setTranslationY(p > 0f ? h * 2f : -h * 2f);
                    child.setScaleX(1f);
                    child.setScaleY(1f);
                    child.setRotationX(0f);
                    child.setRotationY(0f);
                    child.setRotation(0f);
                } else {
                    resetChild(child);
                }
                continue;
            }

            float clampedP = Math.max(-1f, Math.min(1f, p));
            float clampedAbs = Math.min(1f, absP);
            float cw = child.getMeasuredWidth();
            float ch = child.getMeasuredHeight();

            child.setCameraDistance(cameraDist);
            child.setPivotX(cw * 0.5f);
            child.setPivotY(ch * 0.5f);
            child.setRotation(0f);
            child.setRotationY(0f);
            child.setRotationX(0f);
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setAlpha(1f);

            if (cfg.verticalMode) {
                // Exact horizontal cancellation: drawnX = (child.left - scrollX) + (scrollX - ps) = child.left - ps
                float cancelX = scrollX - ps;
                child.setTranslationX(cancelX);
                child.setTranslationY(clampedP * h);

                switch (cfg.style) {
                    case Settings.STYLE_IOS_STACK: {
                        float scale = 1f - (0.11f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.75f, scale));
                        child.setScaleY(Math.max(0.75f, scale));
                        child.setTranslationY(clampedP * h * 0.95f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.15f, 1f - 0.55f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_BARREL_3D: {
                        float angle = -clampedP * 42f * intensity;
                        child.setRotationX(Math.max(-75f, Math.min(75f, angle)));
                        float scale = 1f - (0.14f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.72f, scale));
                        child.setScaleY(Math.max(0.72f, scale));
                        child.setTranslationY(clampedP * h * 0.88f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.1f, 1f - 0.65f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_DEPTH_DECK: {
                        if (clampedP <= 0f) {
                            float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                            float scale = 1f - (0.16f * intensity * ease);
                            child.setScaleX(Math.max(0.7f, scale));
                            child.setScaleY(Math.max(0.7f, scale));
                            child.setTranslationY(clampedP * h * 0.25f);
                            if (cfg.fade) {
                                child.setAlpha(Math.max(0.30f, 1f - 0.70f * ease));
                            }
                        } else {
                            child.setTranslationY(clampedP * h);
                            child.setScaleX(1f);
                            child.setScaleY(1f);
                            child.setAlpha(1f);
                        }
                        break;
                    }
                    case Settings.STYLE_CUBE_3D: {
                        float angle = -clampedP * 68f * intensity;
                        child.setPivotY(clampedP < 0f ? ch : 0f);
                        child.setRotationX(Math.max(-88f, Math.min(88f, angle)));
                        child.setTranslationY(clampedP * h);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.15f, 1f - 0.5f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_FLIP_3D: {
                        float angle = -clampedP * 180f;
                        child.setTranslationY(0f);
                        child.setRotationX(Math.max(-90f, Math.min(90f, angle)));
                        float scale = 1f - (0.10f * clampedAbs);
                        child.setScaleX(scale);
                        child.setScaleY(scale);
                        child.setAlpha(clampedAbs >= 0.5f ? 0f : 1f - clampedAbs * 0.5f);
                        break;
                    }
                    case Settings.STYLE_ACCORDION: {
                        child.setPivotY(clampedP < 0f ? 0f : ch);
                        float sy = Math.max(0.05f, 1f - clampedAbs * Math.min(1.1f, intensity));
                        child.setScaleY(sy);
                        child.setTranslationY(0f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.1f, 1f - 0.5f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_PARALLAX_ZOOM: {
                        float scale = 1f - (0.24f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.6f, scale));
                        child.setScaleY(Math.max(0.6f, scale));
                        child.setTranslationY(clampedP * h * 0.78f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.05f, 1f - 0.8f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_CLEAN_SLIDE:
                    default: {
                        child.setTranslationY(clampedP * h);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.35f, 1f - 0.35f * clampedAbs));
                        }
                        break;
                    }
                }
            } else {
                // Horizontal mode: keep native horizontal scroll, apply all 8 animations horizontally
                child.setTranslationX(0f);
                child.setTranslationY(0f);

                switch (cfg.style) {
                    case Settings.STYLE_IOS_STACK: {
                        float scale = 1f - (0.11f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.75f, scale));
                        child.setScaleY(Math.max(0.75f, scale));
                        child.setTranslationX(-clampedP * w * 0.05f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.15f, 1f - 0.55f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_BARREL_3D: {
                        float angle = clampedP * 42f * intensity;
                        child.setRotationY(Math.max(-75f, Math.min(75f, angle)));
                        float scale = 1f - (0.14f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.72f, scale));
                        child.setScaleY(Math.max(0.72f, scale));
                        child.setTranslationX(-clampedP * w * 0.12f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.1f, 1f - 0.65f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_DEPTH_DECK: {
                        if (clampedP <= 0f) {
                            float ease = clampedAbs * clampedAbs * (3f - 2f * clampedAbs);
                            float scale = 1f - (0.16f * intensity * ease);
                            child.setScaleX(Math.max(0.7f, scale));
                            child.setScaleY(Math.max(0.7f, scale));
                            child.setTranslationX(-clampedP * pageSpan * 0.75f);
                            if (cfg.fade) {
                                child.setAlpha(Math.max(0.30f, 1f - 0.70f * ease));
                            }
                        } else {
                            child.setTranslationX(0f);
                            child.setScaleX(1f);
                            child.setScaleY(1f);
                            child.setAlpha(1f);
                        }
                        break;
                    }
                    case Settings.STYLE_CUBE_3D: {
                        float angle = clampedP * 68f * intensity;
                        child.setPivotX(clampedP < 0f ? cw : 0f);
                        child.setRotationY(Math.max(-88f, Math.min(88f, angle)));
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.15f, 1f - 0.5f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_FLIP_3D: {
                        float angle = clampedP * 180f;
                        child.setTranslationX(-clampedP * pageSpan);
                        child.setRotationY(Math.max(-90f, Math.min(90f, angle)));
                        float scale = 1f - (0.10f * clampedAbs);
                        child.setScaleX(scale);
                        child.setScaleY(scale);
                        child.setAlpha(clampedAbs >= 0.5f ? 0f : 1f - clampedAbs * 0.5f);
                        break;
                    }
                    case Settings.STYLE_ACCORDION: {
                        child.setPivotX(clampedP < 0f ? cw : 0f);
                        float sx = Math.max(0.05f, 1f - clampedAbs * Math.min(1.1f, intensity));
                        child.setScaleX(sx);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.1f, 1f - 0.5f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_PARALLAX_ZOOM: {
                        float scale = 1f - (0.24f * intensity * clampedAbs);
                        child.setScaleX(Math.max(0.6f, scale));
                        child.setScaleY(Math.max(0.6f, scale));
                        child.setTranslationX(-clampedP * w * 0.22f);
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.05f, 1f - 0.8f * clampedAbs));
                        }
                        break;
                    }
                    case Settings.STYLE_CLEAN_SLIDE:
                    default: {
                        if (cfg.fade) {
                            child.setAlpha(Math.max(0.35f, 1f - 0.35f * clampedAbs));
                        }
                        break;
                    }
                }
            }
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
        if (child.getRotationX() != 0f) child.setRotationX(0f);
        if (child.getRotationY() != 0f) child.setRotationY(0f);
        if (child.getRotation() != 0f) child.setRotation(0f);
        if (child.getAlpha() != 1f) child.setAlpha(1f);
    }

    private static void updateIndicatorOrientation(ViewGroup container) {
        Settings cfg = RemoteSettings.get(container.getContext());
        int cw = container.getMeasuredWidth();
        int ch = container.getMeasuredHeight();
        if (cw <= 0 || ch <= 0) return;

        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child == null) continue;
            String name = child.getClass().getSimpleName();
            if (name.contains("PageIndicator")) {
                if (cfg.enabled && cfg.verticalMode && cfg.verticalIndicator) {
                    container.setClipChildren(false);
                    container.setClipToPadding(false);
                    float density = container.getResources().getDisplayMetrics().density;
                    child.setPivotX(child.getMeasuredWidth() * 0.5f);
                    child.setPivotY(child.getMeasuredHeight() * 0.5f);
                    child.setRotation(90f);
                    float targetCenterX = cw - (2f * density);
                    float targetCenterY = ch * 0.5f;
                    float curCenterX = child.getLeft() + child.getMeasuredWidth() * 0.5f;
                    float curCenterY = child.getTop() + child.getMeasuredHeight() * 0.5f;
                    child.setTranslationX(targetCenterX - curCenterX);
                    child.setTranslationY(targetCenterY - curCenterY);
                } else {
                    child.setRotation(0f);
                    child.setTranslationX(0f);
                    child.setTranslationY(0f);
                }
                break;
            }
        }
    }
}
