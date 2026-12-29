package dev.flexy.verticalstack;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.verticalstack.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "verticalstack_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_INTENSITY = "intensity";
    public static final String KEY_FADE = "fade";
    public static final String KEY_VERTICAL_INDICATOR = "vertical_indicator";
    public static final String KEY_INVERT = "invert";
    public static final String KEY_HORIZ_PAGE = "horiz_page";
    public static final String KEY_VERTICAL_MODE = "vertical_mode";

    public static final int STYLE_IOS_STACK = 0;
    public static final int STYLE_BARREL_3D = 1;
    public static final int STYLE_DEPTH_DECK = 2;
    public static final int STYLE_CUBE_3D = 3;
    public static final int STYLE_FLIP_3D = 4;
    public static final int STYLE_ACCORDION = 5;
    public static final int STYLE_PARALLAX_ZOOM = 6;
    public static final int STYLE_CLEAN_SLIDE = 7;

    public static final String[] STYLE_NAMES = new String[] {
            "iOS Smart Stack",
            "Rouleau 3D (Barrel)",
            "Cartes Empilées (Deck)",
            "Cube 3D Vertical",
            "Retournement 3D (Flip)",
            "Accordéon Vertical",
            "Zoom Parallaxe",
            "Glissement Pur"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Défilement vertical fluide avec léger retrait en profondeur façon iPhone",
            "Rotation cylindrique 3D sur l'axe vertical avec perspective",
            "Le widget suivant glisse par-dessus pendant que l'ancien recule",
            "Effet cube 3D tournant de haut en bas",
            "Bascule de carte 3D autour du centre",
            "Compression souple en accordéon de haut en bas",
            "Effet parallaxe vertical avec zoom prononcé",
            "Transition verticale nette et minimaliste sans déformation"
    };

    public boolean enabled = true;
    public int style = STYLE_IOS_STACK;
    public int intensity = 100;
    public boolean fade = true;
    public boolean verticalIndicator = true;
    public boolean invert = false;
    public boolean horizPage = true;
    public boolean verticalMode = true;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_IOS_STACK), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(p.getInt(KEY_INTENSITY, 100), 30, 180);
        s.fade = p.getBoolean(KEY_FADE, true);
        s.verticalIndicator = p.getBoolean(KEY_VERTICAL_INDICATOR, true);
        s.invert = p.getBoolean(KEY_INVERT, false);
        s.horizPage = p.getBoolean(KEY_HORIZ_PAGE, true);
        s.verticalMode = p.getBoolean(KEY_VERTICAL_MODE, true);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_IOS_STACK), 0, STYLE_NAMES.length - 1);
        s.intensity = clamp(b.getInt(KEY_INTENSITY, 100), 30, 180);
        s.fade = b.getBoolean(KEY_FADE, true);
        s.verticalIndicator = b.getBoolean(KEY_VERTICAL_INDICATOR, true);
        s.invert = b.getBoolean(KEY_INVERT, false);
        s.horizPage = b.getBoolean(KEY_HORIZ_PAGE, true);
        s.verticalMode = b.getBoolean(KEY_VERTICAL_MODE, true);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_INTENSITY, intensity)
                .putBoolean(KEY_FADE, fade)
                .putBoolean(KEY_VERTICAL_INDICATOR, verticalIndicator)
                .putBoolean(KEY_INVERT, invert)
                .putBoolean(KEY_HORIZ_PAGE, horizPage)
                .putBoolean(KEY_VERTICAL_MODE, verticalMode)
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
