package dev.flexy.backflow;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.backflow.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "backflow_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_COLOR_MODE = "color_mode";
    public static final String KEY_SIZE_SCALE = "size_scale";
    public static final String KEY_HAPTIC = "haptic_on_trigger";

    public static final int STYLE_LIQUID_GLASS = 0;
    public static final int STYLE_PIXEL_EXPRESSIVE = 1;
    public static final int STYLE_IOS_CHEVRON = 2;
    public static final int STYLE_NEON_GLOW = 3;
    public static final int STYLE_POINT_MINIMAL = 4;
    public static final int STYLE_ARC_AURORE = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "Liquid Glass",
            "Pixel Expressive",
            "iOS Chevron",
            "Neon Glow",
            "Point Minimal",
            "Arc Aurore"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Pilule translucide en verre dépoli avec reflet lumineux",
            "Goutte organique Material You qui s'étire au geste",
            "Chevron épuré et flottant façon iOS",
            "Contour néon brillant avec halo lumineux dynamique",
            "Indicateur minimaliste à point central et flèche fine",
            "Arc lumineux incurvé le long du bord de l'écran"
    };

    public static final String[] COLOR_NAMES = new String[] {
            "Auto / Bleu",
            "Cyan",
            "Violet",
            "Émeraude",
            "Rose",
            "Blanc Pur"
    };

    public static final int[] COLOR_VALUES = new int[] {
            Color.parseColor("#3B82F6"),
            Color.parseColor("#06B6D4"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#10B981"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#FFFFFF")
    };

    public boolean enabled = true;
    public int style = STYLE_LIQUID_GLASS;
    public int colorMode = 0;
    public int sizeScale = 100;
    public boolean hapticOnTrigger = true;

    public int resolveAccentColor() {
        int idx = clamp(colorMode, 0, COLOR_VALUES.length - 1);
        return COLOR_VALUES[idx];
    }

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_LIQUID_GLASS), 0, STYLE_NAMES.length - 1);
        s.colorMode = clamp(p.getInt(KEY_COLOR_MODE, 0), 0, COLOR_VALUES.length - 1);
        s.sizeScale = clamp(p.getInt(KEY_SIZE_SCALE, 100), 70, 140);
        s.hapticOnTrigger = p.getBoolean(KEY_HAPTIC, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_LIQUID_GLASS), 0, STYLE_NAMES.length - 1);
        s.colorMode = clamp(b.getInt(KEY_COLOR_MODE, 0), 0, COLOR_VALUES.length - 1);
        s.sizeScale = clamp(b.getInt(KEY_SIZE_SCALE, 100), 70, 140);
        s.hapticOnTrigger = b.getBoolean(KEY_HAPTIC, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_COLOR_MODE, colorMode)
                .putInt(KEY_SIZE_SCALE, sizeScale)
                .putBoolean(KEY_HAPTIC, hapticOnTrigger)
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
