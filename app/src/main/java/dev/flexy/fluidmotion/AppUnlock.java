package dev.flexy.fluidmotion;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.SurfaceControl;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

final class AppUnlock {
    private static final String[] CONTROLLERS = {
            "com.android.systemui.keyguard.KeyguardSecLegacyUnlockAnimationControllerImpl",
            "com.android.systemui.keyguard.KeyguardUnlockAnimationController"
    };
    private static final long GIVE_UP_MS = 4000L;
    private static final long READY_FALLBACK_MS = 700L;

    private static long aAnchor;
    private static long aDelay;
    private static long aStart;
    private static long lastFrameNs;
    private static Display display;
    private static ValueAnimator last;
    private static int playing;
    private static PowerManager power;
    private static float density = 3.0f;
    private static boolean waking;
    private static volatile boolean zooming;
    private static volatile float appAlpha = 1.0f;

    // Settings snapshot
    private static boolean enabled = Settings.DEF_APP_ENABLED;
    private static int model = Settings.DEF_APP_MODEL;
    private static int duration = Settings.DEF_APP_ZOOM_DURATION;
    private static int bounce = Settings.DEF_APP_BOUNCE;
    private static float stiffness = Settings.DEF_APP_STIFFNESS;
    private static float dampingCoeff = 2.0f * (Settings.DEF_APP_DAMPING / 100.0f) * (float) Math.sqrt(Settings.DEF_APP_STIFFNESS);
    private static int origin = Settings.DEF_APP_ORIGIN;
    private static float startScale = Settings.DEF_APP_ZOOM_SCALE / 100.0f;
    private static float txDp = 0.0f;
    private static float tyDp = 0.0f;
    private static float rotationDeg = 0.0f;
    private static float startAlpha = 0.0f;
    private static float fade = Settings.DEF_APP_FADE / 100.0f;

    private static final float[] xv = new float[2];
    private static final List<ValueAnimator> stock = new ArrayList<>();
    private static String hookedControllerSimpleName = "KeyguardSecLegacyUnlockAnimationControllerImpl";

    private AppUnlock() {
    }

    static void install(ClassLoader cl) {
        try {
            Class<?> cls = Refl.findClassAny(cl, CONTROLLERS);
            if (cls == null) {
                XLog.i("app unlock controller not found");
                return;
            }
            hookedControllerSimpleName = cls.getSimpleName();
            int n = Refl.hookAll(cls, "playAppUnlockAnimation", new SafeHook("app unlock") {
                @Override
                protected void before(MethodHookParam p) {
                    endStock();
                    playing++;
                    services();
                    loadSettings();
                    waking = !screenOn();
                }

                @Override
                protected void after(MethodHookParam p) {
                    if (playing > 0) {
                        playing--;
                    }
                    if (!enabled || p.thisObject == null) {
                        return;
                    }
                    start(p.thisObject);
                }
            });

            n += Refl.hookAll(cls, "updateLeashAlpha", SafeHook.before("app unlock alpha", p -> {
                if (!zooming || SystemClock.uptimeMillis() - aStart >= 3000L
                        || p.args == null || p.args.length == 0 || !(p.args[0] instanceof Float)) {
                    return;
                }
                p.args[0] = Math.max((Float) p.args[0], appAlpha);
            }));

            try {
                Method setDuration = ValueAnimator.class.getDeclaredMethod("setDuration", Long.TYPE);
                XposedBridge.hookMethod(setDuration, SafeHook.before("app unlock stretch", p -> {
                    if (playing <= 0 || !enabled || p.args == null || p.args.length == 0) {
                        return;
                    }
                    long d = (Long) p.args[0];
                    long stretch = duration + (waking ? 1000L : 0L);
                    if (d <= 0 || d >= stretch || !inController()) {
                        return;
                    }
                    p.args[0] = stretch;
                    if (p.thisObject instanceof ValueAnimator) {
                        stock.add((ValueAnimator) p.thisObject);
                    }
                }));
                n++;
            } catch (Throwable t) {
                XLog.e("app unlock stretch hook", t);
            }
            XLog.i("app unlock hooks: " + n + " (" + hookedControllerSimpleName + ")");
        } catch (Throwable t) {
            XLog.e("app unlock install failed", t);
        }
    }

