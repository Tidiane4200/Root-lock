package dev.flexy.fluidmotion;

import android.util.Log;
import de.robv.android.xposed.XposedBridge;

public final class XLog {
    private static final String TAG = "FluidMotion";

    private XLog() {
    }

    public static void i(String msg) {
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log("FluidMotion: " + msg);
        } catch (Throwable ignored) {
        }
    }

    public static void d(String msg) {
        try {
            Log.d(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg, Throwable t) {
        try {
            Log.e(TAG, msg, t);
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log("FluidMotion: " + msg + ": " + Log.getStackTraceString(t));
        } catch (Throwable ignored) {
        }
    }
}
