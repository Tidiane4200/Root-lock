package dev.flexy.applaunchfx;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

public final class RemoteSettings {
    private static volatile Settings cached = new Settings();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean observerRegistered = false;

    public static Settings get(Context ctx) {
        if (ctx == null) return cached;
        ensureObserver(ctx);
        long now = SystemClock.uptimeMillis();
        if (now - lastFetchMs > 1200L) {
            refresh(ctx);
        }
        return cached;
    }

    public static Settings getCached() {
        return cached;
    }

    private static void ensureObserver(final Context ctx) {
        if (observerRegistered) return;
        synchronized (RemoteSettings.class) {
            if (observerRegistered) return;
            try {
                final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
                app.getContentResolver().registerContentObserver(
                        Settings.CONTENT_URI,
                        true,
                        new ContentObserver(new Handler(Looper.getMainLooper())) {
                            @Override
                            public void onChange(boolean selfChange) {
                                lastFetchMs = 0L;
                                refresh(app);
                            }
                        });
                observerRegistered = true;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void refresh(Context ctx) {
        lastFetchMs = SystemClock.uptimeMillis();
        try {
            Bundle b = ctx.getContentResolver().call(Settings.CONTENT_URI, SettingsProvider.METHOD_GET, null, null);
            if (b != null && !b.isEmpty()) {
                cached = Settings.fromBundle(b);
            }
        } catch (Throwable ignored) {
        }
    }
}
