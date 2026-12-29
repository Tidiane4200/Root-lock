package dev.flexy.applaunchfx;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.app.ActivityOptions;
import android.content.Context;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

public final class AppLaunchHook {
    private static final String HONEYSPACE_ICON_CLASS = "com.honeyspace.ui.common.iconview.IconViewImpl";
    private static final float MAX_TAP_TRAVEL_DP = 14f;
    private static final long MAX_TAP_DURATION_MS = 400L;

    private static volatile boolean installed = false;
    private static volatile long lastOverlayLaunchMs = 0L;
    private static volatile WeakReference<Context> lastContextRef = new WeakReference<>(null);
    private static final WeakHashMap<View, Long> lastIconAnimMs = new WeakHashMap<>();
    private static final WeakHashMap<View, TapState> tapStates = new WeakHashMap<>();

    private static final class TapState {
        float downX;
        float downY;
        long downTimeMs;
        boolean moved;
        boolean pressedAnimApplied;
    }

    public static void install(ClassLoader cl) {
        if (installed) return;
        synchronized (AppLaunchHook.class) {
            if (installed) return;
            installed = true;

            hookIconDispatchTouch(cl);
            hookIconPerformClick();
            hookActivityOptions();
        }
    }

    private static void hookIconDispatchTouch(ClassLoader cl) {
        Class<?> iconCls = (cl != null)
                ? XposedHelpers.findClassIfExists(HONEYSPACE_ICON_CLASS, cl)
                : null;

        XC_MethodHook touchHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View v = (View) param.thisObject;
                    MotionEvent ev = (MotionEvent) param.args[0];
                    if (v == null || ev == null) return;
                    if (!isLauncherAppIconView(v)) return;
                    handleIconTouch(v, ev);
                } catch (Throwable ignored) {
                }
            }
        };

        boolean hookedSpecific = false;
        if (iconCls != null) {
            try {
                // Only hook directly on IconViewImpl if it declares dispatchTouchEvent;
                // otherwise walk up or fall back to View.dispatchTouchEvent so Xposed never misses it.
                iconCls.getDeclaredMethod("dispatchTouchEvent", MotionEvent.class);
                XposedHelpers.findAndHookMethod(iconCls, "dispatchTouchEvent", MotionEvent.class, touchHook);
                hookedSpecific = true;
                XposedBridge.log("AppLaunchFX: hooked IconViewImpl");
            } catch (NoSuchMethodException ignored) {
                // IconViewImpl inherits dispatchTouchEvent from View/ViewGroup — hook View.class below
            } catch (Throwable t) {
                XposedBridge.log("AppLaunchFX: direct IconViewImpl hook err: " + t);
            }
        }

        if (!hookedSpecific) {
            try {
                XposedHelpers.findAndHookMethod(View.class, "dispatchTouchEvent", MotionEvent.class, touchHook);
                if (iconCls != null) {
                    XposedBridge.log("AppLaunchFX: hooked IconViewImpl");
                } else {
                    XposedBridge.log("AppLaunchFX: hooked View.dispatchTouchEvent (fallback)");
                }
            } catch (Throwable t) {
                XposedBridge.log("AppLaunchFX: hook dispatchTouchEvent failed: " + t);
            }
        }
    }

    private static void handleIconTouch(View v, MotionEvent ev) {
        int action = ev.getActionMasked();
        Context ctx = v.getContext();
        if (ctx != null) {
            lastContextRef = new WeakReference<>(ctx.getApplicationContext() != null
                    ? ctx.getApplicationContext() : ctx);
        }

        if (action == MotionEvent.ACTION_DOWN) {
            TapState st = new TapState();
            st.downX = ev.getRawX();
            st.downY = ev.getRawY();
            st.downTimeMs = SystemClock.uptimeMillis();
            st.moved = false;
            st.pressedAnimApplied = false;

            Settings cfg = RemoteSettings.get(ctx);
            if (cfg != null && cfg.enabled && cfg.iconFeedback) {
                st.pressedAnimApplied = true;
                applyPressAnticipation(v, cfg);
            }
            synchronized (tapStates) {
                tapStates.put(v, st);
            }
            return;
        }

        TapState st;
        synchronized (tapStates) {
            st = tapStates.get(v);
        }
        if (st == null) return;

        if (action == MotionEvent.ACTION_MOVE) {
            if (!st.moved) {
                float density = v.getResources().getDisplayMetrics().density;
                float maxTravelPx = MAX_TAP_TRAVEL_DP * density;
                float dx = ev.getRawX() - st.downX;
                float dy = ev.getRawY() - st.downY;
                if ((dx * dx + dy * dy) > (maxTravelPx * maxTravelPx)) {
                    st.moved = true;
                    if (st.pressedAnimApplied) {
                        st.pressedAnimApplied = false;
                        restorePressAnticipation(v);
                    }
                }
            }
            return;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            synchronized (tapStates) {
                tapStates.remove(v);
            }
            if (st.pressedAnimApplied) {
                restorePressAnticipation(v);
            }
            return;
        }

        if (action == MotionEvent.ACTION_UP) {
            synchronized (tapStates) {
                tapStates.remove(v);
            }
            long elapsed = SystemClock.uptimeMillis() - st.downTimeMs;
            float density = v.getResources().getDisplayMetrics().density;
            float maxTravelPx = MAX_TAP_TRAVEL_DP * density;
            float dx = ev.getRawX() - st.downX;
            float dy = ev.getRawY() - st.downY;
            boolean withinTravel = !st.moved && (dx * dx + dy * dy) <= (maxTravelPx * maxTravelPx);

            if (withinTravel && elapsed < MAX_TAP_DURATION_MS) {
                Settings cfg = RemoteSettings.get(ctx);
                if (cfg != null && cfg.enabled) {
                    if (cfg.windowTransition) {
                        triggerLaunchOverlay(v, cfg);
                    }
                    if (cfg.iconFeedback) {
                        triggerIconTapAnim(v, cfg);
                    }
                    return;
                }
            }
            if (st.pressedAnimApplied) {
                restorePressAnticipation(v);
            }
        }
    }

    private static void applyPressAnticipation(final View icon, final Settings cfg) {
        try {
            long dur = Math.max(36L, Math.round(52L * (cfg.speedPercent / 100f)));
            icon.animate().cancel();
            icon.animate()
                    .scaleX(0.91f)
                    .scaleY(0.91f)
                    .setDuration(dur)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .setListener(null)
                    .start();
        } catch (Throwable ignored) {
        }
    }

    private static void restorePressAnticipation(final View icon) {
        try {
            icon.animate().cancel();
            icon.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .rotation(0f)
                    .setDuration(110L)
                    .setInterpolator(new DecelerateInterpolator(1.5f))
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            resetView(icon);
                        }
                    })
                    .start();
        } catch (Throwable ignored) {
            resetView(icon);
        }
    }

    private static void hookIconPerformClick() {
        try {
            XposedHelpers.findAndHookMethod(View.class, "performClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        View v = (View) param.thisObject;
                        if (v == null || !isLauncherAppIconView(v)) return;
                        Context ctx = v.getContext();
                        if (ctx != null) {
                            lastContextRef = new WeakReference<>(ctx.getApplicationContext() != null
                                    ? ctx.getApplicationContext() : ctx);
                        }
                        Settings cfg = RemoteSettings.get(ctx);
                        if (cfg == null || !cfg.enabled) return;

                        if (cfg.iconFeedback) {
                            triggerIconTapAnim(v, cfg);
                        }
                        if (cfg.windowTransition) {
                            triggerLaunchOverlay(v, cfg);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: hook performClick failed: " + t);
        }
    }

    private static void hookActivityOptions() {
        XC_MethodHook scaleOptionsHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    View source = (View) param.args[0];
                    Context ctx = source != null ? source.getContext() : lastContextRef.get();
                    if (ctx != null) {
                        lastContextRef = new WeakReference<>(ctx.getApplicationContext() != null
                                ? ctx.getApplicationContext() : ctx);
                    }
                    Settings cfg = RemoteSettings.get(ctx);
                    if (cfg == null || !cfg.enabled) return;

                    // Fallback trigger if an icon launched via gesture/shortcut bypassing touch/click
                    if (source != null && !isFolderView(source)) {
                        if (cfg.iconFeedback) {
                            triggerIconTapAnim(source, cfg);
                        }
                        if (cfg.windowTransition) {
                            triggerLaunchOverlay(source, cfg);
                        }
                    }

                    if (!cfg.windowTransition) return;

                    int startX = (Integer) param.args[1];
                    int startY = (Integer) param.args[2];
                    int width = (Integer) param.args[3];
                    int height = (Integer) param.args[4];
                    if (width <= 0 || height <= 0) return;

                    float scaleFactor = cfg.scaleStart / 100f;
                    int newW = Math.max(1, Math.round(width * scaleFactor));
                    int newH = Math.max(1, Math.round(height * scaleFactor));
                    int dx = (width - newW) / 2;
                    int dy = (height - newH) / 2;
                    param.args[1] = startX + dx;
                    param.args[2] = startY + dy;
                    param.args[3] = newW;
                    param.args[4] = newH;
                } catch (Throwable ignored) {
                }
            }
        };

        try {
            XposedHelpers.findAndHookMethod(
                    ActivityOptions.class,
                    "makeScaleUpAnimation",
                    View.class, int.class, int.class, int.class, int.class,
                    scaleOptionsHook);
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: hook makeScaleUpAnimation failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    ActivityOptions.class,
                    "makeClipRevealAnimation",
                    View.class, int.class, int.class, int.class, int.class,
                    scaleOptionsHook);
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: hook makeClipRevealAnimation failed: " + t);
        }
    }

    private static boolean isFolderView(View v) {
        if (v == null) return false;
        String name = v.getClass().getName();
        return name.contains("Folder") || name.contains("folder");
    }

    private static boolean isLauncherAppIconView(View v) {
        if (v == null) return false;
        String name = v.getClass().getName();
        // Exclude folder icons so FolderFlow owns folder interactions cleanly
        if (name.contains("Folder") || name.contains("folder")) return false;
        return HONEYSPACE_ICON_CLASS.equals(name)
                || name.contains("IconView")
                || name.contains("AppIcon")
                || name.contains("Shortcut")
                || name.contains("BubbleTextView");
    }

    private static void triggerLaunchOverlay(final View source, final Settings cfg) {
        try {
            long now = SystemClock.uptimeMillis();
            if (now - lastOverlayLaunchMs < 180L) return;
            lastOverlayLaunchMs = now;
            LaunchFxOverlayView.playOnWindow(source, cfg);
        } catch (Throwable ignored) {
        }
    }

    private static void triggerIconTapAnim(final View v, final Settings cfg) {
        try {
            long now = SystemClock.uptimeMillis();
            synchronized (lastIconAnimMs) {
                Long prev = lastIconAnimMs.get(v);
                if (prev != null && now - prev < 180L) return;
                lastIconAnimMs.put(v, now);
            }
            animateIconTap(v, cfg);
        } catch (Throwable ignored) {
        }
    }

    public static long computeDuration(long baseMs, Settings cfg) {
        if (cfg == null) return baseMs;
        long scaled = Math.round(baseMs * (cfg.speedPercent / 100f));
        return Math.max(80L, Math.min(900L, scaled));
    }

    public static void animateIconTap(final View icon, final Settings cfg) {
        if (icon == null || cfg == null) return;
        try {
            icon.animate().cancel();

            float density = icon.getResources().getDisplayMetrics().density;
            float b = cfg.bounce / 100f;
            long pressDur = Math.max(36L, Math.round(52L * (cfg.speedPercent / 100f)));
            long releaseDur = Math.max(105L, computeDuration(210L, cfg));

            float pressScale;
            float liftY = 0f;
            float spinDeg = 0f;
            TimeInterpolator releaseInterp;

            switch (cfg.style) {
                case Settings.STYLE_PORTAL_RIPPLE:
                    pressScale = 0.86f;
                    releaseInterp = new OvershootInterpolator(1.0f + b * 1.4f);
                    break;
                case Settings.STYLE_VORTEX_BLOOM:
                    pressScale = 0.84f;
                    spinDeg = -8f;
                    releaseInterp = new OvershootInterpolator(1.1f + b * 1.45f);
                    break;
                case Settings.STYLE_WARP_TUNNEL:
                    pressScale = 0.82f;
                    releaseInterp = new PathInterpolator(0.20f, 1.0f, 0.30f, 1.0f);
                    break;
                case Settings.STYLE_LIQUID_SPLASH:
                    pressScale = 0.84f;
                    releaseInterp = new OvershootInterpolator(1.3f + b * 1.6f);
                    break;
                case Settings.STYLE_PRISM_BURST:
                    pressScale = 0.87f;
                    liftY = -4f * density;
                    releaseInterp = new OvershootInterpolator(0.95f + b * 1.25f);
                    break;
                case Settings.STYLE_HYPEROS_KINETIC:
                default:
                    pressScale = 0.86f;
                    liftY = -5f * density;
                    releaseInterp = new OvershootInterpolator(1.15f + b * 1.4f);
                    break;
            }

            final long fReleaseDur = releaseDur;
            final TimeInterpolator fReleaseInterp = releaseInterp;

            icon.animate()
                    .scaleX(pressScale)
                    .scaleY(pressScale)
                    .translationY(liftY)
                    .rotation(spinDeg)
                    .setDuration(pressDur)
                    .setInterpolator(new DecelerateInterpolator(1.7f))
                    .setListener(new AnimatorListenerAdapter() {
                        private boolean cancelled = false;

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            cancelled = true;
                            resetView(icon);
                        }

                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (cancelled) {
                                resetView(icon);
                                return;
                            }
                            try {
                                icon.animate()
                                        .scaleX(1f)
                                        .scaleY(1f)
                                        .translationY(0f)
                                        .rotation(0f)
                                        .setDuration(fReleaseDur)
                                        .setInterpolator(fReleaseInterp)
                                        .setListener(new AnimatorListenerAdapter() {
                                            @Override
                                            public void onAnimationEnd(Animator a) {
                                                resetView(icon);
                                            }

                                            @Override
                                            public void onAnimationCancel(Animator a) {
                                                resetView(icon);
                                            }
                                        })
                                        .start();
                            } catch (Throwable ignored) {
                                resetView(icon);
                            }
                        }
                    })
                    .start();
        } catch (Throwable ignored) {
            resetView(icon);
        }
    }

    /**
     * Live preview helper used by SettingsActivity: triggers both the elastic icon pop
     * and the exact same LaunchFxOverlayView inside the preview phone stage.
     */
    public static void playLivePreview(final View icon, final ViewGroup fxContainer, final Settings cfg) {
        if (cfg == null) return;
        try {
            if (icon != null && cfg.iconFeedback) {
                animateIconTap(icon, cfg);
            }
            if (fxContainer != null && cfg.windowTransition) {
                float cx = fxContainer.getWidth() * 0.5f;
                float cy = fxContainer.getHeight() * 0.58f;
                if (icon != null && icon.getWidth() > 0) {
                    int[] iconLoc = new int[2];
                    int[] stageLoc = new int[2];
                    icon.getLocationInWindow(iconLoc);
                    fxContainer.getLocationInWindow(stageLoc);
                    cx = (iconLoc[0] - stageLoc[0]) + icon.getWidth() * 0.5f;
                    cy = (iconLoc[1] - stageLoc[1]) + icon.getHeight() * 0.5f;
                }
                LaunchFxOverlayView.playInContainer(fxContainer, cx, cy, cfg);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void resetView(View v) {
        if (v == null) return;
        try {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationY(0f);
            v.setRotation(0f);
            v.setAlpha(1f);
        } catch (Throwable ignored) {
        }
    }
}
