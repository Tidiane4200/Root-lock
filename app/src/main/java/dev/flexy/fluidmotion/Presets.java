package dev.flexy.fluidmotion;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Presets {
    static final int CAT_OS = 0;
    static final int CAT_ORIGINAL = 1;
    static final int CAT_SPECTACULAR = 2;

    static final class Preset {
        final String id;
        final String name;
        final String subtitle;
        final int category;

        // Unlock (Home Screen)
        final int uModel, uDur, uBounce, uStiff, uDamp, uOrigin, uOrder, uStagger;
        final int uScale, uAnchor, uDepth, uTx, uTy, uRot, uStartAlpha, uFade;
        final int uSpiral, uWave, uTilt3d;

        // App Unlock
        final int aModel, aDur, aBounce, aStiff, aDamp, aOrigin;
        final int aScale, aTx, aTy, aRot, aStartAlpha, aFade;

        // Shade (QS & Notifications)
        final int sModel, sDur, sBounce, sStiff, sDamp, sOrigin, sOrder, sStagger;
        final int sScale, sTx, sTy, sRot, sStartAlpha, sFade;
        final int sSpiral, sWave, sTilt3d;

        Preset(
                String id, String name, String subtitle, int category,
                int uModel, int uDur, int uBounce, int uStiff, int uDamp, int uOrigin, int uOrder, int uStagger,
                int uScale, int uAnchor, int uDepth, int uTx, int uTy, int uRot, int uStartAlpha, int uFade,
                int uSpiral, int uWave, int uTilt3d,
                int aModel, int aDur, int aBounce, int aStiff, int aDamp, int aOrigin,
                int aScale, int aTx, int aTy, int aRot, int aStartAlpha, int aFade,
                int sModel, int sDur, int sBounce, int sStiff, int sDamp, int sOrigin, int sOrder, int sStagger,
                int sScale, int sTx, int sTy, int sRot, int sStartAlpha, int sFade,
                int sSpiral, int sWave, int sTilt3d
        ) {
            this.id = id;
            this.name = name;
            this.subtitle = subtitle;
            this.category = category;
            this.uModel = uModel;
            this.uDur = uDur;
            this.uBounce = uBounce;
            this.uStiff = uStiff;
            this.uDamp = uDamp;
            this.uOrigin = uOrigin;
            this.uOrder = uOrder;
            this.uStagger = uStagger;
            this.uScale = uScale;
            this.uAnchor = uAnchor;
            this.uDepth = uDepth;
            this.uTx = uTx;
            this.uTy = uTy;
            this.uRot = uRot;
            this.uStartAlpha = uStartAlpha;
            this.uFade = uFade;
            this.uSpiral = uSpiral;
            this.uWave = uWave;
            this.uTilt3d = uTilt3d;

            this.aModel = aModel;
            this.aDur = aDur;
            this.aBounce = aBounce;
            this.aStiff = aStiff;
            this.aDamp = aDamp;
            this.aOrigin = aOrigin;
            this.aScale = aScale;
            this.aTx = aTx;
            this.aTy = aTy;
            this.aRot = aRot;
            this.aStartAlpha = aStartAlpha;
            this.aFade = aFade;

            this.sModel = sModel;
            this.sDur = sDur;
            this.sBounce = sBounce;
            this.sStiff = sStiff;
            this.sDamp = sDamp;
            this.sOrigin = sOrigin;
            this.sOrder = sOrder;
            this.sStagger = sStagger;
            this.sScale = sScale;
            this.sTx = sTx;
            this.sTy = sTy;
            this.sRot = sRot;
            this.sStartAlpha = sStartAlpha;
            this.sFade = sFade;
            this.sSpiral = sSpiral;
            this.sWave = sWave;
            this.sTilt3d = sTilt3d;
        }
    }

    static final Preset[] BUILT_IN = {
            // ==================== OS-INSPIRED PRESETS (5) ====================
            new Preset(
                    "ios", "Apple iOS",
                    "Ressort Springboard (k=300, ζ=0.80), vol depuis les bords, zoom appli doux", CAT_OS,
                    Settings.MODEL_SPRING, 450, 28, 300, 80, Settings.ORIGIN_EDGES, Settings.ORDER_RADIAL, 14,
                    135, 50, 20, 0, 0, 0, 0, 220, 0, 0, 0,
                    Settings.MODEL_SPRING, 420, 20, 280, 85, Settings.ORIGIN_RADIAL_CENTER,
                    118, 0, 0, 0, 15, 200,
                    Settings.MODEL_SPRING, 380, 25, 320, 82, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 18,
                    94, 0, -28, 0, 10, 200, 0, 0, 0
            ),
            new Preset(
                    "pixel", "Google Pixel",
                    "Material 3 Expressive (k=380, ζ=0.82) & EmphasizedDecelerate, snappy", CAT_OS,
                    Settings.MODEL_SPRING, 330, 26, 380, 82, Settings.ORIGIN_BOTTOM, Settings.ORDER_ROW, 16,
                    92, 55, 0, 0, 32, 0, 0, 240, 0, 0, 0,
                    Settings.MODEL_CUBIC_BEZIER, 320, 0, 380, 95, Settings.ORIGIN_BOTTOM,
                    94, 0, 20, 0, 20, 230,
                    Settings.MODEL_SPRING, 300, 22, 420, 85, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 14,
                    96, 0, -22, 0, 10, 240, 0, 0, 0
            ),
            new Preset(
                    "hyperos", "Xiaomi HyperOS",
                    "Moteur Folme nerveux (k=450, ζ=0.72), profondeur marquée et vague vive", CAT_OS,
                    Settings.MODEL_SPRING, 320, 40, 450, 72, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_ROW, 22,
                    155, 35, 35, 0, -18, 0, 0, 190, 0, 0, 0,
                    Settings.MODEL_SPRING, 340, 34, 420, 76, Settings.ORIGIN_RADIAL_CENTER,
                    122, 0, 0, 0, 0, 210,
                    Settings.MODEL_SPRING, 310, 37, 460, 74, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 20,
                    88, 0, -42, 0, 0, 180, 0, 0, 0
            ),
            new Preset(
                    "coloros", "ColorOS / OxygenOS",
                    "Style d'origine du module : fluide, aérien et rebondissant", CAT_OS,
                    Settings.MODEL_SPRING, 340, 50, 328, 65, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 30,
                    180, 10, 0, 0, 0, 0, 0, 150, 0, 0, 0,
                    Settings.MODEL_DECELERATE, 440, 0, 300, 95, Settings.ORIGIN_RADIAL_CENTER,
                    125, 0, 0, 0, 0, 165,
                    Settings.MODEL_SPRING, 340, 50, 328, 65, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 30,
                    92, 0, -36, 0, 0, 150, 0, 0, 0
            ),
            new Preset(
                    "oneui", "One UI Enhanced",
                    "Courbe Samsung Home Up raffinée (Bézier soyeuse, zoom maîtrisé)", CAT_OS,
                    Settings.MODEL_CUBIC_BEZIER, 380, 12, 280, 92, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_ROW, 18,
                    116, 45, 10, 0, 16, 0, 15, 210, 0, 0, 0,
                    Settings.MODEL_CUBIC_BEZIER, 380, 8, 280, 94, Settings.ORIGIN_RADIAL_CENTER,
                    112, 0, 0, 0, 20, 200,
                    Settings.MODEL_CUBIC_BEZIER, 350, 10, 300, 92, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 16,
                    95, 0, -24, 0, 15, 210, 0, 0, 0
            ),

            // ==================== ORIGINAL PRESETS (5) ====================
            new Preset(
                    "radial_ripple", "Radial Ripple",
                    "Onde circulaire rayonnant depuis le capteur d'empreinte", CAT_ORIGINAL,
                    Settings.MODEL_SPRING, 360, 40, 360, 72, Settings.ORIGIN_RADIAL_FINGERPRINT, Settings.ORDER_RADIAL, 26,
                    76, 88, 20, 0, 24, 3, 0, 180, 0, 0, 0,
                    Settings.MODEL_SPRING, 360, 30, 350, 78, Settings.ORIGIN_RADIAL_FINGERPRINT,
                    90, 0, 28, 0, 0, 200,
                    Settings.MODEL_SPRING, 340, 38, 380, 74, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 22,
                    85, 0, -20, 2, 0, 190, 0, 0, 0
            ),
            new Preset(
                    "diagonal_cascade", "Diagonal Cascade",
                    "Vague diagonale fluide avec léger basculement latéral", CAT_ORIGINAL,
                    Settings.MODEL_SPRING, 370, 37, 340, 74, Settings.ORIGIN_LEFT, Settings.ORDER_DIAGONAL, 28,
                    86, 30, 0, -36, -26, 6, 0, 175, 0, 0, 0,
                    Settings.MODEL_CUBIC_BEZIER, 360, 15, 340, 88, Settings.ORIGIN_LEFT,
                    112, -18, -12, 2, 10, 190,
                    Settings.MODEL_SPRING, 340, 34, 360, 76, Settings.ORIGIN_LEFT, Settings.ORDER_DIAGONAL, 24,
                    90, -28, -24, 4, 0, 180, 0, 0, 0
            ),
            new Preset(
                    "depth_warp", "Depth Warp",
                    "Effet de profondeur 3D : échelle accentuée entre le centre et les bords", CAT_ORIGINAL,
                    Settings.MODEL_SPRING, 460, 34, 250, 76, Settings.ORIGIN_EDGES, Settings.ORDER_RADIAL, 22,
                    215, 50, 75, 0, 0, 4, 0, 140, 0, 0, 0,
                    Settings.MODEL_DECELERATE, 480, 0, 240, 92, Settings.ORIGIN_RADIAL_CENTER,
                    142, 0, 0, 0, 0, 150,
                    Settings.MODEL_SPRING, 420, 31, 270, 78, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 24,
                    128, 0, -46, 2, 0, 145, 0, 0, 0
            ),
            new Preset(
                    "elastic_pop", "Elastic Pop",
                    "Ressort joueur et élastique avec overshoot net et micro-rotation", CAT_ORIGINAL,
                    Settings.MODEL_SPRING, 380, 68, 420, 52, Settings.ORIGIN_BOTTOM, Settings.ORDER_ROW, 24,
                    65, 55, 10, 0, 36, 8, 0, 220, 0, 0, 0,
                    Settings.MODEL_OVERSHOOT, 380, 60, 400, 58, Settings.ORIGIN_RADIAL_CENTER,
                    86, 0, 16, 0, 10, 230,
                    Settings.MODEL_OVERSHOOT, 350, 58, 420, 58, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 22,
                    78, 0, -38, 5, 0, 220, 0, 0, 0
            ),
            new Preset(
                    "stealth_snap", "Stealth Snap",
                    "Ultra-rapide, micro-glissement quasi instantané sans rebond", CAT_ORIGINAL,
                    Settings.MODEL_DECELERATE, 170, 0, 850, 100, Settings.ORIGIN_BOTTOM, Settings.ORDER_SIMULTANEOUS, 0,
                    96, 50, 0, 0, 12, 0, 45, 340, 0, 0, 0,
                    Settings.MODEL_DECELERATE, 160, 0, 880, 100, Settings.ORIGIN_RADIAL_CENTER,
                    104, 0, 0, 0, 55, 350,
                    Settings.MODEL_DECELERATE, 150, 0, 900, 100, Settings.ORIGIN_TOP, Settings.ORDER_SIMULTANEOUS, 0,
                    98, 0, -10, 0, 50, 350, 0, 0, 0
            ),

            // ==================== SPECTACULAR & STYLISH PRESETS (8) ====================
            new Preset(
                    "vortex_spiral", "Vortex Spiral",
                    "Tourbillon orbital : les icônes convergent en spirale vers leur place", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 460, 40, 270, 72, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 22,
                    165, 50, 35, 0, 0, 10, 0, 160, 75, 0, 0,
                    Settings.MODEL_SPRING, 440, 30, 280, 78, Settings.ORIGIN_RADIAL_CENTER,
                    132, 0, 0, 5, 0, 175,
                    Settings.MODEL_SPRING, 400, 36, 300, 74, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 20,
                    82, 0, -24, 6, 0, 170, 55, 0, 0
            ),
            new Preset(
                    "tilt_3d", "3D Perspective Flip",
                    "Basculement 3D en perspective (Camera X) sur les icônes et le volet", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 420, 36, 310, 74, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 26,
                    84, 50, 15, 0, -28, 0, 0, 180, 0, 0, 48,
                    Settings.MODEL_SPRING, 400, 28, 320, 80, Settings.ORIGIN_TOP,
                    118, 0, -24, 0, 0, 190,
                    Settings.MODEL_SPRING, 380, 32, 340, 76, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 24,
                    88, 0, -34, 0, 0, 185, 0, 0, 38
            ),
            new Preset(
                    "wave_ribbon", "Wave Ribbon",
                    "Ruban ondulant sinusoïdal en cascade diagonale fluide", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 440, 45, 300, 68, Settings.ORIGIN_LEFT, Settings.ORDER_DIAGONAL, 24,
                    88, 50, 0, -24, -18, 6, 0, 175, 0, 75, 12,
                    Settings.MODEL_SPRING, 390, 30, 330, 78, Settings.ORIGIN_LEFT,
                    114, -22, 0, 2, 5, 195,
                    Settings.MODEL_SPRING, 380, 40, 320, 72, Settings.ORIGIN_TOP, Settings.ORDER_DIAGONAL, 22,
                    90, 0, -32, 4, 0, 180, 0, 65, 10
            ),
            new Preset(
                    "gravity_drop", "Gravity Drop",
                    "Chute gravitaire marquée avec rebond élastique dynamique", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 430, 76, 460, 46, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 22,
                    92, 20, 0, 0, -96, 4, 0, 220, 0, 0, 16,
                    Settings.MODEL_OVERSHOOT, 400, 68, 420, 54, Settings.ORIGIN_TOP,
                    108, 0, -54, 0, 5, 220,
                    Settings.MODEL_SPRING, 400, 72, 440, 50, Settings.ORIGIN_TOP, Settings.ORDER_ROW, 20,
                    90, 0, -84, 3, 0, 210, 0, 0, 14
            ),
            new Preset(
                    "card_fan", "Card Fan",
                    "Distribution en éventail depuis le bas de l'écran comme un jeu de cartes", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 430, 44, 330, 68, Settings.ORIGIN_RADIAL_FINGERPRINT, Settings.ORDER_COLUMN, 24,
                    72, 90, 15, 0, 64, 14, 0, 185, 45, 0, 20,
                    Settings.MODEL_SPRING, 390, 34, 340, 75, Settings.ORIGIN_BOTTOM,
                    88, 0, 44, 4, 0, 200,
                    Settings.MODEL_SPRING, 380, 40, 340, 72, Settings.ORIGIN_BOTTOM, Settings.ORDER_COLUMN, 22,
                    82, 0, 48, 10, 0, 185, 35, 0, 16
            ),
            new Preset(
                    "breathe_bloom", "Breathe Bloom",
                    "Éclosion organique ultra-soyeuse et zen, zéro secousse", CAT_SPECTACULAR,
                    Settings.MODEL_CUBIC_BEZIER, 520, 0, 220, 96, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 16,
                    78, 50, 25, 0, 0, 0, 0, 130, 0, 0, 10,
                    Settings.MODEL_CUBIC_BEZIER, 480, 0, 240, 96, Settings.ORIGIN_RADIAL_CENTER,
                    92, 0, 0, 0, 0, 140,
                    Settings.MODEL_CUBIC_BEZIER, 460, 0, 250, 96, Settings.ORIGIN_RADIAL_CENTER, Settings.ORDER_RADIAL, 14,
                    88, 0, -14, 0, 0, 135, 0, 0, 8
            ),
            new Preset(
                    "hyper_zoom", "Hyper Zoom",
                    "Plongée cinématique en vitesse lumière (2.50× + profondeur 3D extrême)", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 490, 30, 230, 78, Settings.ORIGIN_EDGES, Settings.ORDER_RADIAL, 18,
                    250, 50, 90, 0, 0, 6, 0, 140, 20, 0, 24,
                    Settings.MODEL_DECELERATE, 500, 0, 220, 94, Settings.ORIGIN_RADIAL_CENTER,
                    155, 0, 0, 0, 0, 145,
                    Settings.MODEL_SPRING, 440, 28, 250, 80, Settings.ORIGIN_EDGES, Settings.ORDER_RADIAL, 20,
                    138, 0, -40, 4, 0, 145, 15, 0, 18
            ),
            new Preset(
                    "cyber_snap", "Cyber Snap",
                    "Glissement latéral haute énergie ultra-nerveux avec inclinaison", CAT_SPECTACULAR,
                    Settings.MODEL_SPRING, 250, 48, 580, 66, Settings.ORIGIN_LEFT, Settings.ORDER_COLUMN, 16,
                    90, 50, 0, -88, 0, 10, 0, 260, 0, 35, 18,
                    Settings.MODEL_SPRING, 240, 36, 600, 74, Settings.ORIGIN_LEFT,
                    114, -46, 0, 3, 10, 260,
                    Settings.MODEL_SPRING, 240, 42, 580, 70, Settings.ORIGIN_RIGHT, Settings.ORDER_COLUMN, 15,
                    92, 72, -12, 8, 0, 260, 0, 30, 14
            )
    };

    private Presets() {
    }

    public static boolean isAnyEnabled(android.content.Context ctx) {
        if (ctx == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, android.content.Context.MODE_PRIVATE);
        return prefs.getBoolean(Settings.UNLOCK_ENABLED, Settings.DEF_UNLOCK_ENABLED)
                || prefs.getBoolean(Settings.APP_ENABLED, Settings.DEF_APP_ENABLED)
                || prefs.getBoolean(Settings.SHADE_QS, Settings.DEF_SHADE_QS)
                || prefs.getBoolean(Settings.SHADE_NOTIF, Settings.DEF_SHADE_NOTIF);
    }

    public static void setAllEnabled(android.content.Context ctx, boolean enabled) {
        if (ctx == null) return;
        SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, android.content.Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(Settings.UNLOCK_ENABLED, enabled)
                .putBoolean(Settings.APP_ENABLED, enabled)
                .putBoolean(Settings.SHADE_QS, enabled)
                .putBoolean(Settings.SHADE_NOTIF, enabled)
                .apply();
        try {
            ctx.getContentResolver().notifyChange(Settings.URI, null);
        } catch (Throwable ignored) {
        }
    }

    public static void disableAll(android.content.Context ctx) {
        setAllEnabled(ctx, false);
    }

    public static boolean applyPresetToEnabledOnly(android.content.Context ctx, String id) {
        if (ctx == null || id == null) return false;
        Preset p = findById(id);
        if (p == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, android.content.Context.MODE_PRIVATE);
        boolean uOn = prefs.getBoolean(Settings.UNLOCK_ENABLED, Settings.DEF_UNLOCK_ENABLED);
        boolean aOn = prefs.getBoolean(Settings.APP_ENABLED, Settings.DEF_APP_ENABLED);
        boolean qsOn = prefs.getBoolean(Settings.SHADE_QS, Settings.DEF_SHADE_QS);
        boolean notifOn = prefs.getBoolean(Settings.SHADE_NOTIF, Settings.DEF_SHADE_NOTIF);
        if (!uOn && !aOn && !qsOn && !notifOn) return false;

        SharedPreferences.Editor ed = prefs.edit();
        ed.putString(Settings.ACTIVE_PRESET, p.id);

        if (uOn) {
            ed.putInt(Settings.UNLOCK_MODEL, p.uModel);
            ed.putInt(Settings.UNLOCK_DURATION, p.uDur);
            ed.putInt(Settings.UNLOCK_BOUNCE, p.uBounce);
            ed.putInt(Settings.UNLOCK_STIFFNESS, p.uStiff);
            ed.putInt(Settings.UNLOCK_DAMPING, p.uDamp);
            ed.putInt(Settings.UNLOCK_ORIGIN, p.uOrigin);
            ed.putInt(Settings.UNLOCK_ORDER, p.uOrder);
            ed.putInt(Settings.UNLOCK_STAGGER, p.uStagger);
            ed.putInt(Settings.UNLOCK_SCALE, p.uScale);
            ed.putInt(Settings.UNLOCK_ANCHOR, p.uAnchor);
            ed.putInt(Settings.UNLOCK_DEPTH, p.uDepth);
            ed.putInt(Settings.UNLOCK_TX, p.uTx);
            ed.putInt(Settings.UNLOCK_TY, p.uTy);
            ed.putInt(Settings.UNLOCK_ROTATION, p.uRot);
            ed.putInt(Settings.UNLOCK_START_ALPHA, p.uStartAlpha);
            ed.putInt(Settings.UNLOCK_FADE, p.uFade);
            ed.putInt(Settings.UNLOCK_SPIRAL, p.uSpiral);
            ed.putInt(Settings.UNLOCK_WAVE, p.uWave);
            ed.putInt(Settings.UNLOCK_TILT3D, p.uTilt3d);
        }

        if (aOn) {
            ed.putInt(Settings.APP_MODEL, p.aModel);
            ed.putInt(Settings.APP_ZOOM_DURATION, p.aDur);
            ed.putInt(Settings.APP_BOUNCE, p.aBounce);
            ed.putInt(Settings.APP_STIFFNESS, p.aStiff);
            ed.putInt(Settings.APP_DAMPING, p.aDamp);
            ed.putInt(Settings.APP_ORIGIN, p.aOrigin);
            ed.putInt(Settings.APP_ZOOM_SCALE, p.aScale);
            ed.putInt(Settings.APP_TX, p.aTx);
            ed.putInt(Settings.APP_TY, p.aTy);
            ed.putInt(Settings.APP_ROTATION, p.aRot);
            ed.putInt(Settings.APP_START_ALPHA, p.aStartAlpha);
            ed.putInt(Settings.APP_FADE, p.aFade);
        }

        if (qsOn || notifOn) {
            ed.putInt(Settings.SHADE_MODEL, p.sModel);
            ed.putInt(Settings.SHADE_DURATION, p.sDur);
            ed.putInt(Settings.SHADE_BOUNCE, p.sBounce);
            ed.putInt(Settings.SHADE_STIFFNESS, p.sStiff);
            ed.putInt(Settings.SHADE_DAMPING, p.sDamp);
            ed.putInt(Settings.SHADE_ORIGIN, p.sOrigin);
            ed.putInt(Settings.SHADE_ORDER, p.sOrder);
            ed.putInt(Settings.SHADE_STAGGER, p.sStagger);
            ed.putInt(Settings.SHADE_SCALE, p.sScale);
            ed.putInt(Settings.SHADE_TX, p.sTx);
            ed.putInt(Settings.SHADE_TY, p.sTy);
            ed.putInt(Settings.SHADE_ROTATION, p.sRot);
            ed.putInt(Settings.SHADE_START_ALPHA, p.sStartAlpha);
            ed.putInt(Settings.SHADE_FADE, p.sFade);
            ed.putInt(Settings.SHADE_SPIRAL, p.sSpiral);
            ed.putInt(Settings.SHADE_WAVE, p.sWave);
            ed.putInt(Settings.SHADE_TILT3D, p.sTilt3d);
        }

        ed.apply();
        try {
            ctx.getContentResolver().notifyChange(Settings.URI, null);
        } catch (Throwable ignored) {
        }
        return true;
    }

    public static boolean applyPresetById(android.content.Context ctx, String id) {
        if (ctx == null || id == null) return false;
        Preset p = findById(id);
        if (p == null) return false;
        SharedPreferences prefs = ctx.getSharedPreferences(Settings.FILE, android.content.Context.MODE_PRIVATE);
        apply(prefs, p);
        try {
            ctx.getContentResolver().notifyChange(Settings.URI, null);
        } catch (Throwable ignored) {
        }
        return true;
    }

    static Preset findById(String id) {
        if (id == null) return null;
        for (Preset p : BUILT_IN) {
            if (p.id.equals(id)) return p;
        }
        return null;
    }

    static void apply(SharedPreferences prefs, Preset p) {
        SharedPreferences.Editor ed = prefs.edit();
        ed.putString(Settings.ACTIVE_PRESET, p.id);

        // Unlock
        ed.putBoolean(Settings.UNLOCK_ENABLED, true);
        ed.putInt(Settings.UNLOCK_MODEL, p.uModel);
        ed.putInt(Settings.UNLOCK_DURATION, p.uDur);
        ed.putInt(Settings.UNLOCK_BOUNCE, p.uBounce);
        ed.putInt(Settings.UNLOCK_STIFFNESS, p.uStiff);
        ed.putInt(Settings.UNLOCK_DAMPING, p.uDamp);
        ed.putInt(Settings.UNLOCK_ORIGIN, p.uOrigin);
        ed.putInt(Settings.UNLOCK_ORDER, p.uOrder);
        ed.putInt(Settings.UNLOCK_STAGGER, p.uStagger);
        ed.putInt(Settings.UNLOCK_SCALE, p.uScale);
        ed.putInt(Settings.UNLOCK_ANCHOR, p.uAnchor);
        ed.putInt(Settings.UNLOCK_DEPTH, p.uDepth);
        ed.putInt(Settings.UNLOCK_TX, p.uTx);
        ed.putInt(Settings.UNLOCK_TY, p.uTy);
        ed.putInt(Settings.UNLOCK_ROTATION, p.uRot);
        ed.putInt(Settings.UNLOCK_START_ALPHA, p.uStartAlpha);
        ed.putInt(Settings.UNLOCK_FADE, p.uFade);
        ed.putInt(Settings.UNLOCK_SPIRAL, p.uSpiral);
        ed.putInt(Settings.UNLOCK_WAVE, p.uWave);
        ed.putInt(Settings.UNLOCK_TILT3D, p.uTilt3d);

        // App
        ed.putBoolean(Settings.APP_ENABLED, true);
        ed.putInt(Settings.APP_MODEL, p.aModel);
        ed.putInt(Settings.APP_ZOOM_DURATION, p.aDur);
        ed.putInt(Settings.APP_BOUNCE, p.aBounce);
        ed.putInt(Settings.APP_STIFFNESS, p.aStiff);
        ed.putInt(Settings.APP_DAMPING, p.aDamp);
        ed.putInt(Settings.APP_ORIGIN, p.aOrigin);
        ed.putInt(Settings.APP_ZOOM_SCALE, p.aScale);
        ed.putInt(Settings.APP_TX, p.aTx);
        ed.putInt(Settings.APP_TY, p.aTy);
        ed.putInt(Settings.APP_ROTATION, p.aRot);
        ed.putInt(Settings.APP_START_ALPHA, p.aStartAlpha);
        ed.putInt(Settings.APP_FADE, p.aFade);

        // Shade
        ed.putBoolean(Settings.SHADE_QS, true);
        ed.putBoolean(Settings.SHADE_NOTIF, true);
        ed.putInt(Settings.SHADE_MODEL, p.sModel);
        ed.putInt(Settings.SHADE_DURATION, p.sDur);
        ed.putInt(Settings.SHADE_BOUNCE, p.sBounce);
        ed.putInt(Settings.SHADE_STIFFNESS, p.sStiff);
        ed.putInt(Settings.SHADE_DAMPING, p.sDamp);
        ed.putInt(Settings.SHADE_ORIGIN, p.sOrigin);
        ed.putInt(Settings.SHADE_ORDER, p.sOrder);
        ed.putInt(Settings.SHADE_STAGGER, p.sStagger);
        ed.putInt(Settings.SHADE_SCALE, p.sScale);
        ed.putInt(Settings.SHADE_TX, p.sTx);
        ed.putInt(Settings.SHADE_TY, p.sTy);
        ed.putInt(Settings.SHADE_ROTATION, p.sRot);
        ed.putInt(Settings.SHADE_START_ALPHA, p.sStartAlpha);
        ed.putInt(Settings.SHADE_FADE, p.sFade);
        ed.putInt(Settings.SHADE_SPIRAL, p.sSpiral);
        ed.putInt(Settings.SHADE_WAVE, p.sWave);
        ed.putInt(Settings.SHADE_TILT3D, p.sTilt3d);

        ed.apply();
    }

    static void resetUnlockSection(SharedPreferences prefs) {
        SharedPreferences.Editor ed = prefs.edit();
        ed.remove(Settings.UNLOCK_ENABLED);
        for (String k : Settings.UNLOCK_INT_KEYS) ed.remove(k);
        ed.apply();
    }

    static void resetAppSection(SharedPreferences prefs) {
        SharedPreferences.Editor ed = prefs.edit();
        ed.remove(Settings.APP_ENABLED);
        for (String k : Settings.APP_INT_KEYS) ed.remove(k);
        ed.apply();
    }

    static void resetShadeSection(SharedPreferences prefs) {
        SharedPreferences.Editor ed = prefs.edit();
        ed.remove(Settings.SHADE_QS);
        ed.remove(Settings.SHADE_NOTIF);
        ed.remove(Settings.SHADE_DROP_LEGACY);
        for (String k : Settings.SHADE_INT_KEYS) ed.remove(k);
        ed.apply();
    }

    // ==================== SERIALIZATION & CUSTOM PRESETS ====================

    static String serializeCurrent(SharedPreferences prefs) {
        Map<String, ?> all = prefs.getAll();
        StringBuilder sb = new StringBuilder("FM21;");
        appendBool(sb, prefs, Settings.UNLOCK_ENABLED, Settings.DEF_UNLOCK_ENABLED);
        appendBool(sb, prefs, Settings.APP_ENABLED, Settings.DEF_APP_ENABLED);
        appendBool(sb, prefs, Settings.SHADE_QS, Settings.DEF_SHADE_QS);
        appendBool(sb, prefs, Settings.SHADE_NOTIF, Settings.DEF_SHADE_NOTIF);
        for (String k : Settings.UNLOCK_INT_KEYS) {
            if (all.get(k) instanceof Integer) sb.append("I:").append(k).append('=').append(all.get(k)).append(';');
        }
        for (String k : Settings.APP_INT_KEYS) {
            if (all.get(k) instanceof Integer) sb.append("I:").append(k).append('=').append(all.get(k)).append(';');
        }
        for (String k : Settings.SHADE_INT_KEYS) {
            if (all.get(k) instanceof Integer) sb.append("I:").append(k).append('=').append(all.get(k)).append(';');
        }
        return sb.toString();
    }

    static boolean importSerialized(SharedPreferences prefs, String data, String activeTag) {
        if (data == null || data.trim().isEmpty()) return false;
        Map<String, String> parsed = new LinkedHashMap<>();
        for (String entry : data.trim().split(";")) {
            int eq = entry.indexOf('=');
            if (eq > 2) {
                parsed.put(entry.substring(0, eq), entry.substring(eq + 1));
            }
        }
        if (parsed.isEmpty()) return false;

        SharedPreferences.Editor ed = prefs.edit();
        for (String k : Settings.UNLOCK_INT_KEYS) ed.remove(k);
        for (String k : Settings.APP_INT_KEYS) ed.remove(k);
        for (String k : Settings.SHADE_INT_KEYS) ed.remove(k);

        for (Map.Entry<String, String> e : parsed.entrySet()) {
            String typedKey = e.getKey();
            String val = e.getValue();
            try {
                if (typedKey.startsWith("B:")) {
                    ed.putBoolean(typedKey.substring(2), "1".equals(val));
                } else if (typedKey.startsWith("I:")) {
                    ed.putInt(typedKey.substring(2), Integer.parseInt(val));
                }
            } catch (Throwable ignored) {
            }
        }
        ed.putString(Settings.ACTIVE_PRESET, activeTag);
        ed.apply();
        return true;
    }

    static List<String> getCustomNames(SharedPreferences prefs) {
        List<String> out = new ArrayList<>();
        String raw = prefs.getString(Settings.CUSTOM_PRESET_NAMES, "");
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split("\\|")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !out.contains(trimmed)) {
                out.add(trimmed);
            }
        }
        return out;
    }

    private static void saveCustomNames(SharedPreferences.Editor ed, List<String> names) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) sb.append('|');
            sb.append(names.get(i));
        }
        ed.putString(Settings.CUSTOM_PRESET_NAMES, sb.toString());
    }

    static void saveCustomPreset(SharedPreferences prefs, String rawName) {
        if (rawName == null) return;
        String name = rawName.replace("|", "").replace("=", "").replace(";", "").trim();
        if (name.isEmpty()) return;

        List<String> names = getCustomNames(prefs);
        if (!names.contains(name)) names.add(name);
        SharedPreferences.Editor ed = prefs.edit();
        saveCustomNames(ed, names);
        ed.putString(Settings.CUSTOM_PRESET_PREFIX + name, serializeCurrent(prefs));
        ed.putString(Settings.ACTIVE_PRESET, "custom:" + name);
        ed.apply();
    }

    private static void appendBool(StringBuilder sb, SharedPreferences prefs, String key, boolean def) {
        sb.append("B:").append(key).append('=').append(prefs.getBoolean(key, def) ? "1" : "0").append(';');
    }

    static boolean applyCustomPreset(SharedPreferences prefs, String name) {
        String data = prefs.getString(Settings.CUSTOM_PRESET_PREFIX + name, null);
        return importSerialized(prefs, data, "custom:" + name);
    }

    static void deleteCustomPreset(SharedPreferences prefs, String name) {
        List<String> names = getCustomNames(prefs);
        names.remove(name);
        SharedPreferences.Editor ed = prefs.edit();
        saveCustomNames(ed, names);
        ed.remove(Settings.CUSTOM_PRESET_PREFIX + name);
        if (("custom:" + name).equals(prefs.getString(Settings.ACTIVE_PRESET, ""))) {
            ed.putString(Settings.ACTIVE_PRESET, "custom_edited");
        }
        ed.apply();
    }

    static void resetAllCustomPresets(SharedPreferences prefs) {
        List<String> names = getCustomNames(prefs);
        SharedPreferences.Editor ed = prefs.edit();
        for (String name : names) ed.remove(Settings.CUSTOM_PRESET_PREFIX + name);
        ed.remove(Settings.CUSTOM_PRESET_NAMES);
        ed.apply();
    }
}
