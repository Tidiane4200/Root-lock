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
    private static volatile boolean registered = false;
    private static volatile ScreenFxView activeOverlay = null;
    private static volatile long lastTriggerMs = 0L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !SYSTEMUI.equals(lpparam.packageName)) return;
        if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;

        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app != null && SYSTEMUI.equals(app.getPackageName())) {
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
                    boolean isWake;
                    if (Intent.ACTION_SCREEN_ON.equals(action)) {
                        isWake = true;
                    } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                        isWake = false;
                    } else {
                        return;
                    }

                    Settings cfg = RemoteSettings.get(c);
                    if (!cfg.enabled) return;
                    if (isWake && !cfg.onWake) return;

                    long now = SystemClock.uptimeMillis();
                    if (now - lastTriggerMs < 220L) return;
                    lastTriggerMs = now;

                    int dur = isWake ? cfg.durationMs : Math.min(cfg.durationMs, 360);
                    showOverlay(c, cfg.style, dur, isWake);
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

                int[] types = new int[]{2036, 2017, 2038};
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
