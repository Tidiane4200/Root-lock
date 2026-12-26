package dev.flexy.taskflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.taskflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "taskflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_INTENSITY = "intensity";
    public static final String KEY_SIDE_SCALE = "side_scale";
    public static final String KEY_SIDE_ALPHA = "side_alpha";

    public static final int STYLE_COVERFLOW = 0;
    public static final int STYLE_WHEEL = 1;
    public static final int STYLE_DEPTH_FAN = 2;
    public static final int STYLE_CUBE_3D = 3;
    public static final int STYLE_ARCH = 4;
    public static final int STYLE_TILT_PERSPECTIVE = 5;
    public static final int STYLE_ZOOM_FOCUS = 6;
    public static final int STYLE_WAVE = 7;
    public static final int STYLE_FLIP_3D = 8;
    public static final int STYLE_ACCORDION = 9;

    public static final String[] STYLE_NAMES = new String[] {
            "CoverFlow 3D",
            "Roue / Carrousel",
            "Cascade Profonde",
            "Cube 3D",
            "Arche Inversée",
            "Perspective Tilt",
            "Zoom Focus",
            "Vague Fluide",
            "Flip 3D",
            "Accordéon 3D"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Les applis récentes s'inclinent en 3D face à la carte centrale",
            "Défilement en arc de cercle vers le bas façon roue",
            "Effet éventail avec retrait en profondeur des cartes voisines",
            "Rotation 3D prononcée autour des bords de chaque carte",
            "Courbe élégante vers le haut au défilement",
            "Inclinaison 3D horizontale et verticale façon cartes posées",
            "Met fortement en avant l'appli centrale avec retrait des côtés",
            "Ondulation verticale sinusoïdale douce au passage",
            "Retournement 3D spectaculaire sur les bords",
            "Compression latérale fluide + légère perspective"
    };

    public boolean enabled = true;
    public int style = STYLE_COVERFLOW;
    public int intensity = 100;
    public int sideScale = 88; // 65..100 (%)
    public int sideAlpha = 72; // 25..100 (%)

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_COVERFLOW), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(p.getInt(KEY_INTENSITY, 100), 30, 180);
        s.sideScale = clamp(p.getInt(KEY_SIDE_SCALE, 88), 65, 100);
        s.sideAlpha = clamp(p.getInt(KEY_SIDE_ALPHA, 72), 25, 100);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_COVERFLOW), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(b.getInt(KEY_INTENSITY, 100), 30, 180);
        s.sideScale = clamp(b.getInt(KEY_SIDE_SCALE, 88), 65, 100);
        s.sideAlpha = clamp(b.getInt(KEY_SIDE_ALPHA, 72), 25, 100);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_INTENSITY, intensity)
                .putInt(KEY_SIDE_SCALE, sideScale)
                .putInt(KEY_SIDE_ALPHA, sideAlpha)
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
