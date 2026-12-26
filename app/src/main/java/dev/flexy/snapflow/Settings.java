package dev.flexy.snapflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.snapflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "snapflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_DURATION_MS = "duration_ms";

    public static final int STYLE_APPLE_GLOW = 0;
    public static final int STYLE_CINEMA_SHUTTER = 1;
    public static final int STYLE_POLAROID_FLASH = 2;
    public static final int STYLE_NEON_PULSE = 3;
    public static final int STYLE_LIQUID_RIPPLE = 4;

    public static final String[] STYLE_NAMES = new String[] {
            "Apple Intelligence Glow",
            "Obturateur Cinéma",
            "Flash Polaroid",
            "Bordure Néon Pulse",
            "Onde Liquide"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Bordure lumineuse arc-en-ciel rotative épousant les coins arrondis de l'écran",
            "Volets d'obturateur cinéma rapides avec éclat lumineux de déclenchement",
            "Flash photographique blanc-or chaleureux avec cadre Polaroid instantané",
            "Double bordure néon cyber cyan-magenta pulsante avec viseurs d'angle",
            "Onde de choc liquide translucide se propageant du centre vers les bords"
    };

    public boolean enabled = true;
    public int style = STYLE_APPLE_GLOW;
    public int durationMs = 800;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_APPLE_GLOW), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION_MS, 800), 450, 1400);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_APPLE_GLOW), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION_MS, 800), 450, 1400);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_DURATION_MS, durationMs)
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
