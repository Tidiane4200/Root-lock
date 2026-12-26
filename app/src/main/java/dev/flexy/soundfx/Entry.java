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
    private static volatile long lastScreenshotMs = 0L;
    private static volatile long lastScreenshotId = -1L;

    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoundFX-ShotCheck");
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
                            registerListeners(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("SoundFX: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SoundFX: hook Application.onCreate failed: " + t);
        }
    }

    private static synchronized void registerListeners(final Context ctx) {
        if (registered || ctx == null) return;
        registered = true;

        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;

        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    try {
                        if (intent == null || intent.getAction() == null) return;
                        Settings cfg = RemoteSettings.get(app);
                        if (!cfg.enabled) return;

                        String action = intent.getAction();
                        if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                            if (cfg.onLock) {
                                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_LOCK, cfg.volume, cfg.respectSilent);
                            }
                        } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                            if (cfg.onUnlock) {
                                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_UNLOCK, cfg.volume, cfg.respectSilent);
                            }
                        } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                            if (cfg.onCharge) {
                                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_CHARGE, cfg.volume, cfg.respectSilent);
                            }
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("SoundFX: receiver err: " + t);
                    }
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

        try {
            ContentObserver shotObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
                @Override
                public void onChange(boolean selfChange) {
                    onChange(selfChange, null);
                }

                @Override
                public void onChange(boolean selfChange, final Uri uri) {
                    try {
                        long now = SystemClock.uptimeMillis();
                        if (now - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;

                        final Settings cfg = RemoteSettings.get(app);
                        if (!cfg.enabled || !cfg.onScreenshot) return;

                        IO_EXEC.execute(() -> checkRecentScreenshot(app, uri, cfg));
                    } catch (Throwable t) {
                        XposedBridge.log("SoundFX: shotObserver err: " + t);
                    }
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

    private static void checkRecentScreenshot(Context app, Uri changedUri, Settings cfg) {
        Cursor cursor = null;
        try {
            long nowUptime = SystemClock.uptimeMillis();
            if (nowUptime - lastScreenshotMs < SCREENSHOT_DEBOUNCE_MS) return;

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
                lastScreenshotId = id;
                lastScreenshotMs = SystemClock.uptimeMillis();
                SoundSynth.play(app, cfg.pack, SoundSynth.EVENT_SCREENSHOT, cfg.volume, cfg.respectSilent);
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
