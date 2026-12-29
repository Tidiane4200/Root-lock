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

    public static final int STYLE_PORTAL_RIPPLE = 0;
    public static final int STYLE_VORTEX_BLOOM = 1;
    public static final int STYLE_WARP_TUNNEL = 2;
    public static final int STYLE_LIQUID_SPLASH = 3;
    public static final int STYLE_PRISM_BURST = 4;
    public static final int STYLE_HYPEROS_KINETIC = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "Portal Ripple",
            "Vortex Bloom",
            "Warp Tunnel",
            "Liquid Splash",
            "Prism Burst",
            "HyperOS Kinetic"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Anneau de portail verre chromatique en expansion depuis l'icône",
            "Pétales lumineux en spirale et floraison d'énergie radiale",
            "Traînées lumineuses hyper-vitesse convergeant vers l'icône",
            "Onde de gouttelettes organiques à amortissement ressort",
            "Rayons géométriques nets et halo prismatique depuis l'icône",
            "Ressort d'icône nerveux et balayage lumineux verre directionnel"
    };

    public boolean enabled = true;
    public int style = STYLE_PORTAL_RIPPLE;
    public int speedPercent = 95;
    public int bounce = 50;
    public int scaleStart = 88;
    public boolean iconFeedback = true;
    public boolean windowTransition = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_PORTAL_RIPPLE), 0, STYLE_NAMES.length - 1);
        s.speedPercent = clamp(p.getInt(KEY_SPEED_PERCENT, 95), 40, 160);
        s.bounce = clamp(p.getInt(KEY_BOUNCE, 50), 0, 100);
        s.scaleStart = clamp(p.getInt(KEY_SCALE_START, 88), 70, 115);
        s.iconFeedback = p.getBoolean(KEY_ICON_FEEDBACK, true);
        s.windowTransition = p.getBoolean(KEY_WINDOW_TRANSITION, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_PORTAL_RIPPLE), 0, STYLE_NAMES.length - 1);
        s.speedPercent = clamp(b.getInt(KEY_SPEED_PERCENT, 95), 40, 160);
        s.bounce = clamp(b.getInt(KEY_BOUNCE, 50), 0, 100);
        s.scaleStart = clamp(b.getInt(KEY_SCALE_START, 88), 70, 115);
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
