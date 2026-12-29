package dev.flexy.screenfx;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static final String CLS_SCREEN_LIFECYCLE = "com.android.systemui.keyguard.ScreenLifecycle";
    private static final long OLED_WAKE_SYNC_DELAY_MS = 110L;
    private static final long WAKE_DEBOUNCE_MS = 550L;
    private static final long SLEEP_DEBOUNCE_MS = 220L;

    private static volatile Application systemUiApp = null;
    private static volatile boolean registered = false;
    private static volatile boolean lifecycleHooked = false;
    private static volatile ScreenFxView activeOverlay = null;
    private static volatile long lastWakeTriggerMs = 0L;
    private static volatile long lastSleepTriggerMs = 0L;
    private static volatile Runnable pendingWakeTask = null;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !SYSTEMUI.equals(lpparam.packageName)) return;
        if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;

        installScreenLifecycleHook(lpparam.classLoader);

        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                            systemUiApp = app;
                            RemoteSettings.get(app);
                            installScreenLifecycleHook(app.getClassLoader());
                            registerScreenWatcher(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("ScreenFX: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("ScreenFX: hook Application.onCreate failed: " + t);
        }
    }

    private static synchronized void installScreenLifecycleHook(ClassLoader cl) {
        if (lifecycleHooked || cl == null) return;
        try {
            Class<?> cls = XposedHelpers.findClassIfExists(CLS_SCREEN_LIFECYCLE, cl);
            if (cls == null) return;
            int count = XposedBridge.hookAllMethods(cls, "dispatchScreenTurnedOn", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Context ctx = systemUiApp;
                        if (ctx == null) return;
                        triggerWakeNow(ctx, "ScreenLifecycle");
                    } catch (Throwable t) {
                        XposedBridge.log("ScreenFX: dispatchScreenTurnedOn err: " + t);
                    }
                }
            }).size();
            if (count > 0) {
                lifecycleHooked = true;
                XposedBridge.log("ScreenFX: hooked ScreenLifecycle.dispatchScreenTurnedOn (" + count + ")");
            }
        } catch (Throwable t) {
            XposedBridge.log("ScreenFX: hook ScreenLifecycle failed: " + t);
        }
    }

    private static synchronized void registerScreenWatcher(final Context ctx) {
        if (registered || ctx == null) return;
        registered = true;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent == null) return;
                    String action = intent.getAction();
                    if (Intent.ACTION_SCREEN_ON.equals(action)) {
                        scheduleDelayedWake(c);
                    } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        cancelPendingWake();
                        triggerSleepNow(c);
                    }
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            XposedBridge.log("ScreenFX: screen watcher registered in SystemUI");
        } catch (Throwable t) {
            registered = false;
            XposedBridge.log("ScreenFX: registerReceiver failed: " + t);
        }
    }

    private static void scheduleDelayedWake(final Context ctx) {
        Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled || !cfg.onWake) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastWakeTriggerMs < WAKE_DEBOUNCE_MS) return;

        cancelPendingWake();
        Runnable task = () -> {
            pendingWakeTask = null;
            triggerWakeNow(ctx, "ACTION_SCREEN_ON");
        };
        pendingWakeTask = task;
        // 110ms OLED hardware illumination sync so wake animation is visible on S23 OLED
        MAIN.postDelayed(task, OLED_WAKE_SYNC_DELAY_MS);
    }

    private static void cancelPendingWake() {
        Runnable r = pendingWakeTask;
        if (r != null) {
            pendingWakeTask = null;
            MAIN.removeCallbacks(r);
        }
    }

    private static void triggerWakeNow(final Context ctx, String source) {
        cancelPendingWake();
        Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled || !cfg.onWake) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastWakeTriggerMs < WAKE_DEBOUNCE_MS) return;
        lastWakeTriggerMs = now;

        showOverlay(ctx, cfg.style, cfg.durationMs, true);
    }

    private static void triggerSleepNow(final Context ctx) {
        Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled) return;

        long now = SystemClock.uptimeMillis();
        if (now - lastSleepTriggerMs < SLEEP_DEBOUNCE_MS) return;
        lastSleepTriggerMs = now;

        int dur = Math.min(cfg.durationMs, 360);
        showOverlay(ctx, cfg.style, dur, false);
    }

    private static void showOverlay(final Context ctx, final int style, final int durationMs, final boolean isWake) {
        MAIN.post(() -> {
            try {
                final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                if (wm == null) return;

                if (activeOverlay != null) {
                    try {
                        wm.removeViewImmediate(activeOverlay);
                    } catch (Throwable ignored) {
                    }
                    activeOverlay = null;
                }

                final ScreenFxView[] holder = new ScreenFxView[1];
                ScreenFxView view = new ScreenFxView(ctx, style, durationMs, isWake, () -> {
                    MAIN.post(() -> {
                        ScreenFxView cur = holder[0];
                        if (cur != null) {
                            if (activeOverlay == cur) activeOverlay = null;
                            try {
                                wm.removeViewImmediate(cur);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                });
                holder[0] = view;

                // TYPE_NAVIGATION_BAR_PANEL (2024) first — verified above Lockscreen/NotificationShade on One UI 9
                int[] types = new int[]{2024, 2017, 2036, 2038};
                boolean added = false;
                for (int type : types) {
                    try {
                        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                                WindowManager.LayoutParams.MATCH_PARENT,
                                WindowManager.LayoutParams.MATCH_PARENT,
                                type,
                                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                                PixelFormat.TRANSLUCENT);
                        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                        lp.setTitle("FluidLock ScreenFX");
                        try {
                            float maxHz = 60f;
                            for (float hz : wm.getDefaultDisplay().getSupportedRefreshRates()) {
                                maxHz = Math.max(maxHz, hz);
                            }
                            lp.preferredRefreshRate = maxHz;
                        } catch (Throwable ignored) {
                        }
                        wm.addView(view, lp);
                        added = true;
                        break;
                    } catch (Throwable ignored) {
                    }
                }
                if (added) {
                    activeOverlay = view;
                    view.start();
                }
            } catch (Throwable t) {
                XposedBridge.log("ScreenFX: showOverlay failed: " + t);
            }
        });
    }
}
