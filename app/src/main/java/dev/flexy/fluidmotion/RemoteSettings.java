package dev.flexy.fluidmotion;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

final class RemoteSettings {
    private static Handler handler;
    private static Runnable fetchTask;
    private static volatile Bundle values = new Bundle();
    private static volatile boolean loaded;
    private static volatile long lastRetryMs;

    private RemoteSettings() {
    }

    static Bundle get() {
        if (!loaded && handler != null && fetchTask != null) {
            long now = SystemClock.uptimeMillis();
            if (now - lastRetryMs > 1500L) {
                lastRetryMs = now;
                handler.post(fetchTask);
            }
        }
        Bundle b = values;
        return b != null ? b : new Bundle();
    }

    static synchronized void watch() {
        if (handler != null) {
            if (!loaded && fetchTask != null) {
                long now = SystemClock.uptimeMillis();
                if (now - lastRetryMs > 1500L) {
                    lastRetryMs = now;
                    handler.post(fetchTask);
                }
            }
            return;
        }
        Context ctx;
        try {
            ctx = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication")
                    .invoke(null);
        } catch (Throwable t) {
            XLog.e("settings watch", t);
            return;
        }
        if (ctx == null) {
            return;
        }
        try {
            HandlerThread thread = new HandlerThread("FluidMotionSettings");
            thread.start();
            handler = new Handler(thread.getLooper());
            final ContentResolver resolver = ctx.getContentResolver();
            fetchTask = () -> {
                try {
                    Bundle b = resolver.call(Settings.URI, SettingsProvider.METHOD_GET, null, null);
                    if (b != null) {
                        values = b;
                        loaded = true;
                    }
                } catch (Throwable t) {
                    XLog.e("settings unavailable", t);
                }
            };
            resolver.registerContentObserver(Settings.URI, false, new ContentObserver(handler) {
                @Override
                public void onChange(boolean selfChange) {
                    if (fetchTask != null) {
                        fetchTask.run();
                    }
                }
            });
            lastRetryMs = SystemClock.uptimeMillis();
            handler.post(fetchTask);
        } catch (Throwable t) {
            XLog.e("settings watcher init failed", t);
        }
    }
}
