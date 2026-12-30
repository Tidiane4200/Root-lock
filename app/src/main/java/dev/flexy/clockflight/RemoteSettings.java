package dev.flexy.clockflight;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class RemoteSettings {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ClockFlight-SettingsIO");
        t.setDaemon(true);
        return t;
    });

    private static volatile Settings cached = new Settings();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean observerRegistered = false;
    private static volatile boolean observerPending = false;

    private static final Object TARGET_LOCK = new Object();
    private static int lastReportedX = Integer.MIN_VALUE;
    private static int lastReportedY = Integer.MIN_VALUE;
    private static int lastReportedW = 0;
    private static int lastReportedH = 0;
    private static String lastReportedPkg = "";

    public static Settings get(Context ctx) {
        if (ctx == null) return cached;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        ensureObserverAsync(app);
        long now = SystemClock.uptimeMillis();
        if (now - lastFetchMs > 1500L) {
            lastFetchMs = now;
            refreshAsync(app);
        }
        return cached;
    }

    public static Settings getCached() {
        return cached;
    }

    public static void warmUp(Context ctx) {
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        ensureObserverAsync(app);
        lastFetchMs = SystemClock.uptimeMillis();
        refreshAsync(app);
    }

    public static void reportTargetAsync(Context ctx, final int x, final int y,
                                         final int w, final int h, final String pkg) {
        if (ctx == null || w <= 40 || h <= 40) return;
        final String safePkg = pkg != null ? pkg : "";

        synchronized (TARGET_LOCK) {
            boolean changed = lastReportedW == 0
                    || Math.abs(x - lastReportedX) > 6
                    || Math.abs(y - lastReportedY) > 6
                    || Math.abs(w - lastReportedW) > 6
                    || Math.abs(h - lastReportedH) > 6
                    || !safePkg.equals(lastReportedPkg);
            if (!changed) return;
            lastReportedX = x;
            lastReportedY = y;
            lastReportedW = w;
            lastReportedH = h;
            lastReportedPkg = safePkg;
        }

        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO.execute(() -> {
            try {
                Bundle extras = new Bundle();
                extras.putInt(Settings.KEY_TARGET_X, x);
                extras.putInt(Settings.KEY_TARGET_Y, y);
                extras.putInt(Settings.KEY_TARGET_W, w);
                extras.putInt(Settings.KEY_TARGET_H, h);
                extras.putString(Settings.KEY_TARGET_PKG, safePkg);
                app.getContentResolver().call(
                        Settings.CONTENT_URI,
                        SettingsProvider.METHOD_SET_TARGET,
                        null,
                        extras);
            } catch (Throwable ignored) {
                synchronized (TARGET_LOCK) {
                    lastReportedW = 0;
                }
            }
        });
    }

    private static void ensureObserverAsync(final Context app) {
        if (observerRegistered || observerPending) return;
        synchronized (RemoteSettings.class) {
            if (observerRegistered || observerPending) return;
            observerPending = true;
        }
        IO.execute(() -> {
            try {
                app.getContentResolver().registerContentObserver(
                        Settings.CONTENT_URI,
                        true,
                        new ContentObserver(new Handler(Looper.getMainLooper())) {
                            @Override
                            public void onChange(boolean selfChange) {
                                lastFetchMs = SystemClock.uptimeMillis();
                                refreshAsync(app);
                            }
                        });
                observerRegistered = true;
            } catch (Throwable ignored) {
                observerPending = false;
            }
        });
    }

    private static void refreshAsync(final Context app) {
        IO.execute(() -> {
            try {
                Bundle b = app.getContentResolver().call(
                        Settings.CONTENT_URI,
                        SettingsProvider.METHOD_GET,
                        null,
                        null);
                if (b != null && !b.isEmpty()) {
                    cached = Settings.fromBundle(b);
                }
            } catch (Throwable ignored) {
            }
        });
    }
}
