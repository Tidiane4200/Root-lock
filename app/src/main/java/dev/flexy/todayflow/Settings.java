package dev.flexy.todayflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.todayflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "todayflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_SWIPE_DP = "swipe_dp";
    public static final String KEY_BLUR_RADIUS = "blur_radius";
    public static final String KEY_DIM_ALPHA = "dim_alpha";
    public static final String KEY_SHOW_HEADER = "show_header";
    public static final String KEY_HAPTIC = "haptic";

    public boolean enabled = true;
    public int swipeDp = 52;       // 30..100 dp
    public int blurRadius = 64;    // 0..120 px
    public int dimAlpha = 42;      // 10..80 (%)
    public boolean showHeader = true;
    public boolean haptic = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.swipeDp = clamp(p.getInt(KEY_SWIPE_DP, 52), 30, 100);
        s.blurRadius = clamp(p.getInt(KEY_BLUR_RADIUS, 64), 0, 120);
        s.dimAlpha = clamp(p.getInt(KEY_DIM_ALPHA, 42), 10, 80);
        s.showHeader = p.getBoolean(KEY_SHOW_HEADER, true);
        s.haptic = p.getBoolean(KEY_HAPTIC, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.swipeDp = clamp(b.getInt(KEY_SWIPE_DP, 52), 30, 100);
        s.blurRadius = clamp(b.getInt(KEY_BLUR_RADIUS, 64), 0, 120);
        s.dimAlpha = clamp(b.getInt(KEY_DIM_ALPHA, 42), 10, 80);
        s.showHeader = b.getBoolean(KEY_SHOW_HEADER, true);
        s.haptic = b.getBoolean(KEY_HAPTIC, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_SWIPE_DP, swipeDp)
                .putInt(KEY_BLUR_RADIUS, blurRadius)
                .putInt(KEY_DIM_ALPHA, dimAlpha)
                .putBoolean(KEY_SHOW_HEADER, showHeader)
                .putBoolean(KEY_HAPTIC, haptic)
                .apply();
        try {
            ctx.getContentResolver().notifyChange(CONTENT_URI, null);
        } catch (Throwable ignored) {
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
