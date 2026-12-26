package dev.flexy.fluidmotion;

import android.net.Uri;
import android.os.Bundle;

final class Settings {
    static final String FILE = "settings";
    static final Uri URI = Uri.parse("content://dev.flexy.fluidlock.fluidmotion.settings");

    // Animation models
    static final int MODEL_SPRING = 0;
    static final int MODEL_CUBIC_BEZIER = 1;
    static final int MODEL_DECELERATE = 2;
    static final int MODEL_OVERSHOOT = 3;

    static final String[] MODEL_NAMES = {
            "Spring", "Cubic Bézier", "Decelerate", "Overshoot"
    };

    // Origin / direction
    static final int ORIGIN_TOP = 0;
    static final int ORIGIN_BOTTOM = 1;
    static final int ORIGIN_LEFT = 2;
    static final int ORIGIN_RIGHT = 3;
    static final int ORIGIN_EDGES = 4;
    static final int ORIGIN_RADIAL_CENTER = 5;
    static final int ORIGIN_RADIAL_FINGERPRINT = 6;

    static final String[] ORIGIN_NAMES = {
            "Haut", "Bas", "Gauche", "Droite",
            "Bords → Centre", "Radial (Centre)", "Radial (Empreinte)"
    };

    // Appearance order
    static final int ORDER_ROW = 0;
    static final int ORDER_COLUMN = 1;
    static final int ORDER_DIAGONAL = 2;
    static final int ORDER_RADIAL = 3;
    static final int ORDER_SIMULTANEOUS = 4;

    static final String[] ORDER_NAMES = {
            "Rangée par rangée", "Colonne par colonne",
            "Diagonale", "Radial", "Simultané"
    };

    // Global / Presets
    static final String ACTIVE_PRESET = "active_preset";
    static final String CUSTOM_PRESET_NAMES = "custom_preset_names";
    static final String CUSTOM_PRESET_PREFIX = "custom_preset_";

    // ==================== UNLOCK (Home Screen) ====================
    static final String UNLOCK_ENABLED = "unlock_enabled";
    static final String UNLOCK_MODEL = "unlock_model";
    static final String UNLOCK_DURATION = "unlock_duration";
    static final String UNLOCK_BOUNCE = "unlock_bounce";
    static final String UNLOCK_STIFFNESS = "unlock_stiffness";
    static final String UNLOCK_DAMPING = "unlock_damping";
    static final String UNLOCK_ORIGIN = "unlock_origin";
    static final String UNLOCK_ORDER = "unlock_order";
    static final String UNLOCK_STAGGER = "unlock_stagger";
    static final String UNLOCK_SCALE = "unlock_scale";
    static final String UNLOCK_ANCHOR = "unlock_anchor";
    static final String UNLOCK_DEPTH = "unlock_depth";
    static final String UNLOCK_TX = "unlock_tx";
    static final String UNLOCK_TY = "unlock_ty";
    static final String UNLOCK_ROTATION = "unlock_rotation";
    static final String UNLOCK_START_ALPHA = "unlock_start_alpha";
    static final String UNLOCK_FADE = "unlock_fade";
    static final String UNLOCK_SPIRAL = "unlock_spiral";
    static final String UNLOCK_WAVE = "unlock_wave";
    static final String UNLOCK_TILT3D = "unlock_tilt3d";

    static final boolean DEF_UNLOCK_ENABLED = true;
    static final int DEF_UNLOCK_MODEL = MODEL_SPRING;
    static final int DEF_UNLOCK_DURATION = 340;
    static final int DEF_UNLOCK_BOUNCE = 50;
    static final int DEF_UNLOCK_STIFFNESS = 328;
    static final int DEF_UNLOCK_DAMPING = 65; // 0.65
    static final int DEF_UNLOCK_ORIGIN = ORIGIN_TOP;
    static final int DEF_UNLOCK_ORDER = ORDER_ROW;
    static final int DEF_UNLOCK_STAGGER = 30;
    static final int DEF_UNLOCK_SCALE = 180;
    static final int DEF_UNLOCK_ANCHOR = 10;
    static final int DEF_UNLOCK_DEPTH = 0;
    static final int DEF_UNLOCK_TX = 0;
    static final int DEF_UNLOCK_TY = 0;
    static final int DEF_UNLOCK_ROTATION = 0;
    static final int DEF_UNLOCK_START_ALPHA = 0;
    static final int DEF_UNLOCK_FADE = 150;
    static final int DEF_UNLOCK_SPIRAL = 0;
    static final int DEF_UNLOCK_WAVE = 0;
    static final int DEF_UNLOCK_TILT3D = 0;

    // ==================== APP UNLOCK ====================
    static final String APP_ENABLED = "app_unlock_enabled";
    static final String APP_MODEL = "app_model";
    static final String APP_ZOOM_DURATION = "app_zoom_duration";
    static final String APP_BOUNCE = "app_bounce";
    static final String APP_STIFFNESS = "app_stiffness";
    static final String APP_DAMPING = "app_damping";
    static final String APP_ORIGIN = "app_origin";
    static final String APP_ZOOM_SCALE = "app_zoom_scale";
    static final String APP_TX = "app_tx";
    static final String APP_TY = "app_ty";
    static final String APP_ROTATION = "app_rotation";
    static final String APP_START_ALPHA = "app_start_alpha";
    static final String APP_FADE = "app_fade";

