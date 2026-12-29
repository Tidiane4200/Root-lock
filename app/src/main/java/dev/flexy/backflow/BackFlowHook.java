package dev.flexy.backflow;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

public final class BackFlowHook {
    // Primary One UI 9 Kotlin BackPanel first, then legacy fallbacks (ZERO global View.onDraw hook)
    private static final String[] TARGET_CLASSES = new String[] {
            "com.android.systemui.navigationbar.gestural.BackPanel",
            "com.android.systemui.navigationbar.gestural.SamsungBackPanel",
            "com.android.systemui.navigationbar.gestural.NavigationBarEdgePanel"
    };

    private static final Set<Class<?>> directlyHooked = Collections.synchronizedSet(new HashSet<>());
    private static final ConcurrentHashMap<Class<?>, PanelFields> FIELD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Field> ANIM_FLOAT_POS_CACHE = new ConcurrentHashMap<>();
    private static final WeakHashMap<View, SpringState> SPRING_MAP = new WeakHashMap<>();

    // Pre-allocated drawing primitives (UI thread only — zero per-frame allocations)
    private static final Paint FILL_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint STROKE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint GLOW_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint CHEVRON_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path BLOB_PATH = new Path();
    private static final Path CHEVRON_PATH = new Path();
    private static final RectF WORK_RECT = new RectF();

    static {
        FILL_PAINT.setStyle(Paint.Style.FILL);
        STROKE_PAINT.setStyle(Paint.Style.STROKE);
        GLOW_PAINT.setStyle(Paint.Style.FILL);
        CHEVRON_PAINT.setStyle(Paint.Style.STROKE);
        CHEVRON_PAINT.setStrokeCap(Paint.Cap.ROUND);
        CHEVRON_PAINT.setStrokeJoin(Paint.Join.ROUND);
    }

    private static final class PanelFields {
        final Field horizontalTranslation;
        final Field backgroundAlpha;
        final Field arrowAlpha;
        final Field scale;
        final Field backgroundWidth;
        final Field backgroundHeight;
        final Field isLeftPanel;
        final Field triggerBack;
        final Field currentTranslation;
        final Field maxTranslation;
        final Field directProgress;
        final boolean hasAnimatedFloats;

        PanelFields(Class<?> cls) {
            this.horizontalTranslation = findFieldUp(cls, "horizontalTranslation");
            this.backgroundAlpha = findFieldUp(cls, "backgroundAlpha");
            this.arrowAlpha = findFieldUp(cls, "arrowAlpha");
            this.scale = findFieldUp(cls, "scale");
            this.backgroundWidth = findFieldUp(cls, "backgroundWidth");
            this.backgroundHeight = findFieldUp(cls, "backgroundHeight");
            this.isLeftPanel = findFirstFieldUp(cls, "isLeftPanel", "mIsLeftPanel", "mLeftPanel");
            this.triggerBack = findFirstFieldUp(cls, "mTriggerBack", "triggerBack", "mTriggered");
            this.currentTranslation = findFirstFieldUp(cls, "mCurrentTranslation", "currentTranslation", "mDesiredTranslation");
            this.maxTranslation = findFirstFieldUp(cls, "mMaxTranslation", "maxTranslation", "mTriggerThreshold");
            this.directProgress = findFirstFieldUp(cls, "mProgress", "progress");
            this.hasAnimatedFloats = (horizontalTranslation != null || backgroundAlpha != null || arrowAlpha != null);
        }
    }

    private static final class SpringState {
        float progress = 0f;
        float progressVel = 0f;
        float stretch = 0f;
        float stretchVel = 0f;
        float arrowBend = 0f;
        float arrowBendVel = 0f;
        float scale = 0f;
        float scaleVel = 0f;
        boolean lastTriggered = false;
        long lastFrameNs = 0L;
        long lastHapticMs = 0L;

        void reset() {
            progress = 0f;
            progressVel = 0f;
            stretch = 0f;
            stretchVel = 0f;
            arrowBend = 0f;
            arrowBendVel = 0f;
            scale = 0f;
            scaleVel = 0f;
            lastTriggered = false;
            lastFrameNs = 0L;
        }
    }

