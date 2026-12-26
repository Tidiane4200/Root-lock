package dev.flexy.snapflow;

import android.app.Application;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.WindowManager;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.Locale;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static volatile boolean registered = false;
    private static volatile Context appCtx = null;
    private static volatile SnapFxView activeOverlay = null;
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
                            appCtx = app;
                            registerMediaObserver(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("SnapFlow: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("SnapFlow: hook Application.onCreate failed: " + t);
        }

        hookScreenshotClasses(lpparam.classLoader);
    }

    private static void hookScreenshotClasses(ClassLoader cl) {
        if (cl == null) return;

        // Hook AOSP / One UI ScreenshotController if present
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
                                triggerScreenshotFx(ctx);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }

        // Hook TakeScreenshotService if present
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
                                triggerScreenshotFx(ctx);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static synchronized void registerMediaObserver(final Context ctx) {
        if (registered || ctx == null) return;
        try {
            ContentObserver observer = new ContentObserver(MAIN) {
                @Override
                public void onChange(boolean selfChange, Uri uri) {
                    try {
                        if (isRecentScreenshot(ctx, uri)) {
                            triggerScreenshotFx(ctx);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            ctx.getContentResolver().registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer);
            registered = true;
            XposedBridge.log("SnapFlow: MediaStore screenshot observer registered in SystemUI");
        } catch (Throwable t) {
            XposedBridge.log("SnapFlow: registerContentObserver failed: " + t);
        }
    }

    private static boolean isRecentScreenshot(Context ctx, Uri uri) {
        if (uri == null) return false;
        String lowerUri = uri.toString().toLowerCase(Locale.ROOT);
        if (lowerUri.contains("screenshot") || lowerUri.contains("capture")) {
            return true;
        }
        String[] projection = new String[] {
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.RELATIVE_PATH,
                MediaStore.Images.Media.DATE_ADDED
        };
        Cursor cursor = null;
        try {
            Uri target = uri.toString().startsWith(MediaStore.Images.Media.EXTERNAL_CONTENT_URI.toString())
                    ? uri : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            cursor = ctx.getContentResolver().query(
                    target, projection, null, null, MediaStore.Images.Media.DATE_ADDED + " DESC");
            if (cursor != null && cursor.moveToFirst()) {
                long dateAddedSec = cursor.getLong(2);
                long nowSec = System.currentTimeMillis() / 1000L;
                if (Math.abs(nowSec - dateAddedSec) > 8L) return false;

                String name = cursor.getString(0);
                String rel = cursor.getString(1);
                String combined = ((name != null ? name : "") + " " + (rel != null ? rel : ""))
                        .toLowerCase(Locale.ROOT);
                return combined.contains("screenshot") || combined.contains("capture");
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
        return false;
    }

    private static void triggerScreenshotFx(final Context ctx) {
        long now = SystemClock.uptimeMillis();
        if (now - lastTriggerMs < 1500L) return;
        lastTriggerMs = now;

        Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled) return;

        showOverlay(ctx, cfg.style, cfg.durationMs);
    }

    private static void showOverlay(final Context ctx, final int style, final int durationMs) {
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

                final SnapFxView[] holder = new SnapFxView[1];
                SnapFxView view = new SnapFxView(ctx, style, durationMs, () -> {
                    MAIN.post(() -> {
                        SnapFxView cur = holder[0];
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
                        lp.setTitle("FluidLock SnapFlow");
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
                XposedBridge.log("SnapFlow: showOverlay failed: " + t);
            }
        });
    }
}
