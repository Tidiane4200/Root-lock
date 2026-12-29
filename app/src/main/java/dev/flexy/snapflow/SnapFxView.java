package dev.flexy.snapflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.Choreographer;
import android.view.View;

public final class SnapFxView extends View implements Choreographer.FrameCallback {
    private static final int[] APPLE_COLORS = new int[] {
            Color.parseColor("#FF38BDF8"),
            Color.parseColor("#FF818CF8"),
            Color.parseColor("#FFE879F9"),
            Color.parseColor("#FFFB7185"),
            Color.parseColor("#FFFB923C"),
            Color.parseColor("#FFFACC15"),
            Color.parseColor("#FF34D399"),
            Color.parseColor("#FF38BDF8")
    };

    private static final int[] APPLE_IRIDESCENT = new int[] {
            Color.parseColor("#FFC084FC"),
            Color.parseColor("#FF60A5FA"),
            Color.parseColor("#FF5EEAD4"),
            Color.parseColor("#FFFDE047"),
            Color.parseColor("#FFF472B6"),
            Color.parseColor("#FFC084FC")
    };

    private static final int[] NEON_SPECTRUM = new int[] {
            Color.parseColor("#FF00F5FF"),
            Color.parseColor("#FF38BDF8"),
            Color.parseColor("#FFA855F7"),
            Color.parseColor("#FFFF2E93"),
            Color.parseColor("#FF00F5FF")
    };

    private final int style;
    private final int durationMs;
    private final Runnable onFinish;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix shaderMatrix = new Matrix();
    private final Matrix shaderMatrix2 = new Matrix();
    private final Path wavePath = new Path();

    private SweepGradient appleShader;
    private SweepGradient appleSheenShader;
    private SweepGradient neonShader;
    private SweepGradient rippleShader;
    private int shaderW = 0;
    private int shaderH = 0;

    private boolean running = false;
    private long startNs = 0L;
    private long lastFrameNs = 0L;
    private float progress = 0f;
    private float elapsedSec = 0f;

    // Real per-frame damped spring integrators (pos, vel)
    private final Spring primarySpring = new Spring();
    private final Spring secondarySpring = new Spring();
    private final Spring shutterSpring = new Spring();
    private boolean shutterTriggeredOpen = false;