    private static void loadSettings() {
        try {
            RemoteSettings.watch();
            Bundle s = RemoteSettings.get();
            enabled = s.getBoolean(Settings.APP_ENABLED, Settings.DEF_APP_ENABLED);
            model = s.getInt(Settings.APP_MODEL, Settings.DEF_APP_MODEL);
            duration = Math.max(80, s.getInt(Settings.APP_ZOOM_DURATION, Settings.DEF_APP_ZOOM_DURATION));
            bounce = s.getInt(Settings.APP_BOUNCE, Settings.DEF_APP_BOUNCE);
            int kInt = s.getInt(Settings.APP_STIFFNESS, Settings.DEF_APP_STIFFNESS);
            int dInt = s.getInt(Settings.APP_DAMPING, Settings.DEF_APP_DAMPING);
            stiffness = Math.max(40.0f, (float) kInt);
            float zeta = MotionMath.clamp(dInt / 100.0f, 0.20f, 1.50f);
            dampingCoeff = 2.0f * zeta * (float) Math.sqrt(stiffness);
            origin = s.getInt(Settings.APP_ORIGIN, Settings.DEF_APP_ORIGIN);
            startScale = s.getInt(Settings.APP_ZOOM_SCALE, Settings.DEF_APP_ZOOM_SCALE) / 100.0f;
            txDp = s.getInt(Settings.APP_TX, Settings.DEF_APP_TX);
            tyDp = s.getInt(Settings.APP_TY, Settings.DEF_APP_TY);
            rotationDeg = s.getInt(Settings.APP_ROTATION, Settings.DEF_APP_ROTATION);
            startAlpha = MotionMath.clamp(s.getInt(Settings.APP_START_ALPHA, Settings.DEF_APP_START_ALPHA) / 100.0f, 0.0f, 1.0f);
            fade = Math.max(0.25f, s.getInt(Settings.APP_FADE, Settings.DEF_APP_FADE) / 100.0f);
        } catch (Throwable t) {
            XLog.e("app unlock settings", t);
        }
    }

    private static void services() {
        if (display == null || power == null) {
            try {
                Context ctx = (Context) Class.forName("android.app.ActivityThread")
                        .getMethod("currentApplication")
                        .invoke(null);
                if (ctx == null) {
                    return;
                }
                density = ctx.getResources().getDisplayMetrics().density;
                DisplayManager dm = ctx.getSystemService(DisplayManager.class);
                if (dm != null) {
                    display = dm.getDisplay(0);
                }
                power = ctx.getSystemService(PowerManager.class);
            } catch (Throwable t) {
                XLog.e("app unlock services", t);
            }
        }
    }

