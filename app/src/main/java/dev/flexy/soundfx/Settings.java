package dev.flexy.soundfx;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.soundfx.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "soundfx_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_PACK = "pack";
    public static final String KEY_VOLUME = "volume";
    public static final String KEY_RESPECT_SILENT = "respect_silent";
    public static final String KEY_ON_LOCK = "on_lock";
    public static final String KEY_ON_UNLOCK = "on_unlock";
    public static final String KEY_ON_CHARGE = "on_charge";
    public static final String KEY_ON_SCREENSHOT = "on_screenshot";

    public static final int PACK_IOS = 0;
    public static final int PACK_NOTHING = 1;
    public static final int PACK_PIXEL = 2;
    public static final int PACK_CYBER = 3;
    public static final int PACK_ZEN = 4;

    public static final String[] PACK_NAMES = new String[] {
            "Apple iOS",
            "Nothing OS",
            "Google Pixel",
            "Cyber Sci-Fi",
            "Zen Bois & Verre"
    };

    public static final String[] PACK_DESCS = new String[] {
            "Clic de verre chaleureux, accord harmonique doux, carillon de charge 2 notes et obturateur mécanique",
            "Clics percussifs minimalistes dot-matrix, micro-synthé sec, ping rétro et déclencheur numérique",
            "Marimba boisé chaleureux, montée aérienne à 2 tons, floraison harmonique de charge et tapotement doux",
            "Carillon FM cristallin, balayage harmonique chatoyant, arpège plasma et impulsion laser",
            "Kalimba en bois organique et harmoniques de cloche en verre, ultra-doux et apaisant"
    };

    public boolean enabled = true;
    public int pack = PACK_IOS;
    public int volume = 75;
    public boolean respectSilent = true;
    public boolean onLock = true;
    public boolean onUnlock = true;
    public boolean onCharge = true;
    public boolean onScreenshot = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.pack = clamp(p.getInt(KEY_PACK, PACK_IOS), 0, PACK_NAMES.length - 1);
        s.volume = clamp(p.getInt(KEY_VOLUME, 75), 10, 100);
        s.respectSilent = p.getBoolean(KEY_RESPECT_SILENT, true);
        s.onLock = p.getBoolean(KEY_ON_LOCK, true);
        s.onUnlock = p.getBoolean(KEY_ON_UNLOCK, true);
        s.onCharge = p.getBoolean(KEY_ON_CHARGE, true);
        s.onScreenshot = p.getBoolean(KEY_ON_SCREENSHOT, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.pack = clamp(b.getInt(KEY_PACK, PACK_IOS), 0, PACK_NAMES.length - 1);
        s.volume = clamp(b.getInt(KEY_VOLUME, 75), 10, 100);
        s.respectSilent = b.getBoolean(KEY_RESPECT_SILENT, true);
        s.onLock = b.getBoolean(KEY_ON_LOCK, true);
        s.onUnlock = b.getBoolean(KEY_ON_UNLOCK, true);
        s.onCharge = b.getBoolean(KEY_ON_CHARGE, true);
        s.onScreenshot = b.getBoolean(KEY_ON_SCREENSHOT, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_PACK, pack)
                .putInt(KEY_VOLUME, volume)
                .putBoolean(KEY_RESPECT_SILENT, respectSilent)
                .putBoolean(KEY_ON_LOCK, onLock)
                .putBoolean(KEY_ON_UNLOCK, onUnlock)
                .putBoolean(KEY_ON_CHARGE, onCharge)
                .putBoolean(KEY_ON_SCREENSHOT, onScreenshot)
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
