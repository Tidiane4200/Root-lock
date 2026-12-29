package dev.flexy.backflow;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RemoteSettings {
    private static volatile Settings cached = new Settings();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean observerRegistered = false;
    private static final AtomicBoolean refreshing = new AtomicBoolean(false);
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    public static Settings get(Context ctx) {
        if (ctx == null) return cached;
        ensureObserver(ctx);
        long now = SystemClock.uptimeMillis();
        if (now - lastFetchMs > 1200L) {
            refreshAsync(ctx);
        }
        return cached;
    }

    private static void ensureObserver(final Context ctx) {
        if (observerRegistered) return;
        synchronized (RemoteSettings.class) {
            if (observerRegistered) return;
            observerRegistered = true;
            final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
            try {
                IO.execute(() -> {
                    try {
                        app.getContentResolver().registerContentObserver(
                                Settings.CONTENT_URI,
                                true,
                                new ContentObserver(new Handler(Looper.getMainLooper())) {
                                    @Override
                                    public void onChange(boolean selfChange) {
                                        lastFetchMs = 0L;
                                        refreshAsync(app);
                                    }
                                });
                    } catch (Throwable ignored) {
                        observerRegistered = false;
                    }
                });
            } catch (Throwable ignored) {
                observerRegistered = false;
            }
        }
    }

    public static void refreshAsync(final Context ctx) {
        if (ctx == null) return;
        if (!refreshing.compareAndSet(false, true)) return;
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        lastFetchMs = SystemClock.uptimeMillis();
        try {
            IO.execute(() -> {
                try {
                    Bundle b = app.getContentResolver().call(
                            Settings.CONTENT_URI, SettingsProvider.METHOD_GET, null, null);
                    if (b != null && !b.isEmpty()) {
                        cached = Settings.fromBundle(b);
                    }
                } catch (Throwable ignored) {
                } finally {
                    lastFetchMs = SystemClock.uptimeMillis();
                    refreshing.set(false);
                }
            });
        } catch (Throwable ignored) {
            refreshing.set(false);
        }
    }
}
