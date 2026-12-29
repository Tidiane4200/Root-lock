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
    public static final String KEY_SHAPE = "shape";
    public static final String KEY_DURATION = "duration_ms";
    public static final String KEY_BOUNCE = "bounce";

    // Spectacular Organic Animations (0..5)
    public static final int STYLE_SPRING_BLOOM_3D = 0;
    public static final int STYLE_ORIGAMI_UNFOLD = 1;
    public static final int STYLE_VORTEX_ORBITAL = 2;
    public static final int STYLE_CASCADE_WAVE = 3;
    public static final int STYLE_DEPTH_WARP_LENS = 4;
    public static final int STYLE_LIQUID_POP = 5;

    public static final String[] STYLE_NAMES = new String[] {
            "Spring Bloom 3D",
            "Origami Unfold",
            "Vortex Orbital",
            "Cascade Vague",
            "Depth Warp Lens",
            "Liquid Pop"
    };

    public static final String[] STYLE_DESCS = new String[] {
            "Inclinaison 3D élastique et onde radiale des icônes depuis le centre",
            "Dépliage en perspective 3D sur les axes X/Y avec amortissement ressort",
            "Convergence spirale douce des icônes et floraison d'échelle",
            "Vague diagonale décalée à travers toutes les icônes avec rebond",
            "Zoom profond depuis l'horizon avec perspective dynamique",
            "Ressort élastique ultra-fluide façon iOS / HyperOS"
    };

    // Custom Folder Shapes (0..5)
    public static final int SHAPE_DEFAULT = 0;
    public static final int SHAPE_SQUIRCLE_GLASS = 1;
    public static final int SHAPE_PILL_FLOAT = 2;
    public static final int SHAPE_ORGANIC_DROP = 3;
    public static final int SHAPE_DIAMOND_OCTAGON = 4;
    public static final int SHAPE_CINEMA_CARD = 5;

    public static final String[] SHAPE_NAMES = new String[] {
            "Défaut One UI",
            "Squircle Liquid Glass",
            "Pilule Flottante",
            "Goutte Organique",
            "Octogone Diamant",
            "Carte Cinéma"
    };

    public static final String[] SHAPE_DESCS = new String[] {
            "Contour natif One UI Home sans aucune surcharge",
            "Super-ellipse ultra-lisse avec bordure verre spéculaire",
            "Coins extra-arrondis en pilule avec marge aérienne",
            "Silhouette asymétrique organique sculptée sur mesure",
            "Forme futuriste à 8 pans chanfreinés façon diamant",
            "Cadre élégant en suspension avec élévation subtile"
    };

    public boolean enabled = true;
    public int style = STYLE_SPRING_BLOOM_3D;
    public int shape = SHAPE_SQUIRCLE_GLASS;
    public int durationMs = 340;
    public int bounce = 50;

    public static Settings fromPrefs(SharedPreferences p) {
        Settings s = new Settings();
        if (p == null) return s;
        s.enabled = p.getBoolean(KEY_ENABLED, true);
        s.style = clamp(p.getInt(KEY_STYLE, STYLE_SPRING_BLOOM_3D), 0, STYLE_NAMES.length - 1);
        s.shape = clamp(p.getInt(KEY_SHAPE, SHAPE_SQUIRCLE_GLASS), 0, SHAPE_NAMES.length - 1);
        s.durationMs = clamp(p.getInt(KEY_DURATION, 340), 180, 650);
        s.bounce = clamp(p.getInt(KEY_BOUNCE, 50), 0, 100);
        return s;
    }

    public static Settings fromBundle(Bundle b) {
        Settings s = new Settings();
        if (b == null) return s;
        s.enabled = b.getBoolean(KEY_ENABLED, true);
        s.style = clamp(b.getInt(KEY_STYLE, STYLE_SPRING_BLOOM_3D), 0, STYLE_NAMES.length - 1);
        s.shape = clamp(b.getInt(KEY_SHAPE, SHAPE_SQUIRCLE_GLASS), 0, SHAPE_NAMES.length - 1);
        s.durationMs = clamp(b.getInt(KEY_DURATION, 340), 180, 650);
        s.bounce = clamp(b.getInt(KEY_BOUNCE, 50), 0, 100);
        return s;
    }

    public void save(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        p.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_STYLE, style)
                .putInt(KEY_SHAPE, shape)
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
