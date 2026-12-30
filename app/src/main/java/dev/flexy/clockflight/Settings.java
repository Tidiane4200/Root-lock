package dev.flexy.clockflight;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

public final class Settings {
    public static final String AUTHORITY = "dev.flexy.fluidlock.clockflight.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String FILE = "clockflight_prefs";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_STYLE = "style";
    public static final String KEY_DURATION_MS = "duration_ms";
    public static final String KEY_ARC_HEIGHT = "arc_height";
    public static final String KEY_HIDE_LOCK_CLOCK = "hide_lock_clock";
    public static final String KEY_HIDE_HOME_WIDGET = "hide_home_widget";

    public static final String KEY_WIDGET_COLOR = "widget_color_index";
    public static final String KEY_WIDGET_SHOW_DATE = "widget_show_date";
    public static final String KEY_WIDGET_SIZE_SP = "widget_size_sp";

    public static final String KEY_TARGET_X = "target_x";
    public static final String KEY_TARGET_Y = "target_y";
    public static final String KEY_TARGET_W = "target_w";
    public static final String KEY_TARGET_H = "target_h";
    public static final String KEY_TARGET_PKG = "target_pkg";

    public static final int STYLE_COLOROS_ARC = 0;
    public static final int STYLE_ONEGLASS_ARC = STYLE_COLOROS_ARC;
    public static final int STYLE_IOS_SPRING = 1;
    public static final int STYLE_HYPEROS_ZOOM = 2;
    public static final int STYLE_ORIGAMI_3D = 3;

    public static final String[] STYLE_NAMES = new String[] {
            "ColorOS / OneGlass Arc",
            "iOS Spring Direct",
            "HyperOS Zoom Fly",
            "Origami 3D Flight"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Courbe parabolique fluide + ressort amorti + fondu croisé",
            "Glissement ressort direct et précis vers le widget d'accueil",
            "Vol nerveux avec léger overshoot de profondeur",
            "Légère inclinaison perspective 3D pendant le vol"
    };

    public static final String[] WIDGET_COLOR_NAMES = new String[] {
            "Blanc Pur",
            "Sable / Or",
            "Bleu Glace",
            "Menthe",
            "Rose",
            "Sombre"
    };

    public static final int[] WIDGET_COLORS = new int[] {
            0xFFFFFFFF,
            0xFFF4B878,
            0xFF93C5FD,
            0xFF6EE7B7,
            0xFFFDA4AF,
            0xFF181C24
    };

    public boolean enabled = true;
    public int style = STYLE_COLOROS_ARC;
    public int durationMs = 480;
    public int arcHeight = 35;
    public boolean hideLockClock = true;
    public boolean hideHomeWidget = true;

    public int widgetColorIndex = 0;
    public boolean showDate = true;
    public int widgetSizeSp = 54;

    public int targetX = 0;
    public int targetY = 0;
    public int targetW = 0;
    public int targetH = 0;
    public String targetPkg = "";

    public boolean hasValidTarget() {
        return targetW > 40 && targetH > 40;
    }

    public int getWidgetColor() {
        return WIDGET_COLORS[clamp(widgetColorIndex, 0, WIDGET_COLORS.length - 1)];
    }

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_COLOROS_ARC), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION_MS, 480), 260, 850);
        s.arcHeight = clamp(p.getInt(KEY_ARC_HEIGHT, 35), 0, 100);
        s.hideLockClock = p.getBoolean(KEY_HIDE_LOCK_CLOCK, true);
        s.hideHomeWidget = p.getBoolean(KEY_HIDE_HOME_WIDGET, true);

        s.widgetColorIndex = clamp(p.getInt(KEY_WIDGET_COLOR, 0), 0, WIDGET_COLORS.length - 1);
        s.showDate = p.getBoolean(KEY_WIDGET_SHOW_DATE, true);
        s.widgetSizeSp = clamp(p.getInt(KEY_WIDGET_SIZE_SP, 54), 42, 72);

        s.targetX = p.getInt(KEY_TARGET_X, 0);
        s.targetY = p.getInt(KEY_TARGET_Y, 0);
        s.targetW = p.getInt(KEY_TARGET_W, 0);
        s.targetH = p.getInt(KEY_TARGET_H, 0);
        String pkg = p.getString(KEY_TARGET_PKG, "");
        s.targetPkg = pkg != null ? pkg : "";
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_COLOROS_ARC), 0, STYLE_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION_MS, 480), 260, 850);
        s.arcHeight = clamp(b.getInt(KEY_ARC_HEIGHT, 35), 0, 100);
        s.hideLockClock = b.getBoolean(KEY_HIDE_LOCK_CLOCK, true);
        s.hideHomeWidget = b.getBoolean(KEY_HIDE_HOME_WIDGET, true);

        s.widgetColorIndex = clamp(b.getInt(KEY_WIDGET_COLOR, 0), 0, WIDGET_COLORS.length - 1);
        s.showDate = b.getBoolean(KEY_WIDGET_SHOW_DATE, true);
        s.widgetSizeSp = clamp(b.getInt(KEY_WIDGET_SIZE_SP, 54), 42, 72);

        s.targetX = b.getInt(KEY_TARGET_X, 0);
        s.targetY = b.getInt(KEY_TARGET_Y, 0);
        s.targetW = b.getInt(KEY_TARGET_W, 0);
        s.targetH = b.getInt(KEY_TARGET_H, 0);
        String pkg = b.getString(KEY_TARGET_PKG, "");
        s.targetPkg = pkg != null ? pkg : "";
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, clamp(style, 0, STYLE_NAMES.length - 1))
                .putInt(KEY_DURATION_MS, clamp(durationMs, 260, 850))
                .putInt(KEY_ARC_HEIGHT, clamp(arcHeight, 0, 100))
                .putBoolean(KEY_HIDE_LOCK_CLOCK, hideLockClock)
                .putBoolean(KEY_HIDE_HOME_WIDGET, hideHomeWidget)
                .putInt(KEY_WIDGET_COLOR, clamp(widgetColorIndex, 0, WIDGET_COLORS.length - 1))
                .putBoolean(KEY_WIDGET_SHOW_DATE, showDate)
                .putInt(KEY_WIDGET_SIZE_SP, clamp(widgetSizeSp, 42, 72))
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
