package dev.flexy.folderflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

public final class FolderFlowHook {
    private static volatile boolean installed = false;
    private static final WeakHashMap<View, Long> lastAnimMs = new WeakHashMap<>();

    public static void install(ClassLoader cl) {
        if (installed) return;
        synchronized (FolderFlowHook.class) {
            if (installed) return;
            installed = true;
            try {
                XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.thisObject;
                            if (v == null || v.getVisibility() != View.VISIBLE) return;
                            if (!isFolderView(v)) return;
                            triggerFolderAnim(v);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log("FolderFlow: hook onAttachedToWindow failed: " + t);
            }

            try {
                XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.thisObject;
                            if (v == null) return;
                            int newVis = (Integer) param.args[0];
                            if (newVis == View.VISIBLE && v.getVisibility() != View.VISIBLE && isFolderView(v)) {
                                param.setObjectExtra("ff_trigger", Boolean.TRUE);
                            }
                        } catch (Throwable ignored) {
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (!Boolean.TRUE.equals(param.getObjectExtra("ff_trigger"))) return;
                            View v = (View) param.thisObject;
                            if (v != null && v.getVisibility() == View.VISIBLE) {
                                triggerFolderAnim(v);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log("FolderFlow: hook setVisibility failed: " + t);
            }
        }
    }

    private static boolean isFolderView(View v) {
        String name = v.getClass().getName();
        return name.contains("OpenFolder") || name.contains("FolderContainer");
    }

    private static void triggerFolderAnim(final View v) {
        try {
            Settings cfg = RemoteSettings.get(v.getContext());
            if (!cfg.enabled) return;

            long now = SystemClock.uptimeMillis();
            synchronized (lastAnimMs) {
                Long prev = lastAnimMs.get(v);
                if (prev != null && now - prev < 260L) return;
                lastAnimMs.put(v, now);
            }

            v.post(() -> {
                try {
                    if (v.getVisibility() == View.VISIBLE) {
                        animateFolderOpen(v, cfg);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void animateFolderOpen(final View target, final Settings cfg) {
        if (target == null || cfg == null) return;
        try {
            target.animate().cancel();
            resetTransforms(target);

            float density = target.getResources().getDisplayMetrics().density;
            float bounceFactor = cfg.bounce / 100f; // 0..1
            long dur = Math.max(120L, Math.min(700L, cfg.durationMs));
            TimeInterpolator interp = bounceFactor > 0.05f
                    ? new OvershootInterpolator(0.55f + bounceFactor * 1.45f)
                    : new DecelerateInterpolator(2.0f);

            final AnimatorListenerAdapter cleanReset = new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    resetTransforms(target);
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    resetTransforms(target);
                }
            };

            switch (cfg.style) {
                case Settings.STYLE_IOS_POP: {
                    target.setScaleX(0.72f);
                    target.setScaleY(0.72f);
                    target.setAlpha(0f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .setListener(cleanReset)
                            .start();
                    break;
                }
                case Settings.STYLE_WAVE_BLUR: {
                    target.setScaleX(0.86f);
                    target.setScaleY(0.92f);
                    target.setTranslationY(28f * density);
                    target.setAlpha(0f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .translationY(0f)
                            .alpha(1f)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .setListener(cleanReset)
                            .start();
                    break;
                }
                case Settings.STYLE_FLIP_3D: {
                    target.setCameraDistance(12000f * density);
                    target.setRotationY(-52f);
                    target.setRotationX(10f);
                    target.setScaleX(0.84f);
                    target.setScaleY(0.84f);
                    target.setAlpha(0.15f);
                    target.animate()
                            .rotationY(0f)
                            .rotationX(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(Math.round(dur * 1.1f))
                            .setInterpolator(interp)
                            .setListener(cleanReset)
                            .start();
                    break;
                }
                case Settings.STYLE_CASCADE_ZOOM: {
                    target.setScaleX(0.90f);
                    target.setScaleY(0.90f);
                    target.setAlpha(0.2f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(Math.round(dur * 0.85f))
                            .setInterpolator(new DecelerateInterpolator(1.8f))
                            .setListener(cleanReset)
                            .start();
                    animateCascadeChildren(target, dur, interp);
                    break;
                }
                case Settings.STYLE_DEPTH_RISE: {
                    target.setTranslationY(48f * density);
                    target.setScaleX(0.93f);
                    target.setScaleY(0.93f);
                    target.setAlpha(0f);
                    target.animate()
                            .translationY(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .setListener(cleanReset)
                            .start();
                    break;
                }
                case Settings.STYLE_STEALTH_SNAP:
                default: {
                    target.setScaleX(0.93f);
                    target.setScaleY(0.93f);
                    target.setAlpha(0.35f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(Math.max(120L, Math.round(dur * 0.62f)))
                            .setInterpolator(new DecelerateInterpolator(2.3f))
                            .setListener(cleanReset)
                            .start();
                    break;
                }
            }
        } catch (Throwable ignored) {
            resetTransforms(target);
        }
    }

    private static void animateCascadeChildren(View root, long dur, TimeInterpolator interp) {
        if (!(root instanceof ViewGroup)) return;
        List<View> items = new ArrayList<>();
        collectCascadeTargets((ViewGroup) root, items, 0);
        int limit = Math.min(items.size(), 16);
        for (int i = 0; i < limit; i++) {
            final View child = items.get(i);
            child.animate().cancel();
            child.setScaleX(0.66f);
            child.setScaleY(0.66f);
            child.setAlpha(0f);
            child.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setStartDelay(i * 18L)
                    .setDuration(Math.max(140L, Math.round(dur * 0.8f)))
                    .setInterpolator(interp)
                    .setListener(new AnimatorListenerAdapter() {
                        @Override
                        public void onAnimationEnd(Animator animation) {
                            resetTransforms(child);
                        }

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            resetTransforms(child);
                        }
                    })
                    .start();
        }
    }

    private static void collectCascadeTargets(ViewGroup group, List<View> out, int depth) {
        if (depth > 3 || out.size() >= 16) return;
        int count = group.getChildCount();
        for (int i = 0; i < count && out.size() < 16; i++) {
            View c = group.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 1 && depth < 2) {
                collectCascadeTargets((ViewGroup) c, out, depth + 1);
            } else {
                out.add(c);
            }
        }
    }

    private static void resetTransforms(View v) {
        if (v == null) return;
        try {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setRotation(0f);
            v.setRotationX(0f);
            v.setRotationY(0f);
            v.setAlpha(1f);
        } catch (Throwable ignored) {
        }
    }
}