    private static boolean screenOn() {
        try {
            if (display != null && display.getState() != Display.STATE_ON) {
                return false;
            }
            if (power != null) {
                return power.isInteractive();
            }
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean inController() {
        try {
            for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
                if (e.getClassName().contains(hookedControllerSimpleName)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void endStock() {
        try {
            if (last != null && last.isRunning()) {
                last.cancel();
            }
        } catch (Throwable ignored) {
        }
        last = null;
        zooming = false;
        appAlpha = 1.0f;
        Object[] all = stock.toArray();
        stock.clear();
        for (Object o : all) {
            try {
                ValueAnimator a = (ValueAnimator) o;
                if (a.isRunning()) {
                    a.end();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void start(final Object ctrl) {
        try {
            Object d = Refl.get(ctrl, "animStartDelay");
            long delay = d instanceof Long ? (Long) d : 0L;
            aStart = SystemClock.uptimeMillis();
            aAnchor = 0L;
            aDelay = delay;
            lastFrameNs = System.nanoTime();
            xv[0] = 0.0f;
            xv[1] = 0.0f;
            measureLeash(ctrl);
            appAlpha = startAlpha;
            zooming = true;

            ValueAnimator a = ValueAnimator.ofFloat(0.0f, 1.0f);
            a.setDuration(duration + delay + 3000L);
            a.addUpdateListener(anim -> frame(ctrl, anim));
            a.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    appAlpha = 1.0f;
                    zooming = false;
                }
            });
            last = a;
            a.start();
            XLog.i("app unlock scale=" + startScale + " dur=" + duration + " model=" + model + " delay=" + delay);
        } catch (Throwable t) {
            XLog.e("app unlock start", t);
            zooming = false;
            appAlpha = 1.0f;
        }
    }

    private static void frame(Object ctrl, ValueAnimator anim) {
        try {
            long now = SystemClock.uptimeMillis();
            long nowNs = System.nanoTime();
            float dt = Math.min(0.033333335f, Math.max(0.0f, (nowNs - lastFrameNs) / 1.0E9f));
            lastFrameNs = nowNs;

            Object leashObj = Refl.get(ctrl, "curLeash");
            if ((leashObj instanceof SurfaceControl)
                    && ((SurfaceControl) leashObj).isValid()
                    && Refl.get(ctrl, "curTransaction") != null) {
                SurfaceControl leash = (SurfaceControl) leashObj;
                if (aAnchor == 0L) {
                    if (!screenOn() && now - aStart <= READY_FALLBACK_MS) {
                        return;
                    }
                    aAnchor = now;
                }
                long elapsedMs = (now - aAnchor) - aDelay;
                long elapsedNs = Math.max(0L, elapsedMs) * 1_000_000L;
                long durationNs = duration * 1_000_000L;

                boolean moving;
                if (elapsedMs < 0) {
                    xv[0] = 0.0f;
                    xv[1] = 0.0f;
                    moving = true;
                } else {
                    moving = MotionMath.step(
                            model, elapsedNs, 0L, durationNs,
                            stiffness, dampingCoeff, bounce,
                            xv, 1.0f, dt
                    );
                    if (elapsedMs > duration + 1500L) {
                        xv[0] = 1.0f;
                        moving = false;
                    }
                }

                float p = moving ? xv[0] : 1.0f;
                float inv = 1.0f - p;
                float scale = Math.max(0.1f, startScale + ((1.0f - startScale) * p));

                Refl.set(ctrl, "reqLeashScale", scale);
                appAlpha = elapsedMs < 0 ? startAlpha : MotionMath.computeAlpha(p, startAlpha, fade);
                Object cur = Refl.get(ctrl, "reqLeashAlpha");
                if (!(cur instanceof Float) || (Float) cur < appAlpha) {
                    Refl.set(ctrl, "reqLeashAlpha", appAlpha);
                }
                Refl.call(ctrl, "applyTransaction");

                // Apply optional extra translation / rotation on the SurfaceControl cleanly
                applyExtraTransform(ctrl, leash, scale, inv, !moving);

                if (!moving) {
                    anim.cancel();
                }
                return;
            }
            if (now - aStart > GIVE_UP_MS) {
                anim.cancel();
            }
        } catch (Throwable t) {
            XLog.e("app unlock frame", t);
            try {
                anim.cancel();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void applyExtraTransform(Object ctrl, SurfaceControl leash, float scale, float inv, boolean reset) {
        float extraDx = txDp * density;
        float extraDy = tyDp * density;
        if (Math.abs(txDp) < 0.5f && Math.abs(tyDp) < 0.5f) {
            switch (origin) {
                case Settings.ORIGIN_TOP:
                    extraDy = -26.0f * density;
                    break;
                case Settings.ORIGIN_BOTTOM:
                case Settings.ORIGIN_RADIAL_FINGERPRINT:
                    extraDy = 32.0f * density;
                    break;
                case Settings.ORIGIN_LEFT:
                    extraDx = -36.0f * density;
                    break;
                case Settings.ORIGIN_RIGHT:
                    extraDx = 36.0f * density;
                    break;
                default:
                    break;
            }
        }
        boolean hasExtra = Math.abs(extraDx) > 0.5f || Math.abs(extraDy) > 0.5f || Math.abs(rotationDeg) > 0.05f;
        if (!hasExtra) {
            return;
        }
        try {
            Object wObj = Refl.get(ctrl, "curLeashWidth");
            Object hObj = Refl.get(ctrl, "curLeashHeight");
            float w = wObj instanceof Float ? (Float) wObj : 0.0f;
            float h = hObj instanceof Float ? (Float) hObj : 0.0f;
            if (w <= 0.0f || h <= 0.0f || !leash.isValid()) {
                return;
            }
            try (SurfaceControl.Transaction tx = new SurfaceControl.Transaction()) {
                if (reset) {
                    tx.setPosition(leash, 0.0f, 0.0f);
                    if (Math.abs(rotationDeg) > 0.05f) {
                        Refl.call(tx, "setMatrix", leash, 1.0f, 0.0f, 0.0f, 1.0f);
                    }
                } else {
                    float dx = extraDx * inv;
                    float dy = extraDy * inv;
                    if (Math.abs(rotationDeg) > 0.05f) {
                        double rad = Math.toRadians(rotationDeg * inv);
                        float cos = (float) Math.cos(rad) * scale;
                        float sin = (float) Math.sin(rad) * scale;
                        // Keep center aligned during scale + rotation
                        float cx = w * 0.5f;
                        float cy = h * 0.5f;
                        float px = cx - (cos * cx - sin * cy) + dx;
                        float py = cy - (sin * cx + cos * cy) + dy;
                        Refl.call(tx, "setMatrix", leash, cos, sin, -sin, cos);
                        tx.setPosition(leash, px, py);
                    } else {
                        float baseX = (w * (1.0f - scale)) * 0.5f;
                        float baseY = (h * (1.0f - scale)) * 0.5f;
                        tx.setPosition(leash, baseX + dx, baseY + dy);
                    }
                }
                tx.apply();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void measureLeash(Object controller) {
        try {
            Object w = Refl.get(controller, "curLeashWidth");
            if (w instanceof Float && (Float) w > 0.0f) {
                return;
            }
            Object surfaces = Refl.get(controller, "surfacesBehind");
            if (!(surfaces instanceof Object[]) || ((Object[]) surfaces).length == 0) {
                return;
            }
            Object task = Refl.get(((Object[]) surfaces)[0], "taskInfo");
            Object config = Refl.get(task, "configuration");
            Object b = Refl.call(Refl.get(config, "windowConfiguration"), "getBounds");
            if (!(b instanceof Rect) || ((Rect) b).isEmpty()) {
                return;
            }
            Rect bounds = (Rect) b;
            Refl.set(controller, "curLeashWidth", (float) bounds.width());
            Refl.set(controller, "curLeashHeight", (float) bounds.height());
        } catch (Throwable ignored) {
        }
    }
}
