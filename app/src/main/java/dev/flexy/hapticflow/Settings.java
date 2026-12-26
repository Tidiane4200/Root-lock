package dev.flexy.hapticflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.hapticflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "hapticflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STRENGTH = "strength";
    public static final String KEY_ON_PAGE_CHANGE = "on_page_change";
    public static final String KEY_ON_APP_DRAWER = "on_app_drawer";
    public static final String KEY_ON_FOLDER_OPEN = "on_folder_open";
    public static final String KEY_ON_VOLUME_STEP = "on_volume_step";
    public static final String KEY_ON_UNLOCK = "on_unlock";
    public static final String KEY_ON_CHARGE = "on_charge";

    public static final int STRENGTH_LIGHT = 0;
    public static final int STRENGTH_MEDIUM = 1;
    public static final int STRENGTH_HEAVY = 2;

    public static final String[] STRENGTH_NAMES = new String[] {
            "Léger (Tick)",
            "Moyen (Click)",
            "Sec (Heavy)"
    };

    public static final String[] STRENGTH_DESCS = new String[] {
            "Impulsion ultra-fine façon molette précise",
            "Clic équilibré façon Pixel / iOS Taptic",
            "Impact net et appuyé à chaque action"
    };

    public boolean enabled = true;
    public int strength = STRENGTH_MEDIUM;
    public boolean onPageChange = true;
    public boolean onAppDrawer = true;
    public boolean onFolderOpen = true;
    public boolean onVolumeStep = true;
    public boolean onUnlock = true;
    public boolean onCharge = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.strength = clamp(p.getInt(KEY_STRENGTH, STRENGTH_MEDIUM), 0, STRENGTH_NAMES.length - 1);
        s.onPageChange = p.getBoolean(KEY_ON_PAGE_CHANGE, true);
        s.onAppDrawer = p.getBoolean(KEY_ON_APP_DRAWER, true);
        s.onFolderOpen = p.getBoolean(KEY_ON_FOLDER_OPEN, true);
        s.onVolumeStep = p.getBoolean(KEY_ON_VOLUME_STEP, true);
        s.onUnlock = p.getBoolean(KEY_ON_UNLOCK, true);
        s.onCharge = p.getBoolean(KEY_ON_CHARGE, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.strength = clamp(b.getInt(KEY_STRENGTH, STRENGTH_MEDIUM), 0, STRENGTH_NAMES.length - 1);
        s.onPageChange = b.getBoolean(KEY_ON_PAGE_CHANGE, true);
        s.onAppDrawer = b.getBoolean(KEY_ON_APP_DRAWER, true);
        s.onFolderOpen = b.getBoolean(KEY_ON_FOLDER_OPEN, true);
        s.onVolumeStep = b.getBoolean(KEY_ON_VOLUME_STEP, true);
        s.onUnlock = b.getBoolean(KEY_ON_UNLOCK, true);
        s.onCharge = b.getBoolean(KEY_ON_CHARGE, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STRENGTH, strength)
                .putBoolean(KEY_ON_PAGE_CHANGE, onPageChange)
                .putBoolean(KEY_ON_APP_DRAWER, onAppDrawer)
                .putBoolean(KEY_ON_FOLDER_OPEN, onFolderOpen)
                .putBoolean(KEY_ON_VOLUME_STEP, onVolumeStep)
                .putBoolean(KEY_ON_UNLOCK, onUnlock)
                .putBoolean(KEY_ON_CHARGE, onCharge)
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
