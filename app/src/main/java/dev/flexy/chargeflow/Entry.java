package dev.flexy.chargeflow;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.BatteryManager;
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
    private static volatile int lastPlugged = -1;
    private static volatile long lastShownMs = 0L;
    private static volatile ChargeAnimView activeOverlay = null;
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
                            registerPowerWatcher(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("ChargeFlow: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("ChargeFlow: hook Application.onCreate failed: " + t);
        }
    }

    private static synchronized void registerPowerWatcher(final Context ctx) {
        if (registered || ctx == null) return;
        registered = true;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_BATTERY_CHANGED);
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent == null) return;
                    String action = intent.getAction();
                    if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
                        lastPlugged = 0;
                        dismissActiveOverlay(c);
                        return;
                    }
                    if (!Intent.ACTION_BATTERY_CHANGED.equals(action)) return;

                    int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                    int prev = lastPlugged;
                    lastPlugged = plugged;

                    // Trigger ONLY on fresh transition from unplugged (0) -> plugged (>0), or switching wired <-> wireless
                    if (prev < 0) return;
                    if (plugged > 0 && plugged != prev) {
                        long now = SystemClock.uptimeMillis();
                        if (now - lastShownMs < 1500L) return;
                        lastShownMs = now;

                        Settings cfg = RemoteSettings.get(c);
                        if (!cfg.enabled) return;

                        boolean isWireless = (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS);
                        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 50);
                        int scale = Math.max(1, intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                        int pct = Math.round((level * 100f) / scale);
                        String label = buildPowerLabel(c, intent, isWireless);
                        showOverlay(c, isWireless, pct, label, cfg);
                    }
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            XposedBridge.log("ChargeFlow: power watcher registered in SystemUI");
        } catch (Throwable t) {
            registered = false;
            XposedBridge.log("ChargeFlow: registerReceiver failed: " + t);
        }
    }

    private static String buildPowerLabel(Context ctx, Intent batteryIntent, boolean isWireless) {
        try {
            int voltageMv = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            int currentUa = bm != null ? Math.abs(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)) : 0;
            // Some Samsung kernels report mA instead of uA
            float currentA = currentUa > 20000 ? (currentUa / 1000000f) : (currentUa / 1000f);
            float watts = (voltageMv / 1000f) * currentA;
            if (watts >= 3f && watts <= 120f) {
                int wInt = Math.round(watts);
                if (isWireless) return "Sans fil • " + wInt + "W";
                return (wInt >= 20 ? "Charge ultra-rapide • " : "Filaire • ") + wInt + "W";
            }
        } catch (Throwable ignored) {
        }
        return isWireless ? "Charge sans fil" : "Charge filaire";
    }

    private static void dismissActiveOverlay(final Context ctx) {
        MAIN.post(() -> {
            ChargeAnimView v = activeOverlay;
            activeOverlay = null;
            if (v != null) {
                try {
                    WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                    if (wm != null) wm.removeViewImmediate(v);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void showOverlay(final Context ctx, final boolean isWireless,
                                    final int pct, final String label, final Settings cfg) {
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

                int style = isWireless ? cfg.wirelessStyle : cfg.wiredStyle;
                final ChargeAnimView[] holder = new ChargeAnimView[1];
                ChargeAnimView view = new ChargeAnimView(ctx, isWireless, style, pct, label, cfg, () -> {
                    MAIN.post(() -> {
                        ChargeAnimView cur = holder[0];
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
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                                PixelFormat.TRANSLUCENT);
                        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                        lp.setTitle("FluidLock ChargeFlow");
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
                XposedBridge.log("ChargeFlow: showOverlay failed: " + t);
            }
        });
    }
}
