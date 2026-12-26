package dev.flexy.folderflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.folderflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "folderflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_DURATION = "duration_ms";
    public static final String KEY_BOUNCE = "bounce";

    public static final int STYLE_IOS_POP = 0;
    public static final int STYLE_WAVE_BLUR = 1;
    public static final int STYLE_FLIP_3D = 2;
    public static final int STYLE_CASCADE_ZOOM = 3;
    public static final int STYLE_DEPTH_RISE = 4;
    public static final int STYLE_STEALTH_SNAP = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "iOS Pop Élastique",
            "Vague & Blur",
            "Flip 3D",
            "Cascade Zoom",
            "Élévation Fluide",
            "Stealth Snap"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Ouverture élastique depuis 72% avec léger rebond organique",
            "Déploiement souple en vague verticale avec fondu progressif",
            "Retournement 3D spectaculaire en perspective à l'ouverture",
            "Apparition en cascade décalée des icônes du dossier",
            "Élévation fluide par le bas avec zoom doux et transparence",
            "Apparition ultra-rapide et discrète sans rebond superflu"
    };

    public boolean enabled = true;
    public int style = STYLE_IOS_POP;
    public int durationMs = 320;
    public int bounce = 45;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_IOS_POP), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION, 320), 180, 650);
        s.bounce = clamp(p.getInt(KEY_BOUNCE, 45), 0, 100);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_IOS_POP), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION, 320), 180, 650);
        s.bounce = clamp(b.getInt(KEY_BOUNCE, 45), 0, 100);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_DURATION, durationMs)
                .putInt(KEY_BOUNCE, bounce)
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
