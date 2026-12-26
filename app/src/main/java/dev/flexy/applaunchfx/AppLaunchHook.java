package dev.flexy.applaunchfx;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.ActivityOptions;
import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

public final class AppLaunchHook {
    private static final long LAUNCH_WINDOW_MS = 450L;
    private static final long MIN_TARGET_DUR_MS = 120L;
    private static final long MAX_TARGET_DUR_MS = 700L;

    private static volatile boolean installed = false;
    private static volatile long lastIconTapMs = 0L;
    private static volatile WeakReference<Context> lastContextRef = new WeakReference<>(null);
    private static final WeakHashMap<View, Long> lastIconAnimMs = new WeakHashMap<>();

    private static final ThreadLocal<Boolean> inAnimatorHook = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    public static void install(ClassLoader cl) {
        if (installed) return;
        synchronized (AppLaunchHook.class) {
            if (installed) return;
            installed = true;

            hookIconPerformClick();
            hookActivityOptions();
            hookAnimators();
        }
    }

    private static void hookIconPerformClick() {
        try {
            XposedHelpers.findAndHookMethod(View.class, "performClick", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        View v = (View) param.thisObject;
                        if (v == null || !isLauncherIconView(v)) return;
                        Context ctx = v.getContext();
                        if (ctx != null) {
                            lastContextRef = new WeakReference<>(ctx.getApplicationContext() != null
                                    ? ctx.getApplicationContext() : ctx);
                        }
                        Settings cfg = RemoteSettings.get(ctx);
                        if (!cfg.enabled) return;

                        lastIconTapMs = SystemClock.uptimeMillis();
                        if (cfg.iconFeedback) {
                            triggerIconTapAnim(v, cfg);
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

                    lastIconTapMs = SystemClock.uptimeMillis();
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
                    if (cfg.style == Settings.STYLE_SLIDE_ZOOM && source != null) {
                        float density = source.getResources().getDisplayMetrics().density;
                        dy += Math.round(10f * density);
                    }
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

    private static void hookAnimators() {
        XC_MethodHook durationHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(inAnimatorHook.get())) return;
                try {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastIconTapMs > LAUNCH_WINDOW_MS) return;

                    long origDur = (Long) param.args[0];
                    if (origDur < MIN_TARGET_DUR_MS || origDur > MAX_TARGET_DUR_MS) return;

                    Settings cfg = RemoteSettings.get(lastContextRef.get());
                    if (!cfg.enabled || !cfg.windowTransition) return;

                    long scaled = computeDuration(origDur, cfg);
                    param.args[0] = scaled;
                    param.setObjectExtra("alfx_apply", cfg);
                } catch (Throwable ignored) {
                }
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(inAnimatorHook.get())) return;
                try {
                    Object extra = param.getObjectExtra("alfx_apply");
                    if (!(extra instanceof Settings)) return;
                    Settings cfg = (Settings) extra;
                    if (!(param.thisObject instanceof Animator)) return;

                    inAnimatorHook.set(Boolean.TRUE);
                    try {
                        ((Animator) param.thisObject).setInterpolator(buildInterpolator(cfg));
                    } finally {
                        inAnimatorHook.set(Boolean.FALSE);
                    }
                } catch (Throwable ignored) {
                }
            }
        };

