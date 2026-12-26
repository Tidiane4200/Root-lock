package dev.flexy.volumeflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.volumeflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "volumeflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_SIDE = "side";
    public static final String KEY_TIMEOUT_MS = "timeout_ms";
    public static final String KEY_SHOW_PERCENT = "show_percent";

    public static final int STYLE_LIQUID_GLASS = 0;
    public static final int STYLE_HYPEROS_PILL = 1;
    public static final int STYLE_MINIMAL_TOP = 2;
    public static final int STYLE_NOTHING_MATRIX = 3;
    public static final int STYLE_NEON_CYBER = 4;
    public static final int STYLE_SAMSUNG_GLASS = 5;

    public static final int SIDE_RIGHT = 0;
    public static final int SIDE_LEFT = 1;

    public static final String[] STYLE_NAMES = new String[] {
            "iOS 26 Liquid Glass",
            "HyperOS Pilule Élastique",
            "Barre Haute Minimal",
            "Nothing Matrix",
            "Neon Cyber Glow",
            "Samsung Glass+"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Pilule en verre liquide translucide avec reflets spéculaires et rebond 120 Hz",
            "Capsule sombre mate qui s'étire élastiquement aux extrémités 0% et 100%",
            "Fine barre horizontale épurée en haut de l'écran, discrète et ultra-fluide",
            "Matrice de points LED lumineux inspirée de Nothing OS avec indicateur rétro",
            "Contour néon cyan-magenta lumineux à halo cybernétique animé",
            "Verre dépoli One UI avec dégradé bleu Samsung lumineux et finitions nettes"
    };

    public static final String[] SIDE_NAMES = new String[] {
            "Droite",
            "Gauche"
    };

    public boolean enabled = true;
    public int style = STYLE_LIQUID_GLASS;
    public int side = SIDE_RIGHT;
    public int timeoutMs = 2400;
    public boolean showPercent = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_LIQUID_GLASS), 0, STYLE_NAMES.length - 1);
        s.side = clamp(p.getInt(KEY_SIDE, SIDE_RIGHT), 0, 1);
        s.timeoutMs = clamp(p.getInt(KEY_TIMEOUT_MS, 2400), 1500, 4500);
        s.showPercent = p.getBoolean(KEY_SHOW_PERCENT, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_LIQUID_GLASS), 0, STYLE_NAMES.length - 1);
        s.side = clamp(b.getInt(KEY_SIDE, SIDE_RIGHT), 0, 1);
        s.timeoutMs = clamp(b.getInt(KEY_TIMEOUT_MS, 2400), 1500, 4500);
        s.showPercent = b.getBoolean(KEY_SHOW_PERCENT, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_SIDE, side)
                .putInt(KEY_TIMEOUT_MS, timeoutMs)
                .putBoolean(KEY_SHOW_PERCENT, showPercent)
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
