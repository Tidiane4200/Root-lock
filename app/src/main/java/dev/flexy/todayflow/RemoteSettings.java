package dev.flexy.todayflow;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

final class RemoteSettings {
    private static volatile Settings cached = new Settings();
    private static volatile long lastFetchMs = 0L;
    private static volatile boolean observerRegistered = false;
    private static final long MIN_REFRESH_MS = 2500L;

    static Settings get(Context ctx) {
        if (ctx == null) return cached;
        Context appCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        ensureObserver(appCtx);
        long now = SystemClock.uptimeMillis();
        if (now - lastFetchMs > MIN_REFRESH_MS) {
            refresh(appCtx);
        }
        return cached;
    }

    private static void ensureObserver(final Context appCtx) {
        if (observerRegistered) return;
        synchronized (RemoteSettings.class) {
            if (observerRegistered) return;
            try {
                appCtx.getContentResolver().registerContentObserver(
                        Settings.CONTENT_URI,
                        true,
                        new ContentObserver(new Handler(Looper.getMainLooper())) {
                            @Override
                            public void onChange(boolean selfChange) {
                                refresh(appCtx);
                            }
                        }
                );
                observerRegistered = true;
            } catch (Throwable ignored) {
            }
        }
    }

    static void refresh(Context ctx) {
        try {
            Bundle b = ctx.getContentResolver().call(Settings.CONTENT_URI, "get", null, null);
            if (b != null) {
                cached = Settings.fromBundle(b);
                lastFetchMs = SystemClock.uptimeMillis();
            }
        } catch (Throwable ignored) {
        }
    }
}