        try {
            XposedHelpers.findAndHookMethod(ValueAnimator.class, "setDuration", long.class, durationHook);
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: hook ValueAnimator.setDuration failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(AnimatorSet.class, "setDuration", long.class, durationHook);
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: hook AnimatorSet.setDuration failed: " + t);
        }
    }

    private static boolean isLauncherIconView(View v) {
        if (v == null) return false;
        String name = v.getClass().getName();
        return name.contains("IconView")
                || name.contains("AppIcon")
                || name.contains("Shortcut")
                || name.contains("BubbleTextView");
    }

    private static void triggerIconTapAnim(final View v, final Settings cfg) {
        try {
            long now = SystemClock.uptimeMillis();
            synchronized (lastIconAnimMs) {
                Long prev = lastIconAnimMs.get(v);
                if (prev != null && now - prev < 150L) return;
                lastIconAnimMs.put(v, now);
            }
            animateIconTap(v, cfg);
        } catch (Throwable ignored) {
        }
    }

    public static long computeDuration(long baseMs, Settings cfg) {
        if (cfg == null) return baseMs;
        float styleMult;
        switch (cfg.style) {
            case Settings.STYLE_HYPEROS_SPRING:
                styleMult = 0.88f;
                break;
            case Settings.STYLE_IOS_FLUID:
                styleMult = 1.00f;
                break;
            case Settings.STYLE_ULTRA_SNAPPY:
                styleMult = 0.60f;
                break;
            case Settings.STYLE_CINEMA_FADE:
                styleMult = 1.18f;
                break;
            case Settings.STYLE_ELASTIC_POP:
                styleMult = 1.05f;
                break;
            case Settings.STYLE_SLIDE_ZOOM:
                styleMult = 0.94f;
                break;
            default:
                styleMult = 1.00f;
                break;
        }
        long scaled = Math.round(baseMs * styleMult * (cfg.speedPercent / 100f));
        return Math.max(70L, Math.min(1100L, scaled));
    }

    public static TimeInterpolator buildInterpolator(Settings cfg) {
        if (cfg == null) return new DecelerateInterpolator(2.0f);
        float b = cfg.bounce / 100f; // 0..1
        switch (cfg.style) {
            case Settings.STYLE_HYPEROS_SPRING:
                if (b > 0.08f) {
                    return new OvershootInterpolator(0.45f + b * 1.15f);
                }
                return new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
            case Settings.STYLE_IOS_FLUID:
                return new PathInterpolator(0.20f, 0.92f, 0.25f, 1.0f);
            case Settings.STYLE_ULTRA_SNAPPY:
                return new DecelerateInterpolator(2.4f);
            case Settings.STYLE_CINEMA_FADE:
                return new PathInterpolator(0.16f, 0.88f, 0.32f, 1.0f);
            case Settings.STYLE_ELASTIC_POP:
                return new OvershootInterpolator(0.95f + b * 1.75f);
            case Settings.STYLE_SLIDE_ZOOM:
                if (b > 0.25f) {
                    return new OvershootInterpolator(0.30f + b * 0.85f);
                }
                return new PathInterpolator(0.18f, 0.95f, 0.28f, 1.0f);
            default:
                return new DecelerateInterpolator(2.0f);
        }
    }

    public static void animateIconTap(final View icon, final Settings cfg) {
        if (icon == null || cfg == null) return;
        try {
            icon.animate().cancel();
            resetView(icon);

            float density = icon.getResources().getDisplayMetrics().density;
            float b = cfg.bounce / 100f;
            long pressDur = Math.max(45L, Math.round(65L * (cfg.speedPercent / 100f)));
            long releaseDur = Math.max(95L, computeDuration(210L, cfg));

            float pressScale;
            float liftY = 0f;
            TimeInterpolator releaseInterp;

            switch (cfg.style) {
                case Settings.STYLE_HYPEROS_SPRING:
                    pressScale = 0.86f;
                    releaseInterp = new OvershootInterpolator(0.9f + b * 1.3f);
                    break;
                case Settings.STYLE_IOS_FLUID:
                    pressScale = 0.90f;
                    releaseInterp = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
                    break;
                case Settings.STYLE_ULTRA_SNAPPY:
                    pressScale = 0.91f;
                    pressDur = 38L;
                    releaseDur = Math.max(75L, Math.round(releaseDur * 0.7f));
                    releaseInterp = new DecelerateInterpolator(2.4f);
                    break;
                case Settings.STYLE_CINEMA_FADE:
                    pressScale = 0.92f;
                    releaseInterp = new PathInterpolator(0.16f, 0.88f, 0.32f, 1.0f);
                    break;
                case Settings.STYLE_ELASTIC_POP:
                    pressScale = 0.80f;
                    releaseInterp = new OvershootInterpolator(1.4f + b * 1.8f);
                    break;
                case Settings.STYLE_SLIDE_ZOOM:
                    pressScale = 0.88f;
                    liftY = -5f * density;
                    releaseInterp = new OvershootInterpolator(0.6f + b * 0.9f);
                    break;
                default:
                    pressScale = 0.88f;
                    releaseInterp = new OvershootInterpolator(0.8f + b);
                    break;
            }

            final long fReleaseDur = releaseDur;
            final TimeInterpolator fReleaseInterp = releaseInterp;

            icon.animate()
                    .scaleX(pressScale)
                    .scaleY(pressScale)
                    .translationY(liftY)
                    .alpha(cfg.style == Settings.STYLE_CINEMA_FADE ? 0.78f : 0.94f)
                    .setDuration(pressDur)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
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
                                        .alpha(1f)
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

    public static void animateMockAppLaunch(final View icon, final View appCard, final Settings cfg) {
        if (appCard == null || cfg == null) return;
        try {
            if (icon != null && cfg.iconFeedback) {
                animateIconTap(icon, cfg);
            }

            appCard.animate().cancel();
            resetView(appCard);
            appCard.setVisibility(View.VISIBLE);

            float density = appCard.getResources().getDisplayMetrics().density;
            float startScale = cfg.scaleStart / 100f;
            long openDur = computeDuration(310L, cfg);
            TimeInterpolator interp = buildInterpolator(cfg);

            float startAlpha = 0.20f;
            float startTransY = 0f;

            switch (cfg.style) {
                case Settings.STYLE_HYPEROS_SPRING:
                    startAlpha = 0.25f;
                    startTransY = 12f * density;
                    break;
                case Settings.STYLE_IOS_FLUID:
                    startAlpha = 0.15f;
                    startTransY = 6f * density;
                    break;
                case Settings.STYLE_ULTRA_SNAPPY:
                    startAlpha = 0.55f;
                    startTransY = 4f * density;
                    break;
                case Settings.STYLE_CINEMA_FADE:
                    startAlpha = 0.0f;
                    startTransY = 8f * density;
                    break;
                case Settings.STYLE_ELASTIC_POP:
                    startAlpha = 0.18f;
                    startTransY = 10f * density;
                    break;
                case Settings.STYLE_SLIDE_ZOOM:
                    startAlpha = 0.10f;
                    startTransY = 38f * density;
                    break;
                default:
                    break;
            }

            if (!cfg.windowTransition) {
                startScale = 0.95f;
                startAlpha = 0.6f;
                startTransY = 0f;
                openDur = 160L;
                interp = new DecelerateInterpolator(1.8f);
            }

            appCard.setScaleX(startScale);
            appCard.setScaleY(startScale);
            appCard.setAlpha(startAlpha);
            appCard.setTranslationY(startTransY);

            final float fEndScale = Math.min(0.92f, startScale);
            final float fEndTransY = startTransY * 0.7f;
            final long closeDur = Math.max(110L, Math.round(openDur * 0.78f));

            appCard.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(openDur)
                    .setInterpolator(interp)
                    .setListener(new AnimatorListenerAdapter() {
                        private boolean cancelled = false;

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            cancelled = true;
                        }

                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (cancelled) return;
                            appCard.postDelayed(() -> {
                                try {
                                    appCard.animate()
                                            .scaleX(fEndScale)
                                            .scaleY(fEndScale)
                                            .alpha(0f)
                                            .translationY(fEndTransY)
                                            .setDuration(closeDur)
                                            .setInterpolator(new DecelerateInterpolator(2.0f))
                                            .setListener(new AnimatorListenerAdapter() {
                                                @Override
                                                public void onAnimationEnd(Animator a) {
                                                    appCard.setVisibility(View.INVISIBLE);
                                                    resetView(appCard);
                                                }

                                                @Override
                                                public void onAnimationCancel(Animator a) {
                                                    appCard.setVisibility(View.INVISIBLE);
                                                    resetView(appCard);
                                                }
                                            })
                                            .start();
                                } catch (Throwable ignored) {
                                    appCard.setVisibility(View.INVISIBLE);
                                    resetView(appCard);
                                }
                            }, 520L);
                        }
                    })
                    .start();
        } catch (Throwable ignored) {
            appCard.setVisibility(View.INVISIBLE);
            resetView(appCard);
        }
    }

    private static void resetView(View v) {
        if (v == null) return;
        try {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setAlpha(1f);
            v.setTranslationY(0f);
        } catch (Throwable ignored) {
        }
    }
}
