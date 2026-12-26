package dev.flexy.screenfx;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.screenfx.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "screenfx_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_DURATION_MS = "duration_ms";
    public static final String KEY_ON_WAKE = "on_wake";

    public static final int STYLE_PIXEL_WAVE = 0;
    public static final int STYLE_CRT_TV = 1;
    public static final int STYLE_CINEMA_CURTAIN = 2;
    public static final int STYLE_CIRCULAR_IRIS = 3;
    public static final int STYLE_AURORA_FLASH = 4;
    public static final int STYLE_RADIAL_HALO = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "Onde Bouton Power (Pixel)",
            "Vieille TV CRT",
            "Rideau Cinéma",
            "Iris Circulaire",
            "Aurore Flash",
            "Halo Radial"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Onde radiale fluide partant du bouton Power latéral façon Google Pixel",
            "Effet cathodique rétro : ligne blanche centrale lumineuse puis point phosphore",
            "Doubles rideaux noirs verticaux avec liseré doré façon salle de cinéma",
            "Diaphragme circulaire net s'ouvrant et se refermant depuis le centre",
            "Voile d'aurore boréale iridescent balayant l'écran à 120 Hz",
            "Halo lumineux concentrique doux qui éclaire puis révèle tout l'écran"
    };

    public boolean enabled = true;
    public int style = STYLE_PIXEL_WAVE;
    public int durationMs = 480;
    public boolean onWake = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_PIXEL_WAVE), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION_MS, 480), 260, 900);
        s.onWake = p.getBoolean(KEY_ON_WAKE, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_PIXEL_WAVE), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION_MS, 480), 260, 900);
        s.onWake = b.getBoolean(KEY_ON_WAKE, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_DURATION_MS, durationMs)
                .putBoolean(KEY_ON_WAKE, onWake)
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
