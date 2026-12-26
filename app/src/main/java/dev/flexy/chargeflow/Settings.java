package dev.flexy.chargeflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.chargeflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "chargeflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_WIRED_STYLE = "wired_style";
    public static final String KEY_WIRELESS_STYLE = "wireless_style";
    public static final String KEY_DURATION_MS = "duration_ms";
    public static final String KEY_COLOR_MODE = "color_mode";
    public static final String KEY_SHOW_WATTS = "show_watts";
    public static final String KEY_DIM_BG = "dim_bg";

    public static final int PAIR_MAGSAFE = 0;
    public static final int PAIR_HYPEROS = 1;
    public static final int PAIR_COLOROS = 2;
    public static final int PAIR_NEON_CYBER = 3;
    public static final int PAIR_AURORA = 4;
    public static final int PAIR_PLASMA = 5;
    public static final int PAIR_PIXEL = 6;
    public static final int PAIR_LIQUID_GLASS = 7;
    public static final int PAIR_WARP = 8;
    public static final int PAIR_SONAR = 9;

    public static final String[] PAIR_NAMES = new String[] {
            "Apple MagSafe & Pilule",
            "HyperOS Surge & Orbite",
            "ColorOS SuperVOOC Liquide",
            "Neon Cyber Pulse",
            "Galaxy Aurora",
            "Plasma Vortex",
            "Pixel Minimal Ring",
            "Liquid Glass",
            "Warp Speed Starfield",
            "Sonar Ripple"
    };

    public static final String[] WIRED_DESCS = new String[] {
            "Pilule lumineuse jaillissant du port USB-C avec onde",
            "Flux de particules montantes vers une turbine centrale",
            "Vague liquide fluorescente + bulles depuis le bas",
            "Éclair néon grimpant vers un hexagone lumineux",
            "Rideau d'aurore boréale s'élevant du port USB-C",
            "Arcs électriques plasma + étincelles montantes",
            "Pilule Material Expressive épurée avec rebond",
            "Goutte de verre translucide montant du bas",
            "Faisceaux hyperespace fusant verticalement",
            "Double arc sonar montant depuis le port USB-C"
    };

    public static final String[] WIRELESS_DESCS = new String[] {
            "Anneau circulaire MagSafe lumineux au centre",
            "Double anneau orbital avec particules en spirale",
            "Sphère liquide pulsante au centre de la bobine",
            "Radar cybernétique néon à anneaux rotatifs",
            "Halo aurore circulaire multicolore au centre",
            "Vortex plasma rotatif en 3 bras lumineux",
            "Anneau circulaire minimaliste pur ultra-net",
            "Disque de verre dépoli avec ondes de réfraction",
            "Rayons hyperespace convergeant vers la bobine",
            "Ondes sonar concentriques depuis le centre"
    };

    public static final String[] COLOR_NAMES = new String[] {
            "Auto (selon batterie)",
            "Vert Émeraude",
            "Cyan Électrique",
            "Bleu Samsung",
            "Violet Néon",
            "Or / Super Fast",
            "Rose Cyber"
    };

    public boolean enabled = true;
    public int wiredStyle = PAIR_MAGSAFE;
    public int wirelessStyle = PAIR_MAGSAFE;
    public int durationMs = 3400;
    public int colorMode = 0;
    public boolean showWatts = true;
    public boolean dimBg = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.wiredStyle = clamp(p.getInt(KEY_WIRED_STYLE, PAIR_MAGSAFE), 0, PAIR_NAMES.length - 1);
        s.wirelessStyle = clamp(p.getInt(KEY_WIRELESS_STYLE, PAIR_MAGSAFE), 0, PAIR_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION_MS, 3400), 1800, 6500);
        s.colorMode = clamp(p.getInt(KEY_COLOR_MODE, 0), 0, COLOR_NAMES.length - 1);
        s.showWatts = p.getBoolean(KEY_SHOW_WATTS, true);
        s.dimBg = p.getBoolean(KEY_DIM_BG, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.wiredStyle = clamp(b.getInt(KEY_WIRED_STYLE, PAIR_MAGSAFE), 0, PAIR_NAMES.length - 1);
        s.wirelessStyle = clamp(b.getInt(KEY_WIRELESS_STYLE, PAIR_MAGSAFE), 0, PAIR_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION_MS, 3400), 1800, 6500);
        s.colorMode = clamp(b.getInt(KEY_COLOR_MODE, 0), 0, COLOR_NAMES.length - 1);
        s.showWatts = b.getBoolean(KEY_SHOW_WATTS, true);
        s.dimBg = b.getBoolean(KEY_DIM_BG, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_WIRED_STYLE, wiredStyle)
                .putInt(KEY_WIRELESS_STYLE, wirelessStyle)
                .putInt(KEY_DURATION_MS, durationMs)
                .putInt(KEY_COLOR_MODE, colorMode)
                .putBoolean(KEY_SHOW_WATTS, showWatts)
                .putBoolean(KEY_DIM_BG, dimBg)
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
