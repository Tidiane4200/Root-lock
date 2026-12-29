package dev.flexy.volumeflow;

import android.app.Application;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.WindowManager;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE";
    private static final String EXTRA_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_PREV_STREAM_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";

    private static final String CLS_VOLUME_PANEL_WINDOW =
            "com.android.systemui.volume.view.standard.VolumePanelWindow";
    private static final String CLS_SAMSUNG_VOLUME_DIALOG =
            "com.android.systemui.volume.SamsungVolumeDialogImpl";

    private static volatile Application systemUiApp = null;
    private static volatile boolean registered = false;
    private static volatile boolean nativeHooksInstalled = false;
    private static volatile VolumeOverlayView activeOverlay = null;
    private static volatile int activeStyle = -1;
    private static volatile int activeSide = -1;
    private static volatile long lastEventMs = 0L;
    private static volatile int lastStream = AudioManager.STREAM_MUSIC;
    private static volatile int lastVal = -1;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !SYSTEMUI.equals(lpparam.packageName)) return;
        if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;

        installNativeVolumeHooks(lpparam.classLoader);

        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                            systemUiApp = app;
                            RemoteSettings.get(app);
                            installNativeVolumeHooks(app.getClassLoader());
                            registerVolumeWatcher(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("VolumeFlow: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("VolumeFlow: hook Application.onCreate failed: " + t);
        }
    }

    private static synchronized void installNativeVolumeHooks(ClassLoader cl) {
        if (nativeHooksInstalled || cl == null) return;
        int hookedCount = 0;

        XC_MethodHook suppressHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                try {
                    Context ctx = resolveContext(param.thisObject);
                    if (ctx == null) return;
                    Settings cfg = RemoteSettings.get(ctx);
                    if (!cfg.enabled) return;

                    // Cleanly suppress Samsung's native One UI 9 volume panel
                    param.setResult(null);
                    triggerFromActiveStream(ctx, cfg);
                } catch (Throwable t) {
                    XposedBridge.log("VolumeFlow: native suppress err: " + t);
                }
            }
        };

        hookedCount += hookMethodsIfClassExists(cl, CLS_VOLUME_PANEL_WINDOW,
                new String[]{"show", "showDialog"}, suppressHook);
        hookedCount += hookMethodsIfClassExists(cl, CLS_SAMSUNG_VOLUME_DIALOG,
                new String[]{"show", "showH"}, suppressHook);

        if (hookedCount > 0) {
            nativeHooksInstalled = true;
            XposedBridge.log("VolumeFlow: installed " + hookedCount + " native One UI volume suppression hooks");
        }
    }

    private static int hookMethodsIfClassExists(ClassLoader cl, String className,
                                                String[] methodNames, XC_MethodHook callback) {
        int count = 0;
        try {
            Class<?> cls = XposedHelpers.findClassIfExists(className, cl);
            if (cls == null) return 0;
            for (String methodName : methodNames) {
                try {
                    count += XposedBridge.hookAllMethods(cls, methodName, callback).size();
                } catch (Throwable t) {
                    XposedBridge.log("VolumeFlow: hook " + className + "." + methodName + " failed: " + t);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("VolumeFlow: findClass " + className + " failed: " + t);
        }
        return count;
    }

    private static Context resolveContext(Object target) {
        if (systemUiApp != null) return systemUiApp;
        if (target instanceof Dialog) {
            try {
                return ((Dialog) target).getContext();
            } catch (Throwable ignored) {
            }
        }
        if (target != null) {
            for (String field : new String[]{"mContext", "context"}) {
                try {
                    Object c = XposedHelpers.getObjectField(target, field);
                    if (c instanceof Context) return (Context) c;
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static void triggerFromActiveStream(Context ctx, Settings cfg) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;

            int stream = resolveActiveStream(am);
            int val = am.getStreamVolume(stream);
            int max = Math.max(1, am.getStreamMaxVolume(stream));

            long now = SystemClock.uptimeMillis();
            if (stream == lastStream && val == lastVal && (now - lastEventMs) < 55L) {
                return;
            }
            lastStream = stream;
            lastVal = val;
            lastEventMs = now;

            showOrUpdateOverlay(ctx, stream, val, max, cfg);
        } catch (Throwable t) {
            XposedBridge.log("VolumeFlow: triggerFromActiveStream err: " + t);
        }
    }

    private static int resolveActiveStream(AudioManager am) {
        try {
            int mode = am.getMode();
            if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
                return AudioManager.STREAM_VOICE_CALL;
            }
            if (mode == AudioManager.MODE_RINGTONE) {
                return AudioManager.STREAM_RING;
            }
            if (am.isMusicActive()) {
                return AudioManager.STREAM_MUSIC;
            }
        } catch (Throwable ignored) {
        }
        long now = SystemClock.uptimeMillis();
        if (lastStream >= 0 && (now - lastEventMs) < 3500L) {
            return lastStream;
        }
        return AudioManager.STREAM_MUSIC;
    }

    private static synchronized void registerVolumeWatcher(final Context ctx) {
        if (registered || ctx == null) return;
        registered = true;
        try {
            IntentFilter filter = new IntentFilter(ACTION_VOLUME_CHANGED);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent == null || !ACTION_VOLUME_CHANGED.equals(intent.getAction())) return;
                    Settings cfg = RemoteSettings.get(c);
                    if (!cfg.enabled) return;

                    int stream = intent.getIntExtra(EXTRA_STREAM_TYPE, AudioManager.STREAM_MUSIC);
                    int val = intent.getIntExtra(EXTRA_STREAM_VALUE, -1);
                    int prev = intent.getIntExtra(EXTRA_PREV_STREAM_VALUE, -1);
                    if (val < 0) return;

                    int max = 15;
                    try {
                        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                        if (am != null) {
                            max = Math.max(1, am.getStreamMaxVolume(stream));
                        }
                    } catch (Throwable ignored) {
                    }

                    // Allow val == prev at 0% or 100% limits (or when overlay is visible) so elastic stretch works
                    boolean atLimit = (val == 0 || val >= max);
                    if (val == prev && !atLimit && activeOverlay == null) return;

                    long now = SystemClock.uptimeMillis();
                    if (stream == lastStream && val == lastVal && (now - lastEventMs) < 55L) {
                        return;
                    }
                    lastStream = stream;
                    lastVal = val;
                    lastEventMs = now;

                    showOrUpdateOverlay(c, stream, val, max, cfg);
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            XposedBridge.log("VolumeFlow: volume watcher registered in SystemUI");
        } catch (Throwable t) {
            registered = false;
            XposedBridge.log("VolumeFlow: registerReceiver failed: " + t);
        }
    }

    private static void showOrUpdateOverlay(final Context ctx, final int stream,
                                            final int level, final int maxLevel, final Settings cfg) {
        MAIN.post(() -> {
            try {
                final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
                if (wm == null) return;

                if (activeOverlay != null && activeStyle == cfg.style && activeSide == cfg.side) {
                    activeOverlay.updateVolume(stream, level, maxLevel, cfg);
                    return;
                }

                if (activeOverlay != null) {
                    try {
                        wm.removeViewImmediate(activeOverlay);
                    } catch (Throwable ignored) {
                    }
                    activeOverlay = null;
                }

                final VolumeOverlayView[] holder = new VolumeOverlayView[1];
                VolumeOverlayView view = new VolumeOverlayView(ctx, cfg, stream, level, maxLevel, false, () -> {
                    MAIN.post(() -> {
                        VolumeOverlayView cur = holder[0];
                        if (cur != null && cur.isDismissing()) {
                            if (activeOverlay == cur) activeOverlay = null;
                            try {
                                wm.removeViewImmediate(cur);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                });
                holder[0] = view;

                int[] types = new int[]{2024, 2036, 2017, 2038};
                boolean added = false;
                float density = ctx.getResources().getDisplayMetrics().density;
                int marginX = Math.round(10 * density);
                int marginTop = Math.round(44 * density);

                for (int type : types) {
                    try {
                        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                                view.getPreferredWidthPx(),
                                view.getPreferredHeightPx(),
                                type,
                                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                                PixelFormat.TRANSLUCENT);
                        if (view.isHorizontal()) {
                            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                            lp.y = marginTop;
                        } else {
                            lp.gravity = (cfg.side == Settings.SIDE_LEFT ? Gravity.START : Gravity.END)
                                    | Gravity.CENTER_VERTICAL;
                            lp.x = marginX;
                        }
                        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                        lp.setTitle("FluidLock VolumeFlow");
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
                    activeStyle = cfg.style;
                    activeSide = cfg.side;
                    view.start();
                }
            } catch (Throwable t) {
                XposedBridge.log("VolumeFlow: showOverlay failed: " + t);
            }
        });
    }
}
