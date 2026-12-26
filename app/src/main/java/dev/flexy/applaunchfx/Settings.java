package dev.flexy.applaunchfx;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.applaunchfx.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "applaunchfx_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_SPEED_PERCENT = "speed_percent";
    public static final String KEY_BOUNCE = "bounce";
    public static final String KEY_SCALE_START = "scale_start";
    public static final String KEY_ICON_FEEDBACK = "icon_feedback";
    public static final String KEY_WINDOW_TRANSITION = "window_transition";

    public static final int STYLE_HYPEROS_SPRING = 0;
    public static final int STYLE_IOS_FLUID = 1;
    public static final int STYLE_ULTRA_SNAPPY = 2;
    public static final int STYLE_CINEMA_FADE = 3;
    public static final int STYLE_ELASTIC_POP = 4;
    public static final int STYLE_SLIDE_ZOOM = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "HyperOS Ressort",
            "iOS Fluide",
            "Ultra Snappy",
            "Cinéma Fondu",
            "Élastique Pop",
            "Glissement Zoom"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Ressort vif et nerveux avec zoom rapide à l'ouverture",
            "Zoom soyeux à amortissement critique et fondu délicat",
            "Décélération ultra-rapide 0.6x sans aucune latence",
            "Échelle douce et élégante accompagnée d'un fondu profond",
            "Rebond élastique ludique sur l'icône et la fenêtre lancée",
            "Subtil glissement vers le haut combiné à un zoom fluide"
    };

    public boolean enabled = true;
    public int style = STYLE_HYPEROS_SPRING;
    public int speedPercent = 80;
    public int bounce = 45;
    public int scaleStart = 86;
    public boolean iconFeedback = true;
    public boolean windowTransition = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_HYPEROS_SPRING), 0, STYLE_NAMES.length - 1);
        s.speedPercent = clamp(p.getInt(KEY_SPEED_PERCENT, 80), 40, 160);
        s.bounce = clamp(p.getInt(KEY_BOUNCE, 45), 0, 100);
        s.scaleStart = clamp(p.getInt(KEY_SCALE_START, 86), 70, 115);
        s.iconFeedback = p.getBoolean(KEY_ICON_FEEDBACK, true);
        s.windowTransition = p.getBoolean(KEY_WINDOW_TRANSITION, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_HYPEROS_SPRING), 0, STYLE_NAMES.length - 1);
        s.speedPercent = clamp(b.getInt(KEY_SPEED_PERCENT, 80), 40, 160);
        s.bounce = clamp(b.getInt(KEY_BOUNCE, 45), 0, 100);
        s.scaleStart = clamp(b.getInt(KEY_SCALE_START, 86), 70, 115);
        s.iconFeedback = b.getBoolean(KEY_ICON_FEEDBACK, true);
        s.windowTransition = b.getBoolean(KEY_WINDOW_TRANSITION, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_SPEED_PERCENT, speedPercent)
                .putInt(KEY_BOUNCE, bounce)
                .putInt(KEY_SCALE_START, scaleStart)
                .putBoolean(KEY_ICON_FEEDBACK, iconFeedback)
                .putBoolean(KEY_WINDOW_TRANSITION, windowTransition)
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
