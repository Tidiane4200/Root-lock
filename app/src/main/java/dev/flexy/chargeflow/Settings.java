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
            "Apple MagSafe",
            "HyperOS Capsule",
            "ColorOS / OxygenOS",
            "Nothing OS",
            "One UI Minimal",
            "Monochrome OLED",
            "Google Pixel",
            "Liquid Glass",
            "Amber Warm",
            "Minimal Line"
    };

    public static final String[] WIRED_DESCS = new String[] {
            "Pilule USB-C épurée avec éclair vert MagSafe (#30D158) et pourcentage net",
            "Capsule givrée minimaliste s'élevant proprement depuis le bas",
            "Arc émeraude précis au-dessus du port USB-C avec lecture en watts",
            "Barre batterie dot-matrix monochrome et pourcentage typographique net",
            "Barre lumineuse USB-C douce et indicateur de charge One UI épuré",
            "Noir pur OLED et filet blanc architectural ultra-fin (économe)",
            "Pilule Material You à surface tonale subtile et barre de progression",
            "Capsule en verre dépoli monochrome à liseré spéculaire blanc",
            "Pilule tungstène ambrée chaleureuse et minimaliste près du port",
            "Ligne de progression ultra-fine unique au-dessus du port USB-C"
    };

    public static final String[] WIRELESS_DESCS = new String[] {
            "Anneau MagSafe vert précis (#30D158) centré avec éclair et pourcentage iOS",
            "Capsule givrée minimaliste centrée sur la bobine avec anneau discret",
            "Arc émeraude minimaliste centré avec affichage précis de la puissance",
            "Anneau dot-matrix monochrome centré et compteur pixel épuré",
            "Anneau fin One UI centré avec pulsation douce et typographie nette",
            "Anneau blanc architectural ultra-fin sur fond noir pur OLED",
            "Pilule Material You centrée avec anneau de progression tonal",
            "Disque en verre dépoli monochrome avec fin reflet spéculaire blanc",
            "Anneau et pilule tungstène ambrés centrés sur la bobine",
            "Filet horizontal de progression ultra-fin centré avec pourcentage net"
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