    public SnapFxView(Context context, int style, int durationMs, Runnable onFinish) {
        super(context);
        this.style = style;
        this.durationMs = Math.max(350, durationMs);
        this.onFinish = onFinish;
        setWillNotDraw(false);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void start() {
        if (running) return;
        running = true;
        startNs = 0L;
        lastFrameNs = 0L;
        progress = 0f;
        elapsedSec = 0f;
        shutterTriggeredOpen = false;

        // Configure per-style physical spring initial conditions
        switch (style) {
            case Settings.STYLE_APPLE_GLOW:
                primarySpring.reset(0f, 3.2f, 1f, 220f, 16.5f);
                secondarySpring.reset(0f, 0f, 1f, 130f, 15.0f);
                break;
            case Settings.STYLE_CINEMA_SHUTTER:
                // Fast purposeful closure with gentle cushioned rebound
                shutterSpring.reset(0f, 4.5f, 1f, 340f, 21.0f);
                primarySpring.reset(0f, 0f, 1f, 180f, 18.0f);
                break;
            case Settings.STYLE_POLAROID_FLASH:
                primarySpring.reset(0f, 2.8f, 1f, 175f, 17.5f);
                secondarySpring.reset(0f, 0f, 1f, 115f, 15.5f);
                break;
            case Settings.STYLE_NEON_PULSE:
                primarySpring.reset(0f, 4.2f, 1f, 240f, 15.0f);
                secondarySpring.reset(0f, 2.0f, 1f, 150f, 14.0f);
                break;
            case Settings.STYLE_LIQUID_RIPPLE:
            default:
                primarySpring.reset(0f, 5.2f, 1f, 190f, 13.5f);
                secondarySpring.reset(0f, 0f, 1f, 120f, 12.0f);
                break;
        }

        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        running = false;
        try {
            Choreographer.getInstance().removeFrameCallback(this);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        if (startNs == 0L) {
            startNs = frameTimeNanos;
            lastFrameNs = frameTimeNanos;
        }
        float dt = (frameTimeNanos - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        dt = Math.max(0.001f, Math.min(0.033f, dt));

        float elapsedMs = (frameTimeNanos - startNs) / 1_000_000f;
        elapsedSec = elapsedMs / 1000f;
        progress = clamp01(elapsedMs / durationMs);

        // Step physical springs
        if (style == Settings.STYLE_CINEMA_SHUTTER) {
            if (!shutterTriggeredOpen && progress >= 0.27f) {
                shutterTriggeredOpen = true;
                // Release blades smoothly with cushioned velocity
                shutterSpring.setTarget(0f, 145f, 18.5f);
            }
            shutterSpring.step(dt);
        } else if (style == Settings.STYLE_APPLE_GLOW && progress > 0.66f) {
            primarySpring.setTarget(0f, 110f, 17.0f);
        } else if (style == Settings.STYLE_NEON_PULSE && progress > 0.68f) {
            primarySpring.setTarget(0f, 125f, 18.0f);
        }

        primarySpring.step(dt);
        secondarySpring.step(dt);

        invalidate();

        if (progress >= 1f) {
            running = false;
            if (onFinish != null) {
                onFinish.run();
            }
            return;
        }
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        ensureShaders(w, h);

        switch (style) {
            case Settings.STYLE_APPLE_GLOW:
                drawAppleIntelligenceGlow(canvas, w, h, progress, elapsedSec);
                break;
            case Settings.STYLE_CINEMA_SHUTTER:
                drawCinemaShutter(canvas, w, h, progress, elapsedSec);
                break;
            case Settings.STYLE_POLAROID_FLASH:
                drawPolaroidFlash(canvas, w, h, progress, elapsedSec);
                break;
            case Settings.STYLE_NEON_PULSE:
                drawNeonPulse(canvas, w, h, progress, elapsedSec);
                break;
            case Settings.STYLE_LIQUID_RIPPLE:
            default:
                drawLiquidRipple(canvas, w, h, progress, elapsedSec);
                break;
        }
    }

    private void ensureShaders(int w, int h) {
        if (shaderW == w && shaderH == h && appleShader != null) return;
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        appleShader = new SweepGradient(cx, cy, APPLE_COLORS, null);
        appleSheenShader = new SweepGradient(cx, cy, APPLE_IRIDESCENT, null);
        neonShader = new SweepGradient(cx, cy, NEON_SPECTRUM, null);
        rippleShader = new SweepGradient(cx, cy, APPLE_COLORS, null);
        shaderW = w;
        shaderH = h;
    }

    // =========================================================================
    // 1. APPLE INTELLIGENCE GLOW — Damped-spring elastic bloom & chromatic flow
    // =========================================================================
    private void drawAppleIntelligenceGlow(Canvas canvas, int w, int h, float p, float sec) {
        // Silky C2 quintic entry & velvety exit envelope
        float envIn = smootherstep(0f, 0.16f, p);
        float envOut = 1f - smootherstep(0.64f, 1.0f, p);
        float env = envIn * envOut;
        if (env <= 0.004f) return;

        // Elastic spring bloom factor (gently overshoots on capture, then settles)
        float springBloom = Math.max(0.15f, primarySpring.pos);
        // Organic dual-harmonic breathing (incommensurate frequencies)
        float breathe = 1f
                + 0.11f * (float) Math.sin(sec * 5.2f)
                + 0.06f * (float) Math.sin(sec * 8.4f + 1.3f);

        float cx = w * 0.5f;
        float cy = h * 0.5f;

        // Continuous silky chromatic rotation (non-linear ease into steady flow)
        float flowAngle = sec * 245f + 38f * (float) Math.sin(sec * 2.1f);
        shaderMatrix.reset();
        shaderMatrix.postRotate(flowAngle, cx, cy);
        appleShader.setLocalMatrix(shaderMatrix);

        // Counter-drifting iridescent harmonic sheen
        float sheenAngle = -sec * 145f + 60f;
        shaderMatrix2.reset();
        shaderMatrix2.postRotate(sheenAngle, cx, cy);
        appleSheenShader.setLocalMatrix(shaderMatrix2);

        float cornerR = dpF(42f);
        float scaleW = springBloom * breathe;

        // 5-layer volumetric soft bezel bloom (zero BlurMaskFilter)
        strokePaint.setShader(appleShader);
        float[] widths = new float[] {
                dpF(48f) * scaleW,
                dpF(30f) * scaleW,
                dpF(18f) * scaleW,
                dpF(9.5f) * scaleW,
                dpF(4.0f) * Math.min(1.25f, springBloom)
        };
        float[] alphas = new float[] { 0.09f, 0.17f, 0.30f, 0.58f, 0.94f };

        for (int i = 0; i < widths.length; i++) {
            float sw = Math.max(1f, widths[i]);
            float inset = sw * 0.34f;
            float r = Math.max(dpF(16f), cornerR - inset * 0.42f);
            rect.set(inset, inset, w - inset, h - inset);
            strokePaint.setStrokeWidth(sw);
            strokePaint.setAlpha(clamp255(Math.round(255f * env * alphas[i])));
            canvas.drawRoundRect(rect, r, r, strokePaint);
        }

        // Secondary counter-flowing iridescent silk layer
        strokePaint.setShader(appleSheenShader);
        float sheenW = Math.max(1f, dpF(14f) * scaleW);
        float sheenInset = sheenW * 0.36f;
        float sheenR = Math.max(dpF(18f), cornerR - sheenInset * 0.4f);
        rect.set(sheenInset, sheenInset, w - sheenInset, h - sheenInset);
        strokePaint.setStrokeWidth(sheenW);
        strokePaint.setAlpha(clamp255(Math.round(92f * env)));
        canvas.drawRoundRect(rect, sheenR, sheenR, strokePaint);

        // Breathing luminous white specular inner rim
        strokePaint.setShader(null);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setStrokeWidth(dpF(1.5f));
        float rimPulse = 0.72f + 0.28f * (float) Math.sin(sec * 7.5f);
        strokePaint.setAlpha(clamp255(Math.round(190f * env * rimPulse)));
        float innerInset = dpF(2.2f);
        rect.set(innerInset, innerInset, w - innerInset, h - innerInset);
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);
        strokePaint.setAlpha(255);
    }

    // =========================================================================
    // 2. CINEMA SHUTTER — Cushioned spring blades with gentle rebound & optical flash
    // =========================================================================
    private void drawCinemaShutter(Canvas canvas, int w, int h, float p, float sec) {
        // Spring-driven blade travel with natural aerodynamic cushion & micro-rebound
        float bladePos = Math.max(0f, Math.min(1.06f, shutterSpring.pos));
        float envOut = 1f - smootherstep(0.84f, 1.0f, p);
        float effectiveClose = bladePos * envOut;

        float barH = (h * 0.475f) * effectiveClose;

        // Subtle optical depth vignette across the frame during closure
        if (effectiveClose > 0.01f) {
            float maxR = (float) Math.hypot(w, h) * 0.65f;
            fillPaint.setShader(new RadialGradient(
                    w * 0.5f, h * 0.5f, Math.max(1f, maxR),
                    new int[] {
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(95f * effectiveClose)), 4, 6, 12)
                    },
                    new float[] { 0.42f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            fillPaint.setShader(null);
        }

        // Warm-white optical exposure flash centered on peak shutter closure (Gaussian bell)
        float flashDelta = (p - 0.27f) / 0.135f;
        float flashEnv = (float) Math.exp(-flashDelta * flashDelta * 1.45f) * (1f - smootherstep(0.55f, 0.72f, p));
        if (flashEnv > 0.008f) {
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float fr = (float) Math.hypot(cx, cy) * (0.85f + 0.35f * p);
            fillPaint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, fr),
                    new int[] {
                            Color.argb(clamp255(Math.round(215f * flashEnv)), 255, 253, 246),
                            Color.argb(clamp255(Math.round(135f * flashEnv)), 235, 242, 255),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.58f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, barH, w, Math.max(barH, h - barH), fillPaint);
            fillPaint.setShader(null);
        }

        // Top & bottom cinema shutter blades with anodized dark gradient
        if (barH > 0.5f) {
            int bladeAlpha = clamp255(Math.round(244f * smootherstep(0f, 0.14f, effectiveClose)));
            fillPaint.setShader(new LinearGradient(
                    0f, 0f, 0f, barH,
                    Color.argb(bladeAlpha, 5, 7, 12),
                    Color.argb(bladeAlpha, 14, 18, 26),
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, barH, fillPaint);

            fillPaint.setShader(new LinearGradient(
                    0f, h - barH, 0f, h,
                    Color.argb(bladeAlpha, 14, 18, 26),
                    Color.argb(bladeAlpha, 5, 7, 12),
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, h - barH, w, h, fillPaint);

            // Brushed metallic specular lip along each blade edge
            float edgeH = dpF(2.2f);
            float lipAlpha = clamp01(effectiveClose * 1.4f) * (0.72f + 0.28f * flashEnv);
            fillPaint.setShader(new LinearGradient(
                    0f, 0f, w, 0f,
                    new int[] {
                            Color.argb(clamp255(Math.round(50f * lipAlpha)), 200, 212, 230),
                            Color.argb(clamp255(Math.round(235f * lipAlpha)), 248, 250, 255),
                            Color.argb(clamp255(Math.round(50f * lipAlpha)), 200, 212, 230)
                    },
                    new float[] { 0f, 0.5f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, barH - edgeH, w, barH, fillPaint);
            canvas.drawRect(0f, h - barH, w, h - barH + edgeH, fillPaint);
            fillPaint.setShader(null);
        }
    }

    // =========================================================================
    // 3. POLAROID FLASH — Warm golden-white incandescent bloom with breathing decay
    // =========================================================================
    private void drawPolaroidFlash(Canvas canvas, int w, int h, float p, float sec) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float diag = (float) Math.hypot(cx, cy);

        // Smooth incandescent rise (cosine-squared over first 8%) + warm exponential breathing decay
        float rise = smootherstep(0f, 0.08f, p);
        float decay = (float) Math.exp(-Math.max(0f, p - 0.06f) * 4.4f);
        float warmBreathe = 1f + 0.06f * (float) Math.sin(sec * 9.5f);
        float flashIntensity = rise * decay * warmBreathe * (1f - smootherstep(0.75f, 1.0f, p));

        if (flashIntensity > 0.005f) {
            float bloomR = diag * (0.55f + 0.85f * smootherstep(0f, 0.65f, p));
            fillPaint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, bloomR),
                    new int[] {
                            Color.argb(clamp255(Math.round(235f * flashIntensity)), 255, 252, 240),
                            Color.argb(clamp255(Math.round(175f * flashIntensity)), 254, 232, 160),
                            Color.argb(clamp255(Math.round(70f * flashIntensity)), 251, 191, 110),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.40f, 0.76f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            fillPaint.setShader(null);

            // Subtle warm optical lens flare ring expanding gently
            float lensR = diag * (0.28f + 0.42f * smootherstep(0f, 0.55f, p));
            strokePaint.setShader(null);
            strokePaint.setStrokeWidth(dpF(18f) * (1f - 0.4f * p));
            strokePaint.setColor(Color.argb(clamp255(Math.round(48f * flashIntensity)), 255, 236, 179));
            canvas.drawCircle(cx, cy, lensR, strokePaint);
        }

        // Spring-cushioned Polaroid instant frame with soft warm border glow
        float frameIn = smootherstep(0.03f, 0.19f, p);
        float frameOut = 1f - smootherstep(0.58f, 1.0f, p);
        float frameEnv = frameIn * frameOut;
        if (frameEnv > 0.006f) {
            float settle = Math.max(0f, primarySpring.pos);
            float inset = dpF(6f) + dpF(22f) * settle;
            float botExtra = dpF(38f) * settle;
            rect.set(inset, inset, w - inset, h - inset - botExtra);

            // Soft golden-white outer halo around frame
            strokePaint.setShader(null);
            strokePaint.setStrokeWidth(dpF(22f));
            strokePaint.setColor(Color.argb(clamp255(Math.round(52f * frameEnv)), 254, 240, 199));
            canvas.drawRoundRect(rect, dpF(20f), dpF(20f), strokePaint);

            // Warm ivory Polaroid border
            strokePaint.setStrokeWidth(dpF(9.5f));
            strokePaint.setColor(Color.argb(clamp255(Math.round(238f * frameEnv)), 255, 252, 245));
            canvas.drawRoundRect(rect, dpF(18f), dpF(18f), strokePaint);

            // Fine inner cream highlight
            strokePaint.setStrokeWidth(dpF(1.2f));
            strokePaint.setColor(Color.argb(clamp255(Math.round(145f * frameEnv)), 253, 224, 155));
            canvas.drawRoundRect(rect, dpF(18f), dpF(18f), strokePaint);
        }
    }

    // =========================================================================
    // 4. NEON PULSE — Fluid elastic neon surge with continuous harmonic shimmer
    // =========================================================================
    private void drawNeonPulse(Canvas canvas, int w, int h, float p, float sec) {
        float envIn = smootherstep(0f, 0.14f, p);
        float envOut = 1f - smootherstep(0.62f, 1.0f, p);
        // Smooth harmonic shimmer (C-infinity smooth, zero sharp V-cusps)
        float shimmer = 0.78f
                + 0.14f * (float) Math.sin(sec * 12.5f)
                + 0.08f * (float) Math.cos(sec * 19.3f + 0.7f);
        float env = envIn * envOut * shimmer;
        if (env <= 0.005f) return;

        float springScale = Math.max(0.2f, primarySpring.pos);
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        shaderMatrix.reset();
        shaderMatrix.postRotate(sec * 210f, cx, cy);
        neonShader.setLocalMatrix(shaderMatrix);

        float cornerR = dpF(36f);
        strokePaint.setShader(neonShader);

        // Multi-layer volumetric neon bloom
        float[] widths = new float[] { dpF(32f) * springScale, dpF(16f) * springScale, dpF(7.5f) * springScale, dpF(3.0f) };
        float[] alphas = new float[] { 0.11f, 0.24f, 0.52f, 0.96f };
        for (int i = 0; i < widths.length; i++) {
            float sw = Math.max(1f, widths[i]);
            float inset = dpF(4f) + sw * 0.28f;
            float r = Math.max(dpF(18f), cornerR - inset * 0.35f);
            rect.set(inset, inset, w - inset, h - inset);
            strokePaint.setStrokeWidth(sw);
            strokePaint.setAlpha(clamp255(Math.round(255f * env * alphas[i])));
            canvas.drawRoundRect(rect, r, r, strokePaint);
        }

        // Spring-animated viewfinder corner brackets breathing smoothly inward on capture
        float bracketSpring = Math.max(0f, secondarySpring.pos);
        float m = dpF(22f) + dpF(10f) * bracketSpring;
        float len = dpF(26f) * (0.85f + 0.15f * springScale);

        // Soft glow under brackets
        strokePaint.setShader(null);
        strokePaint.setStrokeWidth(dpF(9f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(68f * env)), 56, 189, 248));
        drawCornerBrackets(canvas, w, h, m, len);

        // Crisp luminous white brackets
        strokePaint.setStrokeWidth(dpF(2.8f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(242f * env)), 245, 252, 255));
        drawCornerBrackets(canvas, w, h, m, len);
        strokePaint.setAlpha(255);
    }

    private void drawCornerBrackets(Canvas canvas, int w, int h, float m, float len) {
        // Top-left
        canvas.drawLine(m, m + len, m, m, strokePaint);
        canvas.drawLine(m, m, m + len, m, strokePaint);
        // Top-right
        canvas.drawLine(w - m - len, m, w - m, m, strokePaint);
        canvas.drawLine(w - m, m, w - m, m + len, strokePaint);
        // Bottom-left
        canvas.drawLine(m, h - m - len, m, h - m, strokePaint);
        canvas.drawLine(m, h - m, m + len, h - m, strokePaint);
        // Bottom-right
        canvas.drawLine(w - m - len, h - m, w - m, h - m, strokePaint);
        canvas.drawLine(w - m, h - m, w - m, h - m - len, strokePaint);
    }

    // =========================================================================
    // 5. LIQUID RIPPLE — Damped water-surface concentric ripples with capillary dispersion
    // =========================================================================
    private void drawLiquidRipple(Canvas canvas, int w, int h, float p, float sec) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.18f;

        // Subtle origin droplet surface-tension bloom at center
        float dropEnv = smootherstep(0f, 0.08f, p) * (float) Math.exp(-p * 5.2f);
        if (dropEnv > 0.006f) {
            float dropR = dpF(68f) * (0.5f + 0.8f * Math.max(0f, primarySpring.pos));
            fillPaint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, dropR),
                    new int[] {
                            Color.argb(clamp255(Math.round(145f * dropEnv)), 255, 255, 255),
                            Color.argb(clamp255(Math.round(85f * dropEnv)), 56, 189, 248),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.48f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, dropR, fillPaint);
            fillPaint.setShader(null);
        }

        // Rotate chromatic caustics smoothly
        shaderMatrix.reset();
        shaderMatrix.postRotate(sec * 115f, cx, cy);
        rippleShader.setLocalMatrix(shaderMatrix);

        // 4 dispersive damped concentric water-surface crests
        float[] delays = new float[] { 0.0f, 0.09f, 0.19f, 0.30f };
        float[] speedScale = new float[] { 1.0f, 0.88f, 0.75f, 0.62f };
        float[] ampScale = new float[] { 1.0f, 0.66f, 0.42f, 0.24f };
        float[] baseWidths = new float[] { 26f, 15f, 9f, 5f };

        for (int k = 0; k < delays.length; k++) {
            if (p <= delays[k]) continue;
            float lp = clamp01((p - delays[k]) / (1f - delays[k]));
            // Physically decelerating gravity-capillary wavefront
            float waveT = 1f - (float) Math.pow(1f - lp, 2.65);
            float rad = dpF(10f) + maxR * speedScale[k] * waveT;

            // Smooth entry + physically damped radial energy decay (1/sqrt(r) * exp(-damping))
            float fadeIn = smootherstep(0f, 0.10f, lp);
            float fadeOut = (1f - smootherstep(0.45f, 1.0f, lp)) * (float) Math.exp(-lp * 1.45f);
            float alpha = fadeIn * fadeOut * ampScale[k];
            if (alpha <= 0.005f) continue;

            // Gentle organic capillary undulation along the circular wavefront
            float sw = dpF(baseWidths[k]) * (1f - 0.48f * waveT);

            if (k == 0) {
                // Primary chromatic liquid shockwave body
                strokePaint.setShader(rippleShader);
                strokePaint.setStrokeWidth(sw * 1.35f);
                strokePaint.setAlpha(clamp255(Math.round(135f * alpha)));
                drawOrganicRippleRing(canvas, cx, cy, rad, sec, k, dpF(2.8f) * (1f - lp));

                // Luminous inner chromatic meniscus
                strokePaint.setStrokeWidth(sw * 0.55f);
                strokePaint.setAlpha(clamp255(Math.round(190f * alpha)));
                drawOrganicRippleRing(canvas, cx, cy, rad, sec, k, dpF(2.8f) * (1f - lp));
            } else {
                // Trailing dispersive water-surface harmonic ripples
                strokePaint.setShader(null);
                int tint = (k % 2 == 1) ? Color.parseColor("#FF38BDF8") : Color.parseColor("#FF818CF8");
                strokePaint.setColor(tint);
                strokePaint.setStrokeWidth(sw);
                strokePaint.setAlpha(clamp255(Math.round(130f * alpha)));
                drawOrganicRippleRing(canvas, cx, cy, rad, sec, k, dpF(2.2f) * (1f - lp));
            }

            // Crisp specular surface-tension crest
            strokePaint.setShader(null);
            strokePaint.setColor(Color.WHITE);
            strokePaint.setStrokeWidth(dpF(k == 0 ? 3.0f : 1.6f) * (1f - 0.35f * lp));
            strokePaint.setAlpha(clamp255(Math.round((k == 0 ? 235f : 175f) * alpha)));
            drawOrganicRippleRing(canvas, cx, cy, rad, sec, k, dpF(2.2f) * (1f - lp));
        }

        strokePaint.setAlpha(255);
    }

    private void drawOrganicRippleRing(Canvas canvas, float cx, float cy, float rad, float sec, int idx, float wobbleAmp) {
        if (wobbleAmp <= 0.35f) {
            canvas.drawCircle(cx, cy, rad, strokePaint);
            return;
        }
        int segs = 48;
        wavePath.reset();
        float firstX = 0f;
        float firstY = 0f;
        float prevX = 0f;
        float prevY = 0f;
        for (int i = 0; i <= segs; i++) {
            double ang = (i / (double) segs) * Math.PI * 2.0;
            float w1 = (float) Math.sin(ang * 4.0 + sec * 5.5f + idx * 1.4f);
            float w2 = (float) Math.cos(ang * 7.0 - sec * 3.8f + idx * 2.1f);
            float r = rad + (w1 * 0.65f + w2 * 0.35f) * wobbleAmp;
            float x = cx + (float) Math.cos(ang) * r;
            float y = cy + (float) Math.sin(ang) * r;
            if (i == 0) {
                firstX = x;
                firstY = y;
                prevX = x;
                prevY = y;
                wavePath.moveTo(x, y);
            } else {
                float mx = (prevX + x) * 0.5f;
                float my = (prevY + y) * 0.5f;
                wavePath.quadTo(prevX, prevY, mx, my);
                prevX = x;
                prevY = y;
            }
        }
        wavePath.quadTo(prevX, prevY, firstX, firstY);
        wavePath.close();
        canvas.drawPath(wavePath, strokePaint);
    }

    // =========================================================================
    // PHYSICS & MATH HELPERS
    // =========================================================================

    private static final class Spring {
        float pos;
        float vel;
        float target;
        float stiffness;
        float damping;

        void reset(float pos, float vel, float target, float stiffness, float damping) {
            this.pos = pos;
            this.vel = vel;
            this.target = target;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        void setTarget(float target, float stiffness, float damping) {
            this.target = target;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        void step(float dt) {
            // Sub-stepped semi-implicit Euler for unconditional stability at any refresh rate
            int sub = 2;
            float h = dt / sub;
            for (int i = 0; i < sub; i++) {
                float force = -stiffness * (pos - target) - damping * vel;
                vel += force * h;
                pos += vel * h;
            }
        }
    }

    private static float clamp01(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private static float smootherstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / Math.max(0.0001f, edge1 - edge0));
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
