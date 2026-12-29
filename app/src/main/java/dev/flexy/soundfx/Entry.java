package dev.flexy.soundfx;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static final long SCREENSHOT_DEBOUNCE_MS = 1500L;

    private static volatile boolean registered = false;
    private static volatile Context appCtx = null;
    private static volatile long lastScreenshotMs = 0L;
    private static volatile long lastScreenshotId = -1L;

    private static final Object SHOT_LOCK = new Object();

    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoundFX-Dispatch");
        t.setDaemon(true);
        return t;
    });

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
                            appCtx = app.getApplicationContext() != null ? app.getApplicationContext() : app;
                            registerListeners(appCtx);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("SoundFX: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SoundFX: hook Application.onCreate failed: " + t);
        }

        // Direct SystemUI screenshot hooks for instant, zero-latency audio sync
        hookScreenshotClasses(lpparam.classLoader);
    }

    private static void hookScreenshotClasses(ClassLoader cl) {
        if (cl == null) return;

        String[] controllerClasses = new String[] {
                "com.android.systemui.screenshot.ScreenshotController",
                "com.android.systemui.screenshot.LegacyScreenshotController"
        };
        String[] controllerMethods = new String[] {
                "handleScreenshot",
                "takeScreenshotFullscreen",
                "takeScreenshotPartial",
                "saveScreenshotInWorkerThread"
        };
        for (String clsName : controllerClasses) {
            Class<?> cls = XposedHelpers.findClassIfExists(clsName, cl);
            if (cls == null) continue;
            for (String m : controllerMethods) {
                try {
                    XposedBridge.hookAllMethods(cls, m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            Context ctx = appCtx;
                            if (ctx != null) {
                                triggerScreenshotSoundAsync(ctx);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }

        Class<?> svcCls = XposedHelpers.findClassIfExists(
                "com.android.systemui.screenshot.TakeScreenshotService", cl);
        if (svcCls != null) {
            String[] svcMethods = new String[] { "handleRequest", "onBind" };
            for (String m : svcMethods) {
                try {
                    XposedBridge.hookAllMethods(svcCls, m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            Context ctx = appCtx;
                            if (ctx == null && param.thisObject instanceof Context) {
                                ctx = ((Context) param.thisObject).getApplicationContext();
                            }
                            if (ctx != null) {
                                triggerScreenshotSoundAsync(ctx);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static synchronized void registerListeners(final Context ctx) {
        if (registered || ctx == null) return;
        registered = true;

        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;

        // Pre-warm settings off the UI thread so the first event has zero IPC delay
        IO_EXEC.execute(() -> {
            try {
                RemoteSettings.get(app);
            } catch (Throwable ignored) {
            }
        });

        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent == null) return;
                    final String action = intent.getAction();
                    if (action == null) return;

                    // Dispatch completely off the UI thread (zero main-thread binder IPC)
                    IO_EXEC.execute(() -> handleBroadcastAction(app, action));
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                app.registerReceiver(receiver, filter);
            }
            XposedBridge.log("SoundFX: broadcast receiver registered in SystemUI");
        } catch (Throwable t) {
            registered = false;
            XposedBridge.log("SoundFX: registerReceiver failed: " + t);
            return;
        }

        // MediaStore ContentObserver fallback for ROMs with custom screenshot services
        try {
            ContentObserver shotObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    onChange(selfChange, null);
                }

                @Override
                public void onChange(boolean selfChange, final Uri uri) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;

                    // Query settings & MediaStore entirely off the UI thread
                    IO_EXEC.execute(() -> checkRecentScreenshot(app, uri));
                }
            };

            app.getContentResolver().registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    shotObserver);
            XposedBridge.log("SoundFX: screenshot observer registered in SystemUI");
        } catch (Throwable t) {
            XposedBridge.log("SoundFX: registerContentObserver failed: " + t);
        }
    }

    private static void handleBroadcastAction(Context app, String action) {
        try {
            Settings cfg = RemoteSettings.get(app);
            if (cfg == null || !cfg.enabled) return;

            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                if (cfg.onLock) {
                    SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_LOCK, cfg.volume, cfg.respectSilent);
                    XposedBridge.log("SoundFX: played event=" + SoundSynth.EVENT_LOCK + " pack=" + cfg.pack);
                }
            } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                if (cfg.onUnlock) {
                    SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_UNLOCK, cfg.volume, cfg.respectSilent);
                    XposedBridge.log("SoundFX: played event=" + SoundSynth.EVENT_UNLOCK + " pack=" + cfg.pack);
                }
            } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                if (cfg.onCharge) {
                    SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_CHARGE, cfg.volume, cfg.respectSilent);
                    XposedBridge.log("SoundFX: played event=" + SoundSynth.EVENT_CHARGE + " pack=" + cfg.pack);
                }
            }
        } catch (Throwable t) {
            XposedBridge.log("SoundFX: dispatch err: " + t);
        }
    }

    private static void triggerScreenshotSoundAsync(final Context app) {
        long now = SystemClock.uptimeMillis();
        synchronized (SHOT_LOCK) {
            if (now - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;
            lastScreenshotMs = now;
        }
        IO_EXEC.execute(() -> {
            try {
                Settings cfg = RemoteSettings.get(app);
                if (cfg == null || !cfg.enabled || !cfg.onScreenshot) return;
                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_SCREENSHOT, cfg.volume, cfg.respectSilent);
                XposedBridge.log("SoundFX: played event=" + SoundSynth.EVENT_SCREENSHOT + " pack=" + cfg.pack);
            } catch (Throwable t) {
                XposedBridge.log("SoundFX: shot trigger err: " + t);
            }
        });
    }

    private static void checkRecentScreenshot(Context app, Uri changedUri) {
        Cursor cursor = null;
        try {
            long nowUptime = SystemClock.uptimeMillis();
            if (nowUptime - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;

            Settings cfg = RemoteSettings.get(app);
            if (cfg == null || !cfg.enabled || !cfg.onScreenshot) return;

            Uri queryUri = (changedUri != null && changedUri.toString().startsWith(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString()))
                    ? changedUri
                    : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;

            String[] projection;
            if (Build.VERSION.SDK_INT >= 29) {
                projection = new String[] {
                        MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.RELATIVE_PATH,
                        MediaStore.Images.Media.DATE_ADDED
                };
            } else {
                projection = new String[] {
                        MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.DATA,
                        MediaStore.Images.Media.DATE_ADDED
                };
            }

            cursor = app.getContentResolver().query(
                    queryUri,
                    projection,
                    null,
                    null,
                    MediaStore.Images.Media.DATE_ADDED + " DESC");

            if (cursor == null || !cursor.moveToFirst()) return;

            long id = cursor.getLong(0);
            String name = cursor.getString(1);
            String path = cursor.getString(2);
            long dateAddedSec = cursor.getLong(3);

            if (id == lastScreenshotId) return;

            long nowSec = System.currentTimeMillis() / 1000L;
            if (dateAddedSec > 0 && Math.abs(nowSec - dateAddedSec) > 12L) {
                return;
            }

            String combined = ((name != null ? name : "") + " " + (path != null ? path : ""))
                    .toLowerCase(Locale.ROOT);
            if (combined.contains("screenshot") || combined.contains("capture")) {
                synchronized (SHOT_LOCK) {
                    long checkNow = SystemClock.uptimeMillis();
                    if (checkNow - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;
                    lastScreenshotId = id;
                    lastScreenshotMs = checkNow;
                }
                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_SCREENSHOT, cfg.volume, cfg.respectSilent);
                XposedBridge.log("SoundFX: played event=" + SoundSynth.EVENT_SCREENSHOT + " pack=" + cfg.pack);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
