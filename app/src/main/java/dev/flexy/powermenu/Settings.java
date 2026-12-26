package dev.flexy.powermenu;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.powermenu.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "powermenu_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_SOFT_REBOOT = "soft_reboot";
    public static final String KEY_RESTART_LAUNCHER = "restart_launcher";
    public static final String KEY_CONFIRM = "confirm";

    public boolean enabled = true;
    public boolean showSoftReboot = true;
    public boolean showRestartLauncher = false;
    public boolean requireConfirm = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.showSoftReboot = p.getBoolean(KEY_SOFT_REBOOT, true);
        s.showRestartLauncher = p.getBoolean(KEY_RESTART_LAUNCHER, false);
        s.requireConfirm = p.getBoolean(KEY_CONFIRM, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.showSoftReboot = b.getBoolean(KEY_SOFT_REBOOT, true);
        s.showRestartLauncher = b.getBoolean(KEY_RESTART_LAUNCHER, false);
        s.requireConfirm = b.getBoolean(KEY_CONFIRM, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putBoolean(KEY_SOFT_REBOOT, showSoftReboot)
                .putBoolean(KEY_RESTART_LAUNCHER, showRestartLauncher)
                .putBoolean(KEY_CONFIRM, requireConfirm)
                .apply();
        try {
            ctx.getContentResolver().notifyChange(CONTENT_URI, null);
        } catch (Throwable ignored) {
        }
    }
}
