package dev.flexy.pageflow;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class RemoteSettings {
    private static volatile Settings cached = new Settings();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean observerRegistered = false;
    private static final AtomicBoolean refreshing = new AtomicBoolean(false);
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PageFlow-IPC");
        t.setDaemon(true);
        return t;
    });
    private static final long MIN_REFRESH_MS = 1800L;

    static Settings get(Context ctx) {
        if (ctx == null) return cached;
        Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        ensureObserver(appCtx);
        long now = SystemClock.uptimeMillis();
        if (now - lastFetchMs > MIN_REFRESH_MS) {
            refreshAsync(appCtx);
        }
        return cached;
    }

    private static void ensureObserver(final Context appCtx) {
        if (observerRegistered) return;
        synchronized (RemoteSettings.class) {
            if (observerRegistered) return;
            observerRegistered = true;
            try {
                IO.execute(() -> {
                    try {
                        appCtx.getContentResolver().registerContentObserver(
                                Settings.CONTENT_URI,
                                true,
                                new ContentObserver(new Handler(Looper.getMainLooper())) {
                                    @Override
                                    public void onChange(boolean selfChange) {
                                        lastFetchMs = 0L;
                                        refreshAsync(appCtx);
                                    }
                                }
                        );
                    } catch (Throwable ignored) {
                        observerRegistered = false;
                    }
                });
            } catch (Throwable ignored) {
                observerRegistered = false;
            }
        }
    }

    static void refreshAsync(final Context ctx) {
        if (ctx == null) return;
        if (!refreshing.compareAndSet(false, true)) return;
        lastFetchMs = SystemClock.uptimeMillis();
        try {
            IO.execute(() -> {
                try {
                    Bundle b = ctx.getContentResolver().call(Settings.CONTENT_URI, "get", null, null);
                    if (b != null) {
                        cached = Settings.fromBundle(b);
                        lastFetchMs = SystemClock.uptimeMillis();
                    }
                } catch (Throwable ignored) {
                } finally {
                    refreshing.set(false);
                }
            });
        } catch (Throwable ignored) {
            refreshing.set(false);
        }
    }
}
