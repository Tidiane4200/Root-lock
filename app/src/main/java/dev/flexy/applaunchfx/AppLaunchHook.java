package dev.flexy.applaunchfx;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.app.ActivityOptions;
import android.content.Context;
import android.os.SystemClock;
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
    private static volatile boolean installed = false;
    private static volatile long lastOverlayLaunchMs = 0L;
    private static volatile WeakReference<Context> lastContextRef = new WeakReference<>(null);
    private static final WeakHashMap<View, Long> lastIconAnimMs = new WeakHashMap<>();

    public static void install(ClassLoader cl) {
        if (installed) return;
        synchronized (AppLaunchHook.class) {
            if (installed) return;
            installed = true;

            hookIconPerformClick();
            hookActivityOptions();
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
                        if (!cfg.enabled) return;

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
                    if (!cfg.enabled) return;

                    // Fallback trigger if an icon launched via gesture/shortcut bypassing performClick
                    if (source != null) {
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

    private static boolean isLauncherAppIconView(View v) {
        if (v == null) return false;
        String name = v.getClass().getName();
        // Exclude folder icons so FolderFlow owns folder interactions cleanly
        if (name.contains("Folder")) return false;
        return name.contains("IconView")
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
            resetView(icon);

            float density = icon.getResources().getDisplayMetrics().density;
            float b = cfg.bounce / 100f;
            long pressDur = Math.max(40L, Math.round(62L * (cfg.speedPercent / 100f)));
            long releaseDur = Math.max(105L, computeDuration(220L, cfg));

            float pressScale;
            float liftY = 0f;
            float spinDeg = 0f;
            TimeInterpolator releaseInterp;

            switch (cfg.style) {
                case Settings.STYLE_PORTAL_RIPPLE:
                    pressScale = 0.84f;
                    releaseInterp = new OvershootInterpolator(1.0f + b * 1.4f);
                    break;
                case Settings.STYLE_VORTEX_BLOOM:
                    pressScale = 0.82f;
                    spinDeg = -9f;
                    releaseInterp = new OvershootInterpolator(1.1f + b * 1.5f);
                    break;
                case Settings.STYLE_WARP_TUNNEL:
                    pressScale = 0.78f;
                    releaseInterp = new PathInterpolator(0.20f, 1.0f, 0.30f, 1.0f);
                    break;
                case Settings.STYLE_LIQUID_SPLASH:
                    pressScale = 0.80f;
                    releaseInterp = new OvershootInterpolator(1.35f + b * 1.65f);
                    break;
                case Settings.STYLE_PRISM_BURST:
                    pressScale = 0.86f;
                    liftY = -4f * density;
                    releaseInterp = new OvershootInterpolator(0.95f + b * 1.25f);
                    break;
                case Settings.STYLE_HYPEROS_KINETIC:
                default:
                    pressScale = 0.85f;
                    liftY = -5f * density;
                    releaseInterp = new OvershootInterpolator(1.15f + b * 1.45f);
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
