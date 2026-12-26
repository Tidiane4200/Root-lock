package dev.flexy.pageflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.pageflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "pageflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_INTENSITY = "intensity";
    public static final String KEY_FADE = "fade";
    public static final String KEY_APPLY_HOME = "apply_home";
    public static final String KEY_APPLY_DRAWER = "apply_drawer";

    public static final int STYLE_CUBE_OUT = 0;
    public static final int STYLE_CUBE_IN = 1;
    public static final int STYLE_DEPTH_STACK = 2;
    public static final int STYLE_WHEEL = 3;
    public static final int STYLE_ACCORDION = 4;
    public static final int STYLE_FLIP_3D = 5;
    public static final int STYLE_ZOOM_OUT = 6;
    public static final int STYLE_WINDMILL = 7;
    public static final int STYLE_TABLET = 8;
    public static final int STYLE_WAVE = 9;

    public static final String[] STYLE_NAMES = new String[] {
            "Cube 3D (Extérieur)",
            "Cube 3D (Intérieur)",
            "Depth Stack (Cartes)",
            "Roue / Carrousel",
            "Accordéon",
            "Flip 3D (Retournement)",
            "Zoom Profond",
            "Moulinet (Windmill)",
            "Tablette 3D",
            "Vague Parallaxe"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Rotation sur les faces extérieures d'un cube 3D",
            "Rotation à l'intérieur d'une salle 3D",
            "La page sortante recule pendant que la nouvelle glisse par-dessus",
            "Éventail fluide tournant depuis le bas de l'écran",
            "Compression horizontale souple entre les pages",
            "Retournement 3D spectaculaire autour du centre",
            "Dézoom élégant avec fondu doux au changement de page",
            "Balancier fluide suspendu par le haut de l'écran",
            "Panneaux inclinés en 3D façon tablette",
            "Ondulation verticale + léger tilt 3D"
    };

    public boolean enabled = true;
    public int style = STYLE_CUBE_OUT;
    public int intensity = 100;
    public boolean fade = true;
    public boolean applyHome = true;
    public boolean applyDrawer = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_CUBE_OUT), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(p.getInt(KEY_INTENSITY, 100), 30, 180);
        s.fade = p.getBoolean(KEY_FADE, true);
        s.applyHome = p.getBoolean(KEY_APPLY_HOME, true);
        s.applyDrawer = p.getBoolean(KEY_APPLY_DRAWER, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_CUBE_OUT), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(b.getInt(KEY_INTENSITY, 100), 30, 180);
        s.fade = b.getBoolean(KEY_FADE, true);
        s.applyHome = b.getBoolean(KEY_APPLY_HOME, true);
        s.applyDrawer = b.getBoolean(KEY_APPLY_DRAWER, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_INTENSITY, intensity)
                .putBoolean(KEY_FADE, fade)
                .putBoolean(KEY_APPLY_HOME, applyHome)
                .putBoolean(KEY_APPLY_DRAWER, applyDrawer)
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