    static final boolean DEF_APP_ENABLED = true;
    static final int DEF_APP_MODEL = MODEL_DECELERATE;
    static final int DEF_APP_ZOOM_DURATION = 440;
    static final int DEF_APP_BOUNCE = 0;
    static final int DEF_APP_STIFFNESS = 300;
    static final int DEF_APP_DAMPING = 95;
    static final int DEF_APP_ORIGIN = ORIGIN_RADIAL_CENTER;
    static final int DEF_APP_ZOOM_SCALE = 125;
    static final int DEF_APP_TX = 0;
    static final int DEF_APP_TY = 0;
    static final int DEF_APP_ROTATION = 0;
    static final int DEF_APP_START_ALPHA = 0;
    static final int DEF_APP_FADE = 165;

    // ==================== SHADE (QS & Notifications) ====================
    static final String SHADE_QS = "shade_qs_enabled";
    static final String SHADE_NOTIF = "shade_notif_enabled";
    static final String SHADE_MODEL = "shade_model";
    static final String SHADE_DURATION = "shade_duration";
    static final String SHADE_BOUNCE = "shade_bounce";
    static final String SHADE_STIFFNESS = "shade_stiffness";
    static final String SHADE_DAMPING = "shade_damping";
    static final String SHADE_ORIGIN = "shade_origin";
    static final String SHADE_ORDER = "shade_order";
    static final String SHADE_STAGGER = "shade_stagger";
    static final String SHADE_SCALE = "shade_scale";
    static final String SHADE_TX = "shade_tx";
    static final String SHADE_TY = "shade_ty";
    static final String SHADE_DROP_LEGACY = "shade_drop";
    static final String SHADE_ROTATION = "shade_rotation";
    static final String SHADE_START_ALPHA = "shade_start_alpha";
    static final String SHADE_FADE = "shade_fade";
    static final String SHADE_SPIRAL = "shade_spiral";
    static final String SHADE_WAVE = "shade_wave";
    static final String SHADE_TILT3D = "shade_tilt3d";

    static final boolean DEF_SHADE_QS = true;
    static final boolean DEF_SHADE_NOTIF = true;
    static final int DEF_SHADE_MODEL = MODEL_SPRING;
    static final int DEF_SHADE_DURATION = 340;
    static final int DEF_SHADE_BOUNCE = 50;
    static final int DEF_SHADE_STIFFNESS = 328;
    static final int DEF_SHADE_DAMPING = 65;
    static final int DEF_SHADE_ORIGIN = ORIGIN_TOP;
    static final int DEF_SHADE_ORDER = ORDER_ROW;
    static final int DEF_SHADE_STAGGER = 30;
    static final int DEF_SHADE_SCALE = 92;
    static final int DEF_SHADE_TX = 0;
    static final int DEF_SHADE_TY = -36;
    static final int DEF_SHADE_ROTATION = 0;
    static final int DEF_SHADE_START_ALPHA = 0;
    static final int DEF_SHADE_FADE = 150;
    static final int DEF_SHADE_SPIRAL = 0;
    static final int DEF_SHADE_WAVE = 0;
    static final int DEF_SHADE_TILT3D = 0;

    static final String[] UNLOCK_INT_KEYS = {
            UNLOCK_MODEL, UNLOCK_DURATION, UNLOCK_BOUNCE, UNLOCK_STIFFNESS, UNLOCK_DAMPING,
            UNLOCK_ORIGIN, UNLOCK_ORDER, UNLOCK_STAGGER, UNLOCK_SCALE, UNLOCK_ANCHOR,
            UNLOCK_DEPTH, UNLOCK_TX, UNLOCK_TY, UNLOCK_ROTATION, UNLOCK_START_ALPHA, UNLOCK_FADE,
            UNLOCK_SPIRAL, UNLOCK_WAVE, UNLOCK_TILT3D
    };

    static final String[] APP_INT_KEYS = {
            APP_MODEL, APP_ZOOM_DURATION, APP_BOUNCE, APP_STIFFNESS, APP_DAMPING,
            APP_ORIGIN, APP_ZOOM_SCALE, APP_TX, APP_TY, APP_ROTATION, APP_START_ALPHA, APP_FADE
    };

    static final String[] SHADE_INT_KEYS = {
            SHADE_MODEL, SHADE_DURATION, SHADE_BOUNCE, SHADE_STIFFNESS, SHADE_DAMPING,
            SHADE_ORIGIN, SHADE_ORDER, SHADE_STAGGER, SHADE_SCALE, SHADE_TX, SHADE_TY,
            SHADE_ROTATION, SHADE_START_ALPHA, SHADE_FADE, SHADE_SPIRAL, SHADE_WAVE, SHADE_TILT3D
    };

    private Settings() {
    }

    static float dampingRatioFromBounce(int bounce) {
        return 1.0f - ((Math.max(0, Math.min(100, bounce)) * 0.7f) / 100.0f);
    }

    static int dampingIntFromBounce(int bounce) {
        return Math.max(25, Math.min(130, Math.round(dampingRatioFromBounce(bounce) * 100.0f)));
    }

    static int stiffnessFromDurationAndBounce(int durationMs, int bounce) {
        float zeta = Math.max(0.25f, dampingRatioFromBounce(bounce));
        float omega = 4.0f / ((Math.max(80, durationMs) * zeta) / 1000.0f);
        return Math.max(50, Math.min(1200, Math.round(omega * omega)));
    }

    static int getShadeTy(Bundle b) {
        if (b.containsKey(SHADE_TY)) {
            return b.getInt(SHADE_TY, DEF_SHADE_TY);
        }
        if (b.containsKey(SHADE_DROP_LEGACY)) {
            return -b.getInt(SHADE_DROP_LEGACY, 36);
        }
        return DEF_SHADE_TY;
    }
}