    public static void install(ClassLoader cl) {
        if (cl == null) return;
        for (String clsName : TARGET_CLASSES) {
            try {
                Class<?> cls = XposedHelpers.findClassIfExists(clsName, cl);
                if (cls != null && directlyHooked.add(cls)) {
                    XposedHelpers.findAndHookMethod(cls, "onDraw", Canvas.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            handleOnDraw(param);
                        }
                    });
                    XposedBridge.log("BackFlow: hooked " + clsName + ".onDraw");
                }
            } catch (Throwable t) {
                XposedBridge.log("BackFlow: hook " + clsName + " failed: " + t);
            }
        }
    }

    private static void handleOnDraw(XC_MethodHook.MethodHookParam param) {
        try {
            Object self = param.thisObject;
            if (!(self instanceof View)) return;
            if (param.args == null || param.args.length < 1 || !(param.args[0] instanceof Canvas)) return;

            View view = (View) self;
            Canvas canvas = (Canvas) param.args[0];

            // Non-blocking volatile read (async refresh in background)
            Settings cfg = RemoteSettings.get(view.getContext());
            if (!cfg.enabled) return;

            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) return;

            float density = view.getResources().getDisplayMetrics().density;
            PanelFields fields = getPanelFields(view.getClass());
            SpringState state = getOrCreateSpringState(view);

            boolean isLeft = readBoolean(fields.isLeftPanel, view, true);
            float rawProgress;
            boolean triggered;

            if (fields.hasAnimatedFloats) {
                float horiz = readAnimatedFloatPos(fields.horizontalTranslation, view);
                float bgAlpha = readAnimatedFloatPos(fields.backgroundAlpha, view);
                float arrAlpha = readAnimatedFloatPos(fields.arrowAlpha, view);
                float panelScale = readAnimatedFloatPos(fields.scale, view);
                float bgWidth = readAnimatedFloatPos(fields.backgroundWidth, view);

                float alphaSignal = Math.max(nanToZero(bgAlpha), nanToZero(arrAlpha));
                float pullPx = Float.isNaN(horiz) ? 0f : Math.abs(horiz);
                float normSpan = Math.max(38f * density, nanToZero(bgWidth) * 0.92f);
                float horizProgress = clamp(pullPx / Math.max(1f, normSpan), 0f, 1.35f);

                if (alphaSignal <= 0.012f && pullPx <= 0.5f * density) {
                    rawProgress = 0f;
                    triggered = false;
                } else {
                    rawProgress = Math.max(horizProgress, alphaSignal * 0.35f);
                    if (fields.triggerBack != null) {
                        triggered = readBoolean(fields.triggerBack, view, false);
                    } else {
                        // Hysteresis trigger detection from BackPanel's AnimatedFloat state
                        if (state.lastTriggered) {
                            triggered = alphaSignal >= 0.32f && horizProgress >= 0.44f;
                        } else {
                            triggered = alphaSignal >= 0.72f
                                    && horizProgress >= 0.62f
                                    && (Float.isNaN(panelScale) || panelScale >= 0.82f);
                        }
                    }
                }
            } else {
                triggered = readBoolean(fields.triggerBack, view, false);
                rawProgress = readLegacyProgress(fields, view, triggered);
            }

            // Advance genuine damped-spring physics
            long nowNs = SystemClock.elapsedRealtimeNanos();
            float dt = (state.lastFrameNs == 0L)
                    ? (1f / 120f)
                    : clamp((nowNs - state.lastFrameNs) / 1_000_000_000f, 0.002f, 0.033f);
            state.lastFrameNs = nowNs;

            // Elastic overshoot impulses on trigger edge transitions
            if (triggered && !state.lastTriggered) {
                state.stretchVel += 3.6f;
                state.arrowBendVel += 5.0f;
                state.scaleVel += 2.5f;
                if (cfg.hapticOnTrigger) {
                    maybeTriggerHaptic(view, state);
                }
            } else if (!triggered && state.lastTriggered) {
                state.stretchVel -= 1.6f;
                state.arrowBendVel -= 2.2f;
            }
            state.lastTriggered = triggered;

            float targetProgress = clamp(rawProgress, 0f, 1.18f);
            float overPull = Math.max(0f, rawProgress - 0.72f);
            float targetStretch = (triggered ? 0.32f : 0f) + Math.min(0.62f, overPull * 1.15f);
            float targetArrowBend = triggered ? 1.0f : clamp(rawProgress * 0.52f, 0f, 0.52f);
            float targetScale = (rawProgress <= 0.01f)
                    ? 0f
                    : (triggered ? 1.08f : (0.76f + 0.24f * clamp(rawProgress, 0f, 1f)));

            // Semi-implicit Euler spring integration (stiffness k, damping d)
            float accP = (targetProgress - state.progress) * 340f - state.progressVel * 25f;
            state.progressVel += accP * dt;
            state.progress = clamp(state.progress + state.progressVel * dt, 0f, 1.30f);

            float accSt = (targetStretch - state.stretch) * 280f - state.stretchVel * 17f;
            state.stretchVel += accSt * dt;
            state.stretch = clamp(state.stretch + state.stretchVel * dt, -0.35f, 1.25f);

            float accAb = (targetArrowBend - state.arrowBend) * 320f - state.arrowBendVel * 16f;
            state.arrowBendVel += accAb * dt;
            state.arrowBend = clamp(state.arrowBend + state.arrowBendVel * dt, -0.35f, 1.45f);

            float accSc = (targetScale - state.scale) * 300f - state.scaleVel * 19f;
            state.scaleVel += accSc * dt;
            state.scale = clamp(state.scale + state.scaleVel * dt, 0f, 1.35f);

            boolean settled = Math.abs(targetProgress - state.progress) < 0.004f
                    && Math.abs(state.progressVel) < 0.015f
                    && Math.abs(targetStretch - state.stretch) < 0.005f
                    && Math.abs(state.stretchVel) < 0.015f
                    && Math.abs(targetArrowBend - state.arrowBend) < 0.005f
                    && Math.abs(state.arrowBendVel) < 0.015f
                    && Math.abs(targetScale - state.scale) < 0.004f
                    && Math.abs(state.scaleVel) < 0.015f;

            if (rawProgress <= 0.008f && state.progress <= 0.008f && state.scale <= 0.01f) {
                state.reset();
                param.setResult(null);
                return;
            }

            drawBackIndicatorInternal(
                    canvas, w, h, isLeft,
                    state.progress, state.stretch, state.arrowBend, state.scale,
                    triggered, cfg, density);

            if (!settled && view.isAttachedToWindow()) {
                view.postInvalidateOnAnimation();
            }

            param.setResult(null);
        } catch (Throwable ignored) {
        }
    }

    private static SpringState getOrCreateSpringState(View view) {
        synchronized (SPRING_MAP) {
            SpringState s = SPRING_MAP.get(view);
            if (s == null) {
                s = new SpringState();
                SPRING_MAP.put(view, s);
            }
            return s;
        }
    }

    private static void maybeTriggerHaptic(View view, SpringState state) {
        try {
            long now = SystemClock.uptimeMillis();
            if (now - state.lastHapticMs < 120L) return;
            state.lastHapticMs = now;
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } catch (Throwable ignored) {
        }
    }

    private static PanelFields getPanelFields(Class<?> cls) {
        PanelFields cached = FIELD_CACHE.get(cls);
        if (cached != null) return cached;
        PanelFields created = new PanelFields(cls);
        FIELD_CACHE.put(cls, created);
        return created;
    }

    private static Field findFieldUp(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null && cur != View.class && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Field findFirstFieldUp(Class<?> cls, String... names) {
        for (String name : names) {
            Field f = findFieldUp(cls, name);
            if (f != null) return f;
        }
        return null;
    }

    private static boolean readBoolean(Field f, Object target, boolean def) {
        if (f == null) return def;
        try {
            return f.getBoolean(target);
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static float readFloat(Field f, Object target, float def) {
        if (f == null) return def;
        try {
            return f.getFloat(target);
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static float readAnimatedFloatPos(Field animField, Object panel) {
        if (animField == null) return Float.NaN;
        try {
            Object animObj = animField.get(panel);
            if (animObj == null) return Float.NaN;
            Class<?> animCls = animObj.getClass();
            Field posField = ANIM_FLOAT_POS_CACHE.get(animCls);
            if (posField == null) {
                posField = findFirstFieldUp(animCls, "pos", "mPos", "value", "currentValue");
                if (posField != null) {
                    ANIM_FLOAT_POS_CACHE.put(animCls, posField);
                }
            }
            if (posField != null) {
                return posField.getFloat(animObj);
            }
        } catch (Throwable ignored) {
        }
        return Float.NaN;
    }

    private static float readLegacyProgress(PanelFields fields, View view, boolean triggered) {
        float cur = readFloat(fields.currentTranslation, view, -1f);
        float max = readFloat(fields.maxTranslation, view, -1f);
        if (cur >= 0f && max > 1f) {
            return clamp(cur / max, 0f, 1.2f);
        }
        float direct = readFloat(fields.directProgress, view, -1f);
        if (direct >= 0f) {
            return clamp(direct, 0f, 1f);
        }
        float alpha = view.getAlpha();
        if (alpha <= 0.02f) return 0f;
        return triggered ? 1f : clamp(alpha, 0.25f, 0.9f);
    }

    /**
     * Public entry point kept compatible for SettingsActivity live preview.
     */
    public static void drawBackIndicator(Canvas canvas, int w, int h, boolean isLeft,
                                         float progress, boolean triggered, Settings cfg, float density) {
        float p = clamp(progress, 0f, 1f);
        if (p <= 0.005f) return;
        float stretch = triggered ? 0.28f : Math.max(0f, (p - 0.65f) * 0.45f);
        float arrowBend = triggered ? 1.0f : (p * 0.5f);
        float scale = triggered ? 1.08f : (0.78f + 0.22f * p);
        drawBackIndicatorInternal(canvas, w, h, isLeft, p, stretch, arrowBend, scale, triggered, cfg, density);
    }

    private static void drawBackIndicatorInternal(Canvas canvas, int w, int h, boolean isLeft,
                                                  float progress, float stretch, float arrowBend,
                                                  float springScale, boolean triggered,
                                                  Settings cfg, float density) {
        float p = clamp(progress, 0f, 1.25f);
        if (p <= 0.005f) return;

        float pClamped = clamp(p, 0f, 1f);
        float baseScale = (cfg.sizeScale / 100f) * Math.max(0.1f, springScale);
        int accent = cfg.resolveAccentColor();
        int alpha = Math.round(255f * clamp(p * 1.32f, 0f, 1f));

        float cy = h * 0.5f;
        float edgeMargin = 14f * density * (cfg.sizeScale / 100f);
        float travel = Math.min(w * 0.44f, 44f * density) * p + stretch * 8f * density;
        float cx = isLeft ? (edgeMargin + travel) : (w - edgeMargin - travel);

        // Volume-preserving elastic deformation along horizontal pull axis
        float stretchX = 1f + stretch * 0.18f;
        float stretchY = 1f - stretch * 0.10f;

        canvas.save();
        switch (cfg.style) {
            case Settings.STYLE_LIQUID_GLASS:
                drawLiquidGlass(canvas, cx, cy, isLeft, pClamped, stretchX, stretchY, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
            case Settings.STYLE_PIXEL_EXPRESSIVE:
                drawPixelExpressive(canvas, w, cy, isLeft, p, stretch, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
            case Settings.STYLE_IOS_CHEVRON:
                drawIosChevron(canvas, cx, cy, isLeft, pClamped, stretchX, stretchY, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
            case Settings.STYLE_NEON_GLOW:
                drawNeonGlow(canvas, cx, cy, isLeft, pClamped, stretchX, stretchY, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
            case Settings.STYLE_POINT_MINIMAL:
                drawPointMinimal(canvas, cx, cy, isLeft, pClamped, stretch, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
            case Settings.STYLE_ARC_AURORE:
            default:
                drawArcAurore(canvas, w, cy, isLeft, p, stretch, arrowBend,
                        triggered, accent, alpha, baseScale, density);
                break;
        }
        canvas.restore();
    }

    private static void drawLiquidGlass(Canvas c, float cx, float cy, boolean isLeft, float p,
                                        float sx, float sy, float arrowBend,
                                        boolean triggered, int accent, int alpha, float scale, float dp) {
        float rw = 21f * dp * scale * sx;
        float rh = 24f * dp * scale * sy;
        WORK_RECT.set(cx - rw, cy - rh, cx + rw, cy + rh);

        int topCol = triggered ? withAlpha(accent, Math.round(alpha * 0.74f)) : withAlpha(Color.WHITE, Math.round(alpha * 0.30f));
        int botCol = triggered ? withAlpha(darken(accent, 0.7f), Math.round(alpha * 0.86f)) : withAlpha(accent, Math.round(alpha * 0.38f));
        FILL_PAINT.setShader(new LinearGradient(
                WORK_RECT.left, WORK_RECT.top, WORK_RECT.right, WORK_RECT.bottom,
                topCol, botCol, Shader.TileMode.CLAMP));
        c.drawRoundRect(WORK_RECT, rh, rh, FILL_PAINT);
        FILL_PAINT.setShader(null);

        STROKE_PAINT.setShader(null);
        STROKE_PAINT.setStrokeWidth(1.4f * dp);
        STROKE_PAINT.setColor(withAlpha(Color.WHITE, Math.round(alpha * 0.74f)));
        c.drawRoundRect(WORK_RECT, rh, rh, STROKE_PAINT);

        int chevronCol = (accent == Color.WHITE && triggered) ? Color.parseColor("#111318") : Color.WHITE;
        drawChevron(c, cx, cy, isLeft, 7.5f * dp * scale, 2.4f * dp * scale, arrowBend, withAlpha(chevronCol, alpha));
    }

    private static void drawPixelExpressive(Canvas c, int w, float cy, boolean isLeft, float p,
                                            float stretch, float arrowBend,
                                            boolean triggered, int accent, int alpha, float scale, float dp) {
        float reach = (18f + 34f * p + stretch * 14f) * dp * scale;
        float halfH = (36f + 10f * Math.min(1f, p) - stretch * 5f) * dp * scale;
        float edgeX = isLeft ? 0f : w;
        float tipX = isLeft ? reach : (w - reach);

        BLOB_PATH.reset();
        BLOB_PATH.moveTo(edgeX, cy - halfH);
        BLOB_PATH.cubicTo(edgeX, cy - halfH * 0.46f, tipX, cy - halfH * 0.38f, tipX, cy);
        BLOB_PATH.cubicTo(tipX, cy + halfH * 0.38f, edgeX, cy + halfH * 0.46f, edgeX, cy + halfH);
        BLOB_PATH.close();

        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor(withAlpha(triggered ? accent : blend(accent, Color.parseColor("#1C1E26"), 0.52f),
                Math.round(alpha * 0.93f)));
        c.drawPath(BLOB_PATH, FILL_PAINT);

        float arrowX = isLeft ? (reach * 0.52f) : (w - reach * 0.52f);
        int chevronCol = (accent == Color.WHITE && triggered) ? Color.parseColor("#111318") : Color.WHITE;
        drawChevron(c, arrowX, cy, isLeft, 7f * dp * scale, 2.5f * dp * scale, arrowBend, withAlpha(chevronCol, alpha));
    }

    private static void drawIosChevron(Canvas c, float cx, float cy, boolean isLeft, float p,
                                       float sx, float sy, float arrowBend,
                                       boolean triggered, int accent, int alpha, float scale, float dp) {
        float rx = 18f * dp * scale * sx;
        float ry = 18f * dp * scale * sy;
        WORK_RECT.set(cx - rx, cy - ry, cx + rx, cy + ry);

        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor(withAlpha(Color.parseColor("#14161D"), Math.round(alpha * (triggered ? 0.82f : 0.56f))));
        c.drawOval(WORK_RECT, FILL_PAINT);

        int col = triggered ? accent : Color.WHITE;
        drawChevron(c, cx, cy, isLeft, 8.2f * dp * scale, 2.7f * dp * scale, arrowBend, withAlpha(col, alpha));
    }

    private static void drawNeonGlow(Canvas c, float cx, float cy, boolean isLeft, float p,
                                     float sx, float sy, float arrowBend,
                                     boolean triggered, int accent, int alpha, float scale, float dp) {
        float r = 19f * dp * scale;
        float glowR = r * (triggered ? 1.85f : 1.55f);

        // Soft hardware-accelerated radial halo (no software blur filter)
        GLOW_PAINT.setShader(new RadialGradient(
                cx, cy, Math.max(1f, glowR),
                new int[] {
                        withAlpha(accent, Math.round(alpha * (triggered ? 0.68f : 0.44f))),
                        withAlpha(accent, Math.round(alpha * (triggered ? 0.24f : 0.14f))),
                        Color.TRANSPARENT
                },
                new float[] { 0.38f, 0.70f, 1f },
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, glowR, GLOW_PAINT);
        GLOW_PAINT.setShader(null);

        float rx = r * sx;
        float ry = r * sy;
        WORK_RECT.set(cx - rx, cy - ry, cx + rx, cy + ry);

        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor(withAlpha(Color.parseColor("#0D0F18"), Math.round(alpha * 0.85f)));
        c.drawOval(WORK_RECT, FILL_PAINT);

        STROKE_PAINT.setShader(null);
        STROKE_PAINT.setStrokeWidth((triggered ? 2.4f : 1.7f) * dp);
        STROKE_PAINT.setColor(withAlpha(accent, alpha));
        c.drawOval(WORK_RECT, STROKE_PAINT);

        drawChevron(c, cx, cy, isLeft, 7.5f * dp * scale, 2.4f * dp * scale, arrowBend, withAlpha(Color.WHITE, alpha));
    }

    private static void drawPointMinimal(Canvas c, float cx, float cy, boolean isLeft, float p,
                                         float stretch, float arrowBend,
                                         boolean triggered, int accent, int alpha, float scale, float dp) {
        float dotR = (triggered ? 5.6f : 4.2f) * dp * scale;
        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor(withAlpha(accent, alpha));
        c.drawCircle(cx, cy, dotR, FILL_PAINT);

        float ringR = (12f + 4f * p + stretch * 3.5f) * dp * scale;
        STROKE_PAINT.setShader(null);
        STROKE_PAINT.setStrokeWidth(1.6f * dp);
        STROKE_PAINT.setColor(withAlpha(accent, Math.round(alpha * (triggered ? 0.92f : 0.45f))));
        c.drawCircle(cx, cy, ringR, STROKE_PAINT);

        float offset = (isLeft ? 10f : -10f) * dp * scale * (1f + stretch * 0.25f);
        drawChevron(c, cx + offset, cy, isLeft, 5.5f * dp * scale, 2.0f * dp * scale, arrowBend, withAlpha(Color.WHITE, alpha));
    }

    private static void drawArcAurore(Canvas c, int w, float cy, boolean isLeft, float p,
                                      float stretch, float arrowBend,
                                      boolean triggered, int accent, int alpha, float scale, float dp) {
        float arcR = (30f + 12f * p + stretch * 8f) * dp * scale;
        float edgeX = isLeft ? -arcR * 0.45f : (w + arcR * 0.45f);
        WORK_RECT.set(edgeX - arcR, cy - arcR, edgeX + arcR, cy + arcR);

        STROKE_PAINT.setShader(null);
        STROKE_PAINT.setStrokeCap(Paint.Cap.ROUND);
        STROKE_PAINT.setStrokeWidth((triggered ? 5.2f : 3.6f) * dp * scale);
        STROKE_PAINT.setColor(withAlpha(accent, alpha));
        float startAngle = isLeft ? -62f : 118f;
        c.drawArc(WORK_RECT, startAngle, 124f, false, STROKE_PAINT);

        float arrowX = isLeft
                ? (18f + 12f * p + stretch * 6f) * dp * scale
                : (w - (18f + 12f * p + stretch * 6f) * dp * scale);
        drawChevron(c, arrowX, cy, isLeft, 6.8f * dp * scale, 2.3f * dp * scale, arrowBend, withAlpha(Color.WHITE, alpha));
    }

    /**
     * Directional chevron with spring-driven arrow bend & overshoot tip extension.
     */
    private static void drawChevron(Canvas c, float cx, float cy, boolean isLeft,
                                    float size, float stroke, float arrowBend, int color) {
        CHEVRON_PAINT.setStrokeWidth(stroke);
        CHEVRON_PAINT.setColor(color);

        float bend = clamp(arrowBend, -0.3f, 1.4f);
        float tipExt = size * (0.36f + 0.18f * bend);
        float tailBack = size * (0.34f + 0.08f * bend);
        float halfSpanY = size * (0.76f - 0.10f * bend);
        float shift = (isLeft ? 1f : -1f) * size * 0.08f * bend;

        CHEVRON_PATH.reset();
        if (isLeft) {
            CHEVRON_PATH.moveTo(cx + shift - tailBack, cy - halfSpanY);
            CHEVRON_PATH.lineTo(cx + shift + tipExt, cy);
            CHEVRON_PATH.lineTo(cx + shift - tailBack, cy + halfSpanY);
        } else {
            CHEVRON_PATH.moveTo(cx + shift + tailBack, cy - halfSpanY);
            CHEVRON_PATH.lineTo(cx + shift - tipExt, cy);
            CHEVRON_PATH.lineTo(cx + shift + tailBack, cy + halfSpanY);
        }
        c.drawPath(CHEVRON_PATH, CHEVRON_PAINT);
    }

    private static float nanToZero(float v) {
        return Float.isNaN(v) ? 0f : v;
    }

    private static int withAlpha(int color, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int darken(int color, float factor) {
        return Color.argb(Color.alpha(color),
                Math.round(Color.red(color) * factor),
                Math.round(Color.green(color) * factor),
                Math.round(Color.blue(color) * factor));
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        return Color.argb(255,
                Math.round(Color.red(c1) * inv + Color.red(c2) * ratio),
                Math.round(Color.green(c1) * inv + Color.green(c2) * ratio),
                Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
