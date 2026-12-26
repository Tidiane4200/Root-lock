package dev.flexy.chargeflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

public final class ChargeAnimView extends View implements Choreographer.FrameCallback {
    private static final int PARTICLE_COUNT = 56;

    private final boolean wireless;
    private final int style;
    private final int level;
    private final String powerLabel;
    private final int durationMs;
    private final int primaryColor;
    private final int secondaryColor;
    private final int accentColor;
    private final int hotColor;
    private final boolean showWatts;
    private final boolean dimBg;
    private final Runnable onFinished;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pctSignPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF rect2 = new RectF();
    private final Path path = new Path();
    private final Path boltPath = new Path();

    // Deterministic particle attributes (zero per-frame Random allocations)
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT];
    private final float[] pSpread = new float[PARTICLE_COUNT];
    private final float[] pSize = new float[PARTICLE_COUNT];
    private final float[] pAngle = new float[PARTICLE_COUNT];
    private final float[] pDepth = new float[PARTICLE_COUNT];

    private long startMs = 0L;
    private boolean running = false;
    private boolean dismissed = false;

    public ChargeAnimView(
            Context ctx,
            boolean wireless,
            int style,
            int level,
            String powerLabel,
            Settings cfg,
            Runnable onFinished) {
        super(ctx);
        this.wireless = wireless;
        this.style = style;
        this.level = Math.max(0, Math.min(100, level));
        this.powerLabel = powerLabel != null ? powerLabel : (wireless ? "Charge sans fil" : "Charge rapide");
        this.durationMs = cfg.durationMs;
        this.showWatts = cfg.showWatts;
        this.dimBg = cfg.dimBg;
        this.onFinished = onFinished;

        int[] colors = resolveColors(cfg.colorMode, this.level, wireless);
        this.primaryColor = colors[0];
        this.secondaryColor = colors[1];
        this.accentColor = colors[2];
        this.hotColor = blendColor(primaryColor, Color.WHITE, 0.72f);

        Typeface boldTf = Typeface.create("sans-serif", Typeface.BOLD);
        Typeface medTf = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(boldTf);
        textPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            textPaint.setFontFeatureSettings("tnum");
        }

        pctSignPaint.setColor(Color.argb(230, 235, 245, 255));
        pctSignPaint.setTypeface(medTf);
        pctSignPaint.setTextAlign(Paint.Align.LEFT);

        subTextPaint.setColor(Color.argb(230, 238, 244, 255));
        subTextPaint.setTypeface(medTf);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            subTextPaint.setLetterSpacing(0.03f);
        }

        initParticles();
    }

    private void initParticles() {
        int seed = 0x5F3759DF ^ (style * 997) ^ (wireless ? 0x1337 : 0x7331);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            seed = nextRand(seed);
            pPhase[i] = (seed & 0xFFFF) / 65536f;
            seed = nextRand(seed);
            pSpeed[i] = 0.55f + ((seed & 0xFFFF) / 65536f) * 1.15f;
            seed = nextRand(seed);
            pSpread[i] = ((seed & 0xFFFF) / 65536f) * 2f - 1f; // -1..1
            seed = nextRand(seed);
            pSize[i] = 1.4f + ((seed & 0xFFFF) / 65536f) * 3.4f;
            seed = nextRand(seed);
            pAngle[i] = ((seed & 0xFFFF) / 65536f) * 360f;
            seed = nextRand(seed);
            pDepth[i] = 0.25f + ((seed & 0xFFFF) / 65536f) * 0.75f;
        }
    }

    private static int nextRand(int s) {
        s ^= (s << 13);
        s ^= (s >>> 17);
        s ^= (s << 5);
        return s;
    }

    private static int[] resolveColors(int colorMode, int level, boolean wireless) {
        switch (colorMode) {
            case 1: return new int[]{Color.parseColor("#10B981"), Color.parseColor("#34D399"), Color.parseColor("#6EE7B7")};
            case 2: return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#38BDF8"), Color.parseColor("#818CF8")};
            case 3: return new int[]{Color.parseColor("#2563EB"), Color.parseColor("#60A5FA"), Color.parseColor("#38BDF8")};
            case 4: return new int[]{Color.parseColor("#8B5CF6"), Color.parseColor("#C084FC"), Color.parseColor("#F472B6")};
            case 5: return new int[]{Color.parseColor("#F59E0B"), Color.parseColor("#FDE047"), Color.parseColor("#FB923C")};
            case 6: return new int[]{Color.parseColor("#EC4899"), Color.parseColor("#FB7185"), Color.parseColor("#C084FC")};
            case 0:
            default:
                if (level <= 20) {
                    return new int[]{Color.parseColor("#F97316"), Color.parseColor("#FB923C"), Color.parseColor("#FDE047")};
                }
                if (wireless) {
                    return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#8B5CF6"), Color.parseColor("#38BDF8")};
                }
                return new int[]{Color.parseColor("#10B981"), Color.parseColor("#38BDF8"), Color.parseColor("#34D399")};
        }
    }

    public void start() {
        if (running) return;
        running = true;
        startMs = SystemClock.uptimeMillis();
        Choreographer.getInstance().postFrameCallback(this);
    }

    public void dismissNow() {
        if (dismissed) return;
        dismissed = true;
        running = false;
        try {
            Choreographer.getInstance().removeFrameCallback(this);
        } catch (Throwable ignored) {
        }
        if (onFinished != null) {
            onFinished.run();
        }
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
    public boolean onTouchEvent(MotionEvent event) {
        if (event != null && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            dismissNow();
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running || dismissed) return;
        long elapsed = SystemClock.uptimeMillis() - startMs;
        if (elapsed >= durationMs) {
            dismissNow();
            return;
        }
        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    // --- Math & Color Helpers ---

    private static float clamp01(float x) {
        return Math.max(0f, Math.min(1f, x));
    }

    private static float easeOutCubic(float x) {
        float t = clamp01(x);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static float easeOutQuint(float x) {
        float t = clamp01(x);
        float inv = 1f - t;
        return 1f - inv * inv * inv * inv * inv;
    }

    private static float easeOutBack(float x) {
        float t = clamp01(x);
        float c1 = 1.45f;
        float c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3f - 2f * t);
    }

    private static int withAlpha(int color, float alpha01) {
        int a = Math.max(0, Math.min(255, Math.round(clamp01(alpha01) * 255f)));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int blendColor(int c1, int c2, float ratio) {
        float t = clamp01(ratio);
        float inv = 1f - t;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * t);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * t);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * t);
        return Color.rgb(r, g, b);
    }

    private int displayLevel(float p) {
        float countP = easeOutQuint(p / 0.36f);
        int start = Math.max(0, level - Math.min(level, 18));
        return Math.min(level, start + Math.round((level - start) * countP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long elapsed = SystemClock.uptimeMillis() - startMs;
        float progress = clamp01(elapsed / (float) durationMs);
        float sec = elapsed / 1000f;
        float d = getResources().getDisplayMetrics().density;

        float envIn = easeOutCubic(progress / 0.13f);
        float envOut = progress > 0.83f ? 1f - easeOutCubic((progress - 0.83f) / 0.17f) : 1f;
        float env = envIn * envOut;

        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h * 0.56f;

        if (dimBg) {
            drawCinematicBackdrop(canvas, w, h, cx, wireless ? cy : h, env);
        }

        if (wireless) {
            drawWirelessAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        } else {
            drawWiredAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        }
    }

    private void drawCinematicBackdrop(Canvas c, int w, int h, float fx, float fy, float env) {
        // Deep obsidian vignette with subtle focal energy tint
        float maxR = (float) Math.hypot(w, h) * 0.85f;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                fx, fy, maxR,
                new int[]{
                        withAlpha(blendColor(Color.rgb(8, 12, 22), primaryColor, 0.16f), 0.70f * env),
                        Color.argb(Math.round(188 * env), 5, 8, 16),
                        Color.argb(Math.round(218 * env), 2, 4, 10)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(0f, 0f, w, h, glowPaint);
        glowPaint.setShader(null);
    }

    // =========================================================================
    // SHARED GPU-ACCELERATED VISUAL PRIMITIVES (NO BlurMaskFilter)
    // =========================================================================

    private void drawBloomCircle(Canvas c, float x, float y, float radius, int color, float alpha) {
        if (radius <= 1f || alpha <= 0.004f) return;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                x, y, radius,
                new int[]{
                        withAlpha(hotColor, 0.55f * alpha),
                        withAlpha(color, 0.42f * alpha),
                        withAlpha(color, 0.12f * alpha),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.28f, 0.65f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, glowPaint);
        glowPaint.setShader(null);
    }

    private void drawSoftGlow(Canvas c, float x, float y, float radius, int color, float alpha) {
        if (radius <= 1f || alpha <= 0.004f) return;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                x, y, radius,
                new int[]{
                        withAlpha(color, alpha),
                        withAlpha(color, alpha * 0.35f),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, glowPaint);
        glowPaint.setShader(null);
    }

    private void drawPortAnchor(Canvas c, float cx, float portY, float d, float sec, float env) {
        float pulse = 0.85f + 0.15f * (float) Math.sin(sec * 8f);
        // Wide bottom ambient glow
        drawSoftGlow(c, cx, portY + 8f * d, 130f * d * pulse, primaryColor, 0.45f * env);
        drawBloomCircle(c, cx, portY, 46f * d * pulse, secondaryColor, 0.72f * env);
        // Crisp luminous USB-C horizontal bar
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx - 26f * d, portY, cx + 26f * d, portY,
                new int[]{Color.TRANSPARENT, withAlpha(hotColor, 0.95f * env), Color.TRANSPARENT},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rect.set(cx - 26f * d, portY - 3.5f * d, cx + 26f * d, portY + 3.5f * d);
        c.drawRoundRect(rect, 3.5f * d, 3.5f * d, paint);
        paint.setShader(null);
    }

    /**
     * Crisp vector lightning bolt (no emoji), with layered radial bloom + gradient fill + bright core.
     */
    private void drawVectorBolt(Canvas c, float cx, float cy, float size, float env, boolean tinted) {
        if (size <= 1f || env <= 0.01f) return;
        drawSoftGlow(c, cx, cy, size * 1.45f, primaryColor, 0.58f * env);

        float halfH = size * 0.5f;
        float halfW = size * 0.36f;
        boltPath.reset();
        // Sleek sculpted modern lightning bolt geometry
        boltPath.moveTo(cx + halfW * 0.18f, cy - halfH);
        boltPath.lineTo(cx - halfW * 0.95f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.04f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.22f, cy + halfH);
        boltPath.lineTo(cx + halfW * 0.95f, cy - halfH * 0.12f);
        boltPath.lineTo(cx + halfW * 0.05f, cy - halfH * 0.12f);
        boltPath.close();

        paint.setStyle(Paint.Style.FILL);
        if (tinted) {
            paint.setShader(new LinearGradient(
                    cx, cy - halfH, cx, cy + halfH,
                    withAlpha(Color.WHITE, env),
                    withAlpha(secondaryColor, env),
                    Shader.TileMode.CLAMP));
        } else {
            paint.setShader(new LinearGradient(
                    cx, cy - halfH, cx, cy + halfH,
                    withAlpha(Color.WHITE, env),
                    withAlpha(hotColor, env),
                    Shader.TileMode.CLAMP));
        }
        c.drawPath(boltPath, paint);
        paint.setShader(null);
    }

    /**
     * Multi-layer bloom rotating sweep ring with a bright leading comet flare.
     */
    private void drawBloomSweepRing(Canvas c, float cx, float cy, float rad, float stroke,
                                    float deg, float env, int colA, int colB) {
        if (rad <= 2f || env <= 0.01f) return;
        c.save();
        c.rotate(deg, cx, cy);

        // Outer soft bloom stroke
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke * 2.6f);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(colA, 0.06f * env),
                        withAlpha(colA, 0.24f * env),
                        withAlpha(colB, 0.32f * env),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.22f, 0.65f, 0.95f, 1f}));
        c.drawCircle(cx, cy, rad, paint);

        // Main crisp luminous stroke
        paint.setStrokeWidth(stroke);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(colA, 0.18f * env),
                        withAlpha(colA, 0.92f * env),
                        withAlpha(colB, env),
                        withAlpha(Color.WHITE, 0.95f * env)
                },
                new float[]{0f, 0.25f, 0.68f, 0.92f, 1f}));
        c.drawCircle(cx, cy, rad, paint);
        paint.setShader(null);

        // White-hot leading comet head at angle 0
        drawBloomCircle(c, cx + rad, cy, stroke * 2.8f, colB, 0.9f * env);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(Color.WHITE, 0.95f * env));
        c.drawCircle(cx + rad, cy, stroke * 0.58f, paint);

        c.restore();
    }

    /**
     * Frosted glass circular disc with diagonal sheen and specular rim.
     */
    private void drawFrostedGlassDisc(Canvas c, float cx, float cy, float r, float d, float env, float tintAlpha) {
        // Dark translucent obsidian glass fill
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                Color.argb(Math.round(215 * env), 20, 26, 40),
                Color.argb(Math.round(235 * env), 8, 11, 20),
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        // Top-left subtle glass reflection wash
        paint.setShader(new RadialGradient(
                cx - r * 0.35f, cy - r * 0.38f, r * 1.15f,
                new int[]{
                        Color.argb(Math.round(75 * tintAlpha * env), 255, 255, 255),
                        withAlpha(primaryColor, 0.14f * tintAlpha * env),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        // Crisp specular rim highlight
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * d);
        paint.setShader(new LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                Color.argb(Math.round(160 * env), 255, 255, 255),
                withAlpha(secondaryColor, 0.45f * env),
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    /**
     * Centered hero readout: vector lightning bolt + counting big percentage + sleek power pill.
     */
    private void drawCenterReadout(Canvas c, float cx, float cy, float d, float p, float env,
                                   float pctSp, float subSp, boolean showBoltAbove) {
        int shown = displayLevel(p);
        String numStr = String.valueOf(shown);

        float pctPx = pctSp * d;
        float signPx = pctPx * 0.48f;
        textPaint.setTextSize(pctPx);
        textPaint.setAlpha(Math.round(255 * env));
        textPaint.setShadowLayer(12f * d, 0f, 2f * d, withAlpha(primaryColor, 0.55f * env));

        pctSignPaint.setTextSize(signPx);
        pctSignPaint.setAlpha(Math.round(230 * env));
        pctSignPaint.setShadowLayer(8f * d, 0f, 1f * d, withAlpha(primaryColor, 0.45f * env));

        float numW = textPaint.measureText(numStr);
        float signW = pctSignPaint.measureText("%");
        float totalW = numW + signW + 2f * d;

        float boltScale = easeOutBack(p / 0.24f);
        float yNum = showBoltAbove ? cy + pctPx * 0.34f : cy + pctPx * 0.18f;

        if (showBoltAbove) {
            float boltSize = Math.max(18f * d, pctPx * 0.62f) * boltScale;
            drawVectorBolt(c, cx, cy - pctPx * 0.56f, boltSize, env, true);
        }

        // Draw number + % optically centered
        float numCenterX = cx - signW * 0.5f;
        c.drawText(numStr, numCenterX, yNum, textPaint);
        c.drawText("%", numCenterX + numW * 0.5f + 2f * d, yNum - pctPx * 0.04f, pctSignPaint);

        textPaint.clearShadowLayer();
        pctSignPaint.clearShadowLayer();

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextSize(subSp * d);
            subTextPaint.setAlpha(Math.round(230 * env));
            float subY = yNum + subSp * d * 1.85f;
            float subW = subTextPaint.measureText(powerLabel);
            float pillPadX = 12f * d;
            float pillH = subSp * d * 1.85f;
            rect2.set(cx - subW * 0.5f - pillPadX, subY - pillH * 0.68f,
                    cx + subW * 0.5f + pillPadX, subY + pillH * 0.32f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(Math.round(110 * env), 10, 14, 24));
            c.drawRoundRect(rect2, pillH * 0.5f, pillH * 0.5f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * d);
            paint.setColor(withAlpha(primaryColor, 0.42f * env));
            c.drawRoundRect(rect2, pillH * 0.5f, pillH * 0.5f, paint);

            c.drawText(powerLabel, cx, subY, subTextPaint);
        }
    }

    // =========================================================================
    // 10 WIRED ANIMATIONS — ORIGINATING FROM BOTTOM USB-C PORT
    // =========================================================================

    private void drawWiredAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                    float p, float sec, float env, float envIn) {
        float portY = h - 10f * d;

        switch (style) {
            case Settings.PAIR_MAGSAFE:
                drawWiredMagSafePill(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_HYPEROS:
                drawWiredHyperOsSurge(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_COLOROS:
                drawWiredColorOsLiquid(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_NEON_CYBER:
                drawWiredNeonCyber(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_AURORA:
                drawWiredAuroraCurtain(c, w, h, cx, portY, d, p, sec, env, envIn);
                break;
            case Settings.PAIR_PLASMA:
                drawWiredPlasmaArcs(c, w, h, cx, h * 0.60f, portY, d, p, sec, env);
                break;
            case Settings.PAIR_PIXEL:
                drawWiredPixelCapsule(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_LIQUID_GLASS:
                drawWiredLiquidGlass(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_WARP:
                drawWiredWarpDrive(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_SONAR:
            default:
                drawWiredSonarPulse(c, w, h, cx, portY, d, p, sec, env);
                break;
        }
    }

    private void drawWiredMagSafePill(Canvas c, int w, int h, float cx, float portY,
                                      float d, float p, float sec, float env) {
        float rise = easeOutBack(p / 0.25f);
        float pillY = portY - 40f * d - rise * (h * 0.145f);
        float pillW = Math.min(w * 0.80f, 276f * d);
        float pillH = 82f * d;

        // Bottom USB-C shockwaves & luminous energy tether
        drawPortAnchor(c, cx, portY, d, sec, env);
        for (int k = 0; k < 3; k++) {
            float wp = (sec * 0.85f + k * 0.33f) % 1f;
            float rad = (24f + easeOutCubic(wp) * 210f) * d;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((3.5f * (1f - wp) + 0.8f) * d);
            paint.setColor(withAlpha(k % 2 == 0 ? primaryColor : secondaryColor, (1f - wp) * 0.55f * env));
            c.drawCircle(cx, portY, rad, paint);
        }

        // Vertical magnetic energy beam linking USB-C port to pill
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx, portY, cx, pillY + pillH * 0.45f,
                new int[]{withAlpha(hotColor, 0.75f * env), withAlpha(primaryColor, 0.35f * env), Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        rect.set(cx - 18f * d, pillY + pillH * 0.35f, cx + 18f * d, portY);
        c.drawRect(rect, paint);
        paint.setShader(null);

        // Rising micro-sparks from USB-C port into pill
        for (int i = 0; i < 28; i++) {
            float t = (sec * pSpeed[i] * 0.9f + pPhase[i]) % 1f;
            float py = portY - t * (portY - pillY + 20f * d);
            float px = cx + pSpread[i] * (46f * (1f - t * 0.55f)) * d;
            float alpha = (float) Math.sin(t * Math.PI) * 0.85f * env;
            paint.setColor(withAlpha(i % 2 == 0 ? hotColor : secondaryColor, alpha));
            c.drawCircle(px, py, pSize[i] * 0.72f * d, paint);
        }

        // Ambient bloom behind pill
        drawSoftGlow(c, cx, pillY, pillW * 0.75f, primaryColor, 0.42f * env);

        // Sleek frosted obsidian pill body
        rect.set(cx - pillW * 0.5f, pillY - pillH * 0.5f, cx + pillW * 0.5f, pillY + pillH * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                Color.argb(Math.round(235 * env), 18, 23, 35),
                Color.argb(Math.round(242 * env), 9, 12, 20),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

        // Top subtle specular reflection inside pill
        rect2.set(rect.left + 8f * d, rect.top + 2.5f * d, rect.right - 8f * d, pillY);
        paint.setShader(new LinearGradient(cx, rect2.top, cx, rect2.bottom,
                Color.argb(Math.round(42 * env), 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect2, pillH * 0.42f, pillH * 0.42f, paint);

        // Luminous gradient border around pill
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f * d);
        paint.setShader(new LinearGradient(rect.left, pillY, rect.right, pillY,
                new int[]{withAlpha(primaryColor, 0.95f * env), withAlpha(hotColor, 0.9f * env), withAlpha(secondaryColor, 0.95f * env)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);
        paint.setShader(null);

        // Left circular animated progress gauge + vector lightning bolt
        float ringCx = rect.left + pillH * 0.5f + 4f * d;
        float ringR = 23f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4.5f * d);
        paint.setColor(withAlpha(primaryColor, 0.22f * env));
        c.drawCircle(ringCx, pillY, ringR, paint);

        float sweep = 360f * (level / 100f) * easeOutCubic(p / 0.42f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(withAlpha(primaryColor, env));
        rect2.set(ringCx - ringR, pillY - ringR, ringCx + ringR, pillY + ringR);
        c.drawArc(rect2, -90f, Math.max(18f, sweep), false, paint);
        drawVectorBolt(c, ringCx, pillY, 20f * d * easeOutBack(p / 0.26f), env, true);

        // Right typography: smoothly counting percentage + watts label
        float textX = ringCx + ringR + 16f * d;
        int shown = displayLevel(p);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(26f * d);
        textPaint.setAlpha(Math.round(255 * env));
        textPaint.setShadowLayer(8f * d, 0f, 1f * d, withAlpha(primaryColor, 0.5f * env));
        float numY = showWatts ? pillY - 2f * d : pillY + 9f * d;
        c.drawText(shown + "%", textX, numY, textPaint);
        textPaint.clearShadowLayer();
        textPaint.setTextAlign(Paint.Align.CENTER);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setTextSize(11.5f * d);
            subTextPaint.setAlpha(Math.round(205 * env));
            c.drawText(powerLabel, textX, pillY + 18f * d, subTextPaint);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawWiredHyperOsSurge(Canvas c, int w, int h, float cx, float cy, float portY,
                                       float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.25f);
        float ringR = 96f * d * scale;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Focused energy conduit shooting from USB-C up to the turbine
        float beamTop = cy + ringR * 0.72f;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx, portY, cx, beamTop,
                new int[]{withAlpha(hotColor, 0.85f * env), withAlpha(primaryColor, 0.55f * env), Color.TRANSPARENT},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - 28f * d, portY);
        path.quadTo(cx - 8f * d, (portY + beamTop) * 0.5f, cx - 22f * d, beamTop);
        path.lineTo(cx + 22f * d, beamTop);
        path.quadTo(cx + 8f * d, (portY + beamTop) * 0.5f, cx + 28f * d, portY);
        path.close();
        c.drawPath(path, paint);

        // Hot narrow center filament
        paint.setShader(new LinearGradient(cx, portY, cx, beamTop,
                withAlpha(Color.WHITE, 0.9f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        rect.set(cx - 3f * d, beamTop, cx + 3f * d, portY);
        c.drawRect(rect, paint);
        paint.setShader(null);

        // 56 spiraling high-speed energy particles ascending into the turbine
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (0.9f + pSpeed[i] * 0.65f) + pPhase[i]) % 1f;
            float py = portY - t * (portY - cy + 16f * d);
            float pinch = 1f - 0.58f * (float) Math.sin(t * Math.PI);
            float swirl = (float) Math.sin(t * 9f + pAngle[i] + sec * 5.5f);
            float px = cx + (pSpread[i] * 48f * pinch + swirl * 16f) * d;
            float alpha = (float) Math.sin(t * Math.PI) * 0.92f * env;
            int col = (i % 3 == 0) ? hotColor : (i % 2 == 0 ? primaryColor : secondaryColor);

            // Motion trail
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(pSize[i] * 0.55f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(col, alpha * 0.65f));
            c.drawLine(px, py, px, py + (12f + pSpeed[i] * 12f) * d, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(col, alpha));
            c.drawCircle(px, py, pSize[i] * 0.68f * d, paint);
        }

        // Central HyperOS dual-turbine
        drawSoftGlow(c, cx, cy, ringR * 1.65f, primaryColor, 0.44f * env);
        drawFrostedGlassDisc(c, cx, cy, ringR * 0.88f, d, env, 0.85f);
        drawBloomSweepRing(c, cx, cy, ringR, 6.5f * d, sec * 260f, env, primaryColor, secondaryColor);
        drawBloomSweepRing(c, cx, cy, ringR * 1.16f, 3.0f * d, -sec * 175f + 120f, env * 0.78f, secondaryColor, accentColor);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 12f, true);
    }

    private void drawWiredColorOsLiquid(Canvas c, int w, int h, float cx, float portY,
                                        float d, float p, float sec, float env) {
        float targetH = h * (0.30f + 0.14f * (level / 100f));
        float waveH = targetH * easeOutCubic(p / 0.30f);
        float baseY = h - waveH;

        drawSoftGlow(c, cx, h, w * 0.72f, primaryColor, 0.52f * env);

        // 3 overlapping translucent liquid wave layers for rich 3D depth
        for (int layer = 0; layer < 3; layer++) {
            float phaseShift = layer * 1.7f;
            float speed = (3.8f + layer * 1.4f) * (layer % 2 == 0 ? 1f : -1f);
            float amp = (13f - layer * 2.5f) * d;
            float yOff = (layer - 1) * 10f * d;

            path.reset();
            path.moveTo(0f, h);
            path.lineTo(0f, baseY + yOff);
            int steps = 36;
            for (int i = 0; i <= steps; i++) {
                float frac = i / (float) steps;
                float x = w * frac;
                float swell = (float) Math.sin(frac * Math.PI) * 14f * d;
                float y = baseY + yOff - swell
                        + (float) Math.sin(frac * 6.5f + sec * speed + phaseShift) * amp
                        + (float) Math.cos(frac * 11f - sec * 2.4f + layer) * (amp * 0.35f);
                path.lineTo(x, y);
            }
            path.lineTo(w, h);
            path.close();

            paint.setStyle(Paint.Style.FILL);
            int topCol = layer == 2 ? hotColor : (layer == 1 ? primaryColor : secondaryColor);
            int botCol = layer == 2 ? primaryColor : secondaryColor;
            paint.setShader(new LinearGradient(0f, baseY - 24f * d, 0f, h,
                    withAlpha(topCol, (layer == 2 ? 0.62f : 0.34f) * env),
                    withAlpha(botCol, (layer == 2 ? 0.88f : 0.55f) * env),
                    Shader.TileMode.CLAMP));
            c.drawPath(path, paint);

            // Bright luminescent meniscus rim on front wave
            if (layer == 2) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.6f * d);
                paint.setShader(new LinearGradient(0f, baseY, w, baseY,
                        new int[]{withAlpha(secondaryColor, 0.4f * env), withAlpha(Color.WHITE, 0.92f * env), withAlpha(primaryColor, 0.4f * env)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                c.drawPath(path, paint);
            }
            paint.setShader(null);
        }

        // 48 rising effervescent glowing bubbles with specular highlights
        for (int i = 0; i < 48; i++) {
            float bt = (sec * (0.45f + pSpeed[i] * 0.45f) + pPhase[i]) % 1f;
            float bx = cx + pSpread[i] * (w * 0.44f) + (float) Math.sin(sec * 3.2f + i) * 10f * d;
            float by = portY - bt * (waveH * 1.25f);
            float br = (2.2f + pSize[i] * 1.55f) * d * (0.6f + 0.4f * (1f - bt));
            float ba = (float) Math.sin(bt * Math.PI) * 0.82f * env;

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.25f));
            c.drawCircle(bx, by, br, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f * d);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.72f));
            c.drawCircle(bx, by, br, paint);
            // Tiny specular dot
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.95f));
            c.drawCircle(bx - br * 0.3f, by - br * 0.3f, br * 0.22f, paint);
        }

        drawPortAnchor(c, cx, portY, d, sec, env);
        drawCenterReadout(c, cx, baseY + waveH * 0.44f, d, p, env, 42f, 12.5f, true);
    }

    private void drawWiredNeonCyber(Canvas c, int w, int h, float cx, float cy, float portY,
                                    float d, float p, float sec, float env) {
        float grow = easeOutBack(p / 0.24f);
        float hexR = 98f * d * grow;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Cyber circuit conduit + side traces from bottom port
        float stemTop = cy + hexR;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        // Outer glow line
        paint.setStrokeWidth(10f * d);
        paint.setColor(withAlpha(primaryColor, 0.22f * env));
        c.drawLine(cx, portY, cx, stemTop, paint);
        // Core line
        paint.setStrokeWidth(2.6f * d);
        paint.setColor(withAlpha(hotColor, 0.95f * env));
        c.drawLine(cx, portY, cx, stemTop, paint);

        // Side stepped circuit traces
        for (int side = -1; side <= 1; side += 2) {
            float sx = cx + side * 26f * d;
            path.reset();
            path.moveTo(cx + side * 12f * d, portY);
            path.lineTo(sx, portY - 36f * d);
            path.lineTo(sx, stemTop + 26f * d);
            path.lineTo(cx + side * 14f * d, stemTop + 8f * d);
            paint.setStrokeWidth(1.6f * d);
            paint.setColor(withAlpha(secondaryColor, 0.58f * env));
            c.drawPath(path, paint);
        }

        // Travelling upward data packets along conduit
        for (int i = 0; i < 6; i++) {
            float t = (sec * 1.55f + i / 6f) % 1f;
            float py = portY - t * (portY - stemTop);
            drawBloomCircle(c, cx, py, 12f * d, hotColor, (1f - t * 0.4f) * env);
        }

        // Soft bloom behind hexagon
        drawSoftGlow(c, cx, cy, hexR * 1.65f, primaryColor, 0.40f * env);

        // Outer rotating cyber hexagon
        buildPolygonPath(path, cx, cy, hexR * 1.12f, 6, -90f + sec * 14f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * d);
        paint.setColor(withAlpha(secondaryColor, 0.45f * env));
        c.drawPath(path, paint);

        // Main HUD hexagon (dark glass fill + chromatic neon border)
        buildPolygonPath(path, cx, cy, hexR, 6, -90f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(Math.round(212 * env), 8, 12, 22));
        c.drawPath(path, paint);

        // Horizontal HUD scan line clipped conceptually inside hex height
        float scanFrac = (sec * 0.9f) % 1f;
        float scanY = cy - hexR * 0.72f + scanFrac * hexR * 1.44f;
        paint.setShader(new LinearGradient(cx - hexR * 0.75f, scanY, cx + hexR * 0.75f, scanY,
                new int[]{Color.TRANSPARENT, withAlpha(secondaryColor, 0.45f * env), Color.TRANSPARENT},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rect.set(cx - hexR * 0.75f, scanY - 1.5f * d, cx + hexR * 0.75f, scanY + 1.5f * d);
        c.drawRect(rect, paint);
        paint.setShader(null);

        // Multi-layer neon hex border
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f * d);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawPath(path, paint);

        paint.setStrokeWidth(3.2f * d);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{primaryColor, secondaryColor, accentColor, primaryColor}, null));
        c.drawPath(path, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy, d, p, env, 36f, 11.5f, true);
    }

    private void drawWiredAuroraCurtain(Canvas c, int w, int h, float cx, float portY,
                                        float d, float p, float sec, float env, float envIn) {
        float curtainH = h * 0.54f * envIn;

        // Deep ambient glow from bottom
        drawSoftGlow(c, cx, h + 16f * d, curtainH * 1.35f, primaryColor, 0.58f * env);
        drawSoftGlow(c, cx - w * 0.24f, h, curtainH * 0.95f, secondaryColor, 0.36f * env);
        drawSoftGlow(c, cx + w * 0.24f, h, curtainH * 0.95f, accentColor, 0.36f * env);

        // 5 billowing 3D-like silk aurora ribbons rising from USB-C
        for (int r = 0; r < 5; r++) {
            float sway = (float) Math.sin(sec * (1.5f + r * 0.32f) + r * 1.3f) * (58f * d);
            float rHeight = curtainH * (0.68f + (r % 3) * 0.16f);
            float baseSpread = (36f + r * 42f) * d;
            float topSpread = (90f + r * 52f) * d;

            path.reset();
            path.moveTo(cx - baseSpread, h + 10f * d);
            path.cubicTo(
                    cx - baseSpread + sway * 0.6f, h - rHeight * 0.45f,
                    cx - topSpread - sway * 0.5f, h - rHeight * 0.78f,
                    cx + sway * 0.8f, h - rHeight);
            path.cubicTo(
                    cx + topSpread + sway * 0.4f, h - rHeight * 0.72f,
                    cx + baseSpread - sway * 0.5f, h - rHeight * 0.38f,
                    cx + baseSpread, h + 10f * d);
            path.close();

            int col = (r % 3 == 0) ? primaryColor : (r % 3 == 1 ? secondaryColor : accentColor);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx, h, cx, h - rHeight,
                    new int[]{withAlpha(col, 0.44f * env), withAlpha(col, 0.22f * env), Color.TRANSPARENT},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);

            // Luminous silk edge
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f * d);
            paint.setShader(new LinearGradient(cx, h, cx, h - rHeight,
                    withAlpha(hotColor, 0.48f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            paint.setShader(null);
        }

        // 50 rising stardust motes
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 50; i++) {
            float t = (sec * (0.35f + pSpeed[i] * 0.35f) + pPhase[i]) % 1f;
            float px = cx + pSpread[i] * w * 0.46f + (float) Math.sin(sec * 2f + i) * 14f * d;
            float py = h - t * curtainH * 1.15f;
            float twinkle = 0.5f + 0.5f * (float) Math.sin(sec * 7f + i * 2.1f);
            paint.setColor(withAlpha(i % 2 == 0 ? Color.WHITE : hotColor, (float) Math.sin(t * Math.PI) * twinkle * 0.85f * env));
            c.drawCircle(px, py, pSize[i] * 0.58f * d, paint);
        }

        drawPortAnchor(c, cx, portY, d, sec, env);
        drawCenterReadout(c, cx, h - curtainH * 0.50f, d, p, env, 44f, 13f, true);
    }

    private void drawWiredPlasmaArcs(Canvas c, int w, int h, float cx, float coreY, float portY,
                                     float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.24f);
        float coreR = (84f + (float) Math.sin(sec * 9f) * 4f) * d * scale;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Multi-branch high-voltage plasma bolts rising from USB-C to core
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setShader(null);
        for (int b = 0; b < 5; b++) {
            path.reset();
            path.moveTo(cx, portY);
            int segs = 12;
            float spreadMul = (b == 0) ? 14f : (24f + b * 6f);
            for (int s = 1; s <= segs; s++) {
                float frac = s / (float) segs;
                float envMid = (float) Math.sin(frac * Math.PI);
                float j1 = (float) Math.sin(sec * 26f + s * 3.9f + b * 2.7f);
                float j2 = (float) Math.cos(sec * 17f - s * 2.3f + b * 4.1f);
                float x = cx + (j1 * 0.7f + j2 * 0.3f) * spreadMul * d * envMid;
                float y = portY - frac * (portY - (coreY + coreR * 0.7f));
                path.lineTo(x, y);
            }
            // Wide plasma bloom
            paint.setStrokeWidth((b == 0 ? 11f : 6f) * d);
            paint.setColor(withAlpha(b % 2 == 0 ? primaryColor : secondaryColor, (b == 0 ? 0.36f : 0.22f) * env));
            c.drawPath(path, paint);
            // Crisp electric core
            paint.setStrokeWidth((b == 0 ? 3.0f : 1.5f) * d);
            paint.setColor(withAlpha(b == 0 ? Color.WHITE : hotColor, (b == 0 ? 0.96f : 0.75f) * env));
            c.drawPath(path, paint);
        }

        // High-voltage rising embers
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 44; i++) {
            float t = (sec * (0.85f + pSpeed[i] * 0.7f) + pPhase[i]) % 1f;
            float py = portY - t * (portY - coreY + 70f * d);
            float px = cx + pSpread[i] * (68f * (0.3f + t * 0.7f)) * d;
            float alpha = (float) Math.sin(t * Math.PI) * 0.9f * env;
            paint.setColor(withAlpha(i % 3 == 0 ? Color.WHITE : primaryColor, alpha));
            c.drawCircle(px, py, pSize[i] * 0.6f * d, paint);
        }

        // Pulsing plasma orb core
        drawBloomCircle(c, cx, coreY, coreR * 1.75f, primaryColor, 0.72f * env);
        drawFrostedGlassDisc(c, cx, coreY, coreR * 0.92f, d, env, 0.75f);
        drawBloomSweepRing(c, cx, coreY, coreR, 5f * d, sec * 300f, env, primaryColor, hotColor);

        drawCenterReadout(c, cx, coreY, d, p, env, 38f, 12f, true);
    }

    private void drawWiredPixelCapsule(Canvas c, int w, int h, float cx, float portY,
                                       float d, float p, float sec, float env) {
        float bounce = easeOutBack(p / 0.26f);
        float cardW = Math.min(w * 0.84f, 320f * d);
        float cardH = 88f * d;
        float cardY = portY - 36f * d - bounce * 88f * d;

        drawSoftGlow(c, cx, portY, 110f * d, primaryColor, 0.35f * env);
        drawSoftGlow(c, cx, cardY, cardW * 0.62f, primaryColor, 0.28f * env);

        // Material Expressive dark capsule
        rect.set(cx - cardW * 0.5f, cardY - cardH * 0.5f, cx + cardW * 0.5f, cardY + cardH * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.argb(Math.round(240 * env), 20, 24, 34));
        c.drawRoundRect(rect, 32f * d, 32f * d, paint);

        // Animated progress fill bar with luminous leading edge
        float innerPad = 6f * d;
        float maxFillW = cardW - innerPad * 2f;
        float fillFrac = Math.max(0.14f, (level / 100f) * easeOutCubic(p / 0.42f));
        float fillW = maxFillW * fillFrac;
        rect2.set(rect.left + innerPad, rect.top + innerPad,
                rect.left + innerPad + fillW, rect.bottom - innerPad);

        paint.setShader(new LinearGradient(rect2.left, cardY, rect2.right, cardY,
                withAlpha(primaryColor, 0.22f * env),
                withAlpha(secondaryColor, 0.48f * env),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect2, 26f * d, 26f * d, paint);
        paint.setShader(null);

        // Subtle crisp capsule border
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * d);
        paint.setColor(Color.argb(Math.round(55 * env), 255, 255, 255));
        c.drawRoundRect(rect, 32f * d, 32f * d, paint);

        // Left glowing bolt badge
        float badgeX = rect.left + 44f * d;
        drawSoftGlow(c, badgeX, cardY, 34f * d, primaryColor, 0.50f * env);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawCircle(badgeX, cardY, 22f * d, paint);
        drawVectorBolt(c, badgeX, cardY, 22f * d * easeOutBack(p / 0.28f), env, false);

        // Right clean Material typography
        float textX = badgeX + 34f * d;
        int shown = displayLevel(p);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(28f * d);
        textPaint.setAlpha(Math.round(255 * env));
        c.drawText(shown + "%", textX, showWatts ? cardY - 2f * d : cardY + 10f * d, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setTextSize(12f * d);
            subTextPaint.setAlpha(Math.round(210 * env));
            c.drawText(powerLabel, textX, cardY + 20f * d, subTextPaint);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawWiredLiquidGlass(Canvas c, int w, int h, float cx, float portY,
                                      float d, float p, float sec, float env) {
        float rise = easeOutBack(p / 0.28f);
        float floatBob = (float) Math.sin(sec * 2.8f) * 5f * d;
        float gy = portY - 40f * d - rise * (h * 0.30f) + floatBob;
        float r = 98f * d;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Stretching translucent glass wake from port during rise
        float wakeAlpha = (1f - smoothstep(0.18f, 0.55f, p)) * 0.55f * env;
        if (wakeAlpha > 0.01f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx, portY, cx, gy + r * 0.6f,
                    withAlpha(secondaryColor, wakeAlpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            path.reset();
            path.moveTo(cx - 26f * d, portY);
            path.quadTo(cx - 4f * d, (portY + gy + r) * 0.5f, cx - 22f * d, gy + r * 0.65f);
            path.lineTo(cx + 22f * d, gy + r * 0.65f);
            path.quadTo(cx + 4f * d, (portY + gy + r) * 0.5f, cx + 26f * d, portY);
            path.close();
            c.drawPath(path, paint);
            paint.setShader(null);
        }

        // Floating micro-droplets around the glass orb
        for (int i = 0; i < 20; i++) {
            float t = (sec * (0.4f + pSpeed[i] * 0.3f) + pPhase[i]) % 1f;
            float dy = portY - t * (portY - gy + r * 1.1f);
            float dx = cx + pSpread[i] * (r * 1.15f);
            float dr = (2f + pSize[i] * 1.1f) * d;
            float da = (float) Math.sin(t * Math.PI) * 0.65f * env;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f * d);
            paint.setColor(withAlpha(Color.WHITE, da));
            c.drawCircle(dx, dy, dr, paint);
        }

        drawLiquidGlassOrb(c, cx, gy, r, d, p, sec, env);
    }

    private void drawWiredWarpDrive(Canvas c, int w, int h, float cx, float cy, float portY,
                                    float d, float p, float sec, float env) {
        drawPortAnchor(c, cx, portY, d, sec, env);
        drawSoftGlow(c, cx, cy, 175f * d, primaryColor, 0.36f * env);

        // 56 hyperspace vertical light-streaks accelerating upward
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (1.25f + pSpeed[i] * 1.1f) + pPhase[i]) % 1f;
            float easeT = t * t; // accelerating warp speed
            float sx = cx + pSpread[i] * (w * 0.48f);
            float sy = h - easeT * (h + 90f * d);
            float len = (24f + pDepth[i] * 78f) * d * (0.4f + t * 0.9f);
            float alpha = (float) Math.sin(t * Math.PI) * (0.45f + pDepth[i] * 0.55f) * env;
            int col = (i % 4 == 0) ? Color.WHITE : (i % 2 == 0 ? primaryColor : secondaryColor);

            paint.setStrokeWidth((1.0f + pDepth[i] * 2.0f) * d);
            paint.setShader(new LinearGradient(sx, sy, sx, sy + len,
                    withAlpha(col, alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawLine(sx, sy, sx, sy + len, paint);
        }
        paint.setShader(null);

        // Sleek horizontal warp progress bar beneath readout
        float barW = 160f * d * easeOutBack(p / 0.25f);
        float barY = cy + 62f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4f * d);
        paint.setColor(withAlpha(primaryColor, 0.25f * env));
        c.drawLine(cx - barW * 0.5f, barY, cx + barW * 0.5f, barY, paint);

        float fillW = barW * (level / 100f) * easeOutCubic(p / 0.40f);
        paint.setShader(new LinearGradient(cx - barW * 0.5f, barY, cx - barW * 0.5f + fillW, barY,
                withAlpha(primaryColor, env), withAlpha(hotColor, env), Shader.TileMode.CLAMP));
        c.drawLine(cx - barW * 0.5f, barY, cx - barW * 0.5f + fillW, barY, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy - 8f * d, d, p, env, 44f, 12.5f, true);
    }

    private void drawWiredSonarPulse(Canvas c, int w, int h, float cx, float portY,
                                     float d, float p, float sec, float env) {
        drawPortAnchor(c, cx, portY, d, sec, env);

        float maxRad = Math.max(w * 0.62f, 290f * d);
        // 5 concentric bloom sonar wavefronts radiating upward from USB-C
        for (int k = 0; k < 5; k++) {
            float rp = (sec * 0.68f + k * 0.20f) % 1f;
            float rad = 28f * d + easeOutCubic(rp) * maxRad;
            float alpha = (1f - rp) * env;
            int col = (k % 2 == 0) ? primaryColor : secondaryColor;

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            // Soft outer bloom arc
            paint.setStrokeWidth((12f * (1f - rp) + 2f) * d);
            paint.setColor(withAlpha(col, alpha * 0.22f));
            c.drawCircle(cx, portY, rad, paint);
            // Crisp leading wavefront
            paint.setStrokeWidth((3.2f * (1f - rp) + 1.0f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), alpha * 0.90f));
            c.drawCircle(cx, portY, rad, paint);
        }

        // Rising harmonic particles along the sonar cone
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 32; i++) {
            float t = (sec * (0.55f + pSpeed[i] * 0.35f) + pPhase[i]) % 1f;
            double ang = Math.toRadians(-90f + pSpread[i] * 58f);
            float dist = (35f + t * 260f) * d;
            float px = cx + (float) Math.cos(ang) * dist;
            float py = portY + (float) Math.sin(ang) * dist;
            paint.setColor(withAlpha(i % 2 == 0 ? hotColor : secondaryColor, (float) Math.sin(t * Math.PI) * 0.8f * env));
            c.drawCircle(px, py, pSize[i] * 0.6f * d, paint);
        }

        drawCenterReadout(c, cx, portY - 195f * d, d, p, env, 42f, 12.5f, true);
    }

    // =========================================================================
    // 10 WIRELESS ANIMATIONS — RADIATING FROM CENTER WIRELESS COIL
    // =========================================================================

    private void drawWirelessAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                       float p, float sec, float env, float envIn) {
        switch (style) {
            case Settings.PAIR_MAGSAFE:
                drawWirelessMagSafe(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_HYPEROS:
                drawWirelessHyperOsVortex(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_COLOROS:
                drawWirelessColorOsOrb(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_NEON_CYBER:
                drawWirelessNeonRadar(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_AURORA:
                drawWirelessAuroraHalo(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_PLASMA:
                drawWirelessPlasmaVortex(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_PIXEL:
                drawWirelessPixelRing(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_LIQUID_GLASS:
                drawWirelessLiquidGlass(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_WARP:
                drawWirelessWarpTunnel(c, w, h, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_SONAR:
            default:
                drawWirelessSonarCoil(c, cx, cy, d, p, sec, env);
                break;
        }
    }

    private void drawWirelessMagSafe(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.26f);
        float rad = 112f * d * scale;

        // Magnetic snap-in shockwave on entry
        if (p < 0.45f) {
            float sp = easeOutCubic(p / 0.45f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((5f * (1f - sp) + 1f) * d);
            paint.setColor(withAlpha(hotColor, (1f - sp) * 0.85f * env));
            c.drawCircle(cx, cy, rad * (0.95f + sp * 0.72f), paint);
        }

        // Deep lush MagSafe ambient halo
        drawSoftGlow(c, cx, cy, rad * 1.75f, primaryColor, 0.52f * env);

        // Frosted dark glass inner disc
        drawFrostedGlassDisc(c, cx, cy, rad * 0.96f, d, env, 0.90f);

        // Recessed track ring
        float arcR = rad - 13f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(11f * d);
        paint.setColor(withAlpha(primaryColor, 0.18f * env));
        c.drawCircle(cx, cy, arcR, paint);

        // Animated glowing progress arc
        float sweep = Math.max(20f, 360f * (level / 100f) * easeOutCubic(p / 0.46f));
        rect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
        paint.setStrokeCap(Paint.Cap.ROUND);

        // Bloom underlay arc
        paint.setStrokeWidth(22f * d);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawArc(rect, -90f, sweep, false, paint);

        // Crisp gradient arc
        paint.setStrokeWidth(11f * d);
        c.save();
        c.rotate(-90f, cx, cy);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{withAlpha(primaryColor, env), withAlpha(secondaryColor, env), withAlpha(hotColor, env)},
                new float[]{0f, 0.65f, 1f}));
        c.drawArc(rect, 0f, sweep, false, paint);
        paint.setShader(null);
        c.restore();

        // Bright leading tip flare on the progress arc
        double tipRad = Math.toRadians(-90f + sweep);
        float tipX = cx + (float) Math.cos(tipRad) * arcR;
        float tipY = cy + (float) Math.sin(tipRad) * arcR;
        drawBloomCircle(c, tipX, tipY, 16f * d, hotColor, 0.85f * env);

        // Subtle MagSafe alignment pill notch at the bottom of the outer halo
        float notchY = cy + rad + 18f * d;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(primaryColor, 0.55f * env));
        rect2.set(cx - 3.5f * d, notchY - 10f * d, cx + 3.5f * d, notchY + 10f * d);
        c.drawRoundRect(rect2, 3.5f * d, 3.5f * d, paint);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessHyperOsVortex(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.26f);
        float r1 = 102f * d * scale;
        float r2 = 128f * d * scale;

        drawSoftGlow(c, cx, cy, r2 * 1.55f, primaryColor, 0.48f * env);

        // 56 spiraling orbital particles accelerating inward around the wireless coil
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (0.45f + pSpeed[i] * 0.45f) + pPhase[i]) % 1f;
            float orbitR = (178f - t * 88f) * d * scale;
            float angDeg = pAngle[i] + sec * (110f + (1f - t) * 140f) + t * 180f;
            double a1 = Math.toRadians(angDeg);
            double a2 = Math.toRadians(angDeg - 14f);
            float px = cx + (float) Math.cos(a1) * orbitR;
            float py = cy + (float) Math.sin(a1) * orbitR;
            float tx = cx + (float) Math.cos(a2) * (orbitR + 6f * d);
            float ty = cy + (float) Math.sin(a2) * (orbitR + 6f * d);
            float alpha = (float) Math.sin(t * Math.PI) * 0.90f * env;
            int col = (i % 3 == 0) ? hotColor : (i % 2 == 0 ? primaryColor : secondaryColor);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(pSize[i] * 0.55f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(col, alpha * 0.65f));
            c.drawLine(tx, ty, px, py, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(col, alpha));
            c.drawCircle(px, py, pSize[i] * 0.65f * d, paint);
        }

        drawFrostedGlassDisc(c, cx, cy, r1 * 0.90f, d, env, 0.85f);
        drawBloomSweepRing(c, cx, cy, r1, 6.5f * d, sec * 270f, env, primaryColor, secondaryColor);
        drawBloomSweepRing(c, cx, cy, r2, 3.5f * d, -sec * 185f + 90f, env * 0.85f, secondaryColor, accentColor);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessColorOsOrb(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.26f);
        float breathe = 1f + 0.035f * (float) Math.sin(sec * 4.5f);
        float r = 104f * d * scale * breathe;

        // Expanding glossy surface ripples
        for (int k = 0; k < 4; k++) {
            float rp = (sec * 0.72f + k * 0.25f) % 1f;
            float rr = r * (0.92f + easeOutCubic(rp) * 0.82f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((4f * (1f - rp) + 0.8f) * d);
            paint.setColor(withAlpha(k % 2 == 0 ? hotColor : secondaryColor, (1f - rp) * 0.55f * env));
            c.drawCircle(cx, cy, rr, paint);
        }

        // Rich multi-layer orb bloom
        drawSoftGlow(c, cx, cy, r * 1.70f, primaryColor, 0.56f * env);

        // Glossy liquid orb body
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - r * 0.25f, cy - r * 0.25f, r * 1.3f,
                new int[]{
                        withAlpha(hotColor, 0.85f * env),
                        withAlpha(primaryColor, 0.88f * env),
                        withAlpha(secondaryColor, 0.92f * env),
                        Color.argb(Math.round(215 * env), 12, 18, 32)
                },
                new float[]{0f, 0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        // Shimmering rotating liquid caustics inside orb
        c.save();
        path.reset();
        path.addCircle(cx, cy, r, Path.Direction.CW);
        c.clipPath(path);
        for (int i = 0; i < 3; i++) {
            c.save();
            c.rotate(sec * (38f + i * 22f) * (i % 2 == 0 ? 1 : -1), cx, cy);
            paint.setShader(new RadialGradient(
                    cx + r * 0.28f, cy - r * 0.18f, r * 0.85f,
                    withAlpha(Color.WHITE, 0.26f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            rect.set(cx - r * 0.8f, cy - r * 0.5f, cx + r * 1.1f, cy + r * 0.6f);
            c.drawOval(rect, paint);
            c.restore();
        }
        c.restore();
        paint.setShader(null);

        // Curved glossy specular crescent top-left
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4.5f * d);
        paint.setColor(Color.argb(Math.round(165 * env), 255, 255, 255));
        rect.set(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f);
        c.drawArc(rect, 205f, 58f, false, paint);

        // Orbiting micro-droplets
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 32; i++) {
            double ang = Math.toRadians(pAngle[i] + sec * (40f + pSpeed[i] * 35f));
            float dist = r * (1.12f + pDepth[i] * 0.35f) + (float) Math.sin(sec * 3f + i) * 6f * d;
            float dx = cx + (float) Math.cos(ang) * dist;
            float dy = cy + (float) Math.sin(ang) * dist;
            paint.setColor(withAlpha(Color.WHITE, (0.35f + 0.45f * pDepth[i]) * env));
            c.drawCircle(dx, dy, pSize[i] * 0.62f * d, paint);
        }

        drawCenterReadout(c, cx, cy, d, p, env, 40f, 11.5f, true);
    }

    private void drawWirelessNeonRadar(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.24f);
        float rad = 118f * d * scale;

        drawSoftGlow(c, cx, cy, rad * 1.55f, primaryColor, 0.40f * env);
        drawFrostedGlassDisc(c, cx, cy, rad * 0.78f, d, env, 0.70f);

        // Sweeping radar cone
        c.save();
        c.rotate(sec * 145f, cx, cy);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, withAlpha(primaryColor, 0.28f * env), withAlpha(hotColor, 0.52f * env)},
                new float[]{0f, 0.74f, 0.96f, 1f}));
        c.drawCircle(cx, cy, rad, paint);
        paint.setShader(null);
        c.restore();

        // 36 outer HUD compass ticks
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        for (int i = 0; i < 36; i++) {
            double a = Math.toRadians(i * 10f - sec * 18f);
            boolean major = (i % 3 == 0);
            float rIn = rad + (major ? 4f : 7f) * d;
            float rOut = rad + (major ? 14f : 11f) * d;
            paint.setStrokeWidth((major ? 2.2f : 1.1f) * d);
            paint.setColor(withAlpha(major ? hotColor : secondaryColor, (major ? 0.85f : 0.45f) * env));
            c.drawLine(cx + (float) Math.cos(a) * rIn, cy + (float) Math.sin(a) * rIn,
                    cx + (float) Math.cos(a) * rOut, cy + (float) Math.sin(a) * rOut, paint);
        }

        // 3 counter-rotating segmented cyber rings
        for (int ring = 0; ring < 3; ring++) {
            float rr = rad - ring * 14f * d;
            float rot = (ring % 2 == 0 ? 1 : -1) * sec * (75f + ring * 45f);
            int col = (ring == 0) ? primaryColor : (ring == 1 ? secondaryColor : accentColor);
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr);

            // Bloom stroke
            paint.setStrokeWidth((8f - ring * 1.5f) * d);
            paint.setColor(withAlpha(col, 0.22f * env));
            for (int seg = 0; seg < 4; seg++) {
                c.drawArc(rect, rot + seg * 90f, 54f, false, paint);
            }
            // Crisp neon stroke
            paint.setStrokeWidth((3.2f - ring * 0.6f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.25f), (0.95f - ring * 0.15f) * env));
            for (int seg = 0; seg < 4; seg++) {
                c.drawArc(rect, rot + seg * 90f, 54f, false, paint);
            }
        }

        drawCenterReadout(c, cx, cy, d, p, env, 36f, 11f, true);
    }

    private void drawWirelessAuroraHalo(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.28f);
        float baseR = 104f * d * scale;

        drawSoftGlow(c, cx, cy, baseR * 1.90f, primaryColor, 0.48f * env);

        // 4 undulating circular silk aurora ribbons
        for (int layer = 0; layer < 4; layer++) {
            int col = (layer == 0) ? primaryColor : (layer == 1 ? secondaryColor : (layer == 2 ? accentColor : hotColor));
            float phase = layer * 1.5f;
            float rotSpd = (layer % 2 == 0 ? 1f : -1f) * (1.2f + layer * 0.35f);

            path.reset();
            int pts = 64;
            for (int i = 0; i <= pts; i++) {
                float frac = i / (float) pts;
                double ang = frac * Math.PI * 2.0;
                float wobble = (float) Math.sin(ang * 3.0 + sec * rotSpd + phase) * 14f * d
                        + (float) Math.cos(ang * 5.0 - sec * 1.8f + phase) * 7f * d;
                float rr = baseR + (layer - 1.5f) * 10f * d + wobble;
                float px = cx + (float) Math.cos(ang) * rr;
                float py = cy + (float) Math.sin(ang) * rr;
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            // Wide silk veil
            paint.setStrokeWidth((20f - layer * 2.5f) * d);
            paint.setColor(withAlpha(col, 0.22f * env));
            c.drawPath(path, paint);
            // Luminous thread
            paint.setStrokeWidth(2.4f * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), 0.80f * env));
            c.drawPath(path, paint);
        }

        // Cosmic stardust orbiting around the aurora
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 48; i++) {
            double ang = Math.toRadians(pAngle[i] + sec * (18f + pSpeed[i] * 22f));
            float dist = baseR * (0.95f + pDepth[i] * 0.65f);
            float twinkle = 0.45f + 0.55f * (float) Math.sin(sec * 6f + i * 1.9f);
            paint.setColor(withAlpha(i % 2 == 0 ? Color.WHITE : hotColor, twinkle * 0.85f * env));
            c.drawCircle(cx + (float) Math.cos(ang) * dist, cy + (float) Math.sin(ang) * dist,
                    pSize[i] * 0.58f * d, paint);
        }

        drawFrostedGlassDisc(c, cx, cy, baseR * 0.86f, d, env, 0.72f);
        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessPlasmaVortex(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.25f);
        float coreR = 92f * d * scale;

        drawBloomCircle(c, cx, cy, coreR * 1.85f, primaryColor, 0.62f * env);

        // 4-arm rotating plasma vortex with layered bloom + white-hot core
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(null);
        for (int arm = 0; arm < 4; arm++) {
            path.reset();
            for (int s = 0; s <= 24; s++) {
                float frac = s / 24f;
                float jitter = (float) Math.sin(sec * 24f + s * 2.1f + arm * 3f) * (5f * d * frac);
                double ang = Math.toRadians(arm * 90f + sec * 240f + frac * 165f);
                float rr = (48f + frac * 112f) * d * scale + jitter;
                float px = cx + (float) Math.cos(ang) * rr;
                float py = cy + (float) Math.sin(ang) * rr;
                if (s == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            int col = (arm % 2 == 0) ? primaryColor : secondaryColor;
            paint.setStrokeWidth(11f * d);
            paint.setColor(withAlpha(col, 0.26f * env));
            c.drawPath(path, paint);

            paint.setStrokeWidth(3.2f * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.55f), 0.92f * env));
            c.drawPath(path, paint);
        }

        // Swirling plasma sparks
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 48; i++) {
            float t = (sec * (0.65f + pSpeed[i] * 0.6f) + pPhase[i]) % 1f;
            double ang = Math.toRadians(pAngle[i] + sec * 210f + t * 140f);
            float dist = (76f + t * 98f) * d * scale;
            paint.setColor(withAlpha(i % 3 == 0 ? Color.WHITE : primaryColor, (1f - t) * 0.90f * env));
            c.drawCircle(cx + (float) Math.cos(ang) * dist, cy + (float) Math.sin(ang) * dist,
                    pSize[i] * 0.62f * d, paint);
        }

        drawFrostedGlassDisc(c, cx, cy, coreR * 0.92f, d, env, 0.78f);
        drawBloomSweepRing(c, cx, cy, coreR, 4.5f * d, -sec * 280f, env, secondaryColor, hotColor);
        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessPixelRing(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.26f);
        float rad = 102f * d * scale;

        drawSoftGlow(c, cx, cy, rad * 1.55f, primaryColor, 0.36f * env);
        drawFrostedGlassDisc(c, cx, cy, rad, d, env, 0.65f);

        // Clean Material Expressive track & animated progress ring
        float arcR = rad - 9f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(7.5f * d);
        paint.setColor(withAlpha(primaryColor, 0.18f * env));
        c.drawCircle(cx, cy, arcR, paint);

        float sweep = Math.max(16f, 360f * (level / 100f) * easeOutCubic(p / 0.45f));
        rect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(new LinearGradient(cx, cy - arcR, cx, cy + arcR,
                withAlpha(hotColor, env), withAlpha(primaryColor, env), Shader.TileMode.CLAMP));
        c.drawArc(rect, -90f, sweep, false, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessLiquidGlass(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.28f);
        float r = 108f * d * scale;

        // Subtle refractive ripple rings expanding from glass lens
        for (int k = 0; k < 3; k++) {
            float rp = (sec * 0.58f + k * 0.33f) % 1f;
            float rr = r * (0.98f + easeOutCubic(rp) * 0.65f);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth(1.8f * d);
            paint.setColor(Color.argb(Math.round((1f - rp) * 110 * env), 255, 255, 255));
            c.drawCircle(cx, cy, rr, paint);
        }

        drawLiquidGlassOrb(c, cx, cy, r, d, p, sec, env);
    }

    private void drawLiquidGlassOrb(Canvas c, float cx, float cy, float r, float d, float p, float sec, float env) {
        // Chromatic dispersion ambient halo (subtle primary + secondary offset)
        drawSoftGlow(c, cx - 8f * d, cy - 6f * d, r * 1.55f, primaryColor, 0.38f * env);
        drawSoftGlow(c, cx + 8f * d, cy + 6f * d, r * 1.55f, secondaryColor, 0.34f * env);

        // Translucent refractive glass body
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{
                        Color.argb(Math.round(115 * env), 255, 255, 255),
                        Color.argb(Math.round(48 * env), 210, 230, 255),
                        Color.argb(Math.round(78 * env), 16, 24, 42)
                },
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        // Inner caustic light sheen slowly rotating
        double ca = sec * 1.1;
        float caX = cx + (float) Math.cos(ca) * r * 0.25f;
        float caY = cy + (float) Math.sin(ca) * r * 0.25f;
        paint.setShader(new RadialGradient(caX, caY, r * 0.95f,
                withAlpha(hotColor, 0.30f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 0.98f, paint);

        // Specular chromatic glass rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.6f * d);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.argb(Math.round(230 * env), 255, 255, 255),
                        withAlpha(secondaryColor, 0.85f * env),
                        Color.argb(Math.round(140 * env), 255, 255, 255),
                        withAlpha(accentColor, 0.85f * env),
                        Color.argb(Math.round(230 * env), 255, 255, 255)
                }, null));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);

        // Crisp top-left glossy specular crescent
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4.2f * d);
        paint.setColor(Color.argb(Math.round(195 * env), 255, 255, 255));
        rect.set(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f);
        c.drawArc(rect, 202f, 54f, false, paint);

        // Subtle bottom-right bounce light crescent
        paint.setStrokeWidth(2.4f * d);
        paint.setColor(withAlpha(secondaryColor, 0.72f * env));
        c.drawArc(rect, 25f, 45f, false, paint);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessWarpTunnel(Canvas c, int w, int h, float cx, float cy,
                                        float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.25f);
        float coreR = 92f * d * scale;
        float maxDist = Math.max(w, h) * 0.56f;

        drawSoftGlow(c, cx, cy, coreR * 1.90f, primaryColor, 0.45f * env);

        // 56 3D perspective starfield streaks converging into the wireless coil
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (0.95f + pSpeed[i] * 0.85f) + pPhase[i]) % 1f;
            float inv = 1f - t;
            double ang = Math.toRadians(pAngle[i]);
            float rOuter = coreR * 0.9f + inv * inv * maxDist;
            float trailLen = (26f + inv * 78f) * d;
            float rInner = Math.max(coreR * 0.85f, rOuter - trailLen);

            float x1 = cx + (float) Math.cos(ang) * rOuter;
            float y1 = cy + (float) Math.sin(ang) * rOuter;
            float x2 = cx + (float) Math.cos(ang) * rInner;
            float y2 = cy + (float) Math.sin(ang) * rInner;

            float alpha = (float) Math.sin(t * Math.PI) * 0.92f * env;
            int col = (i % 4 == 0) ? Color.WHITE : (i % 2 == 0 ? primaryColor : secondaryColor);
            paint.setStrokeWidth((1.1f + (1f - inv) * 2.2f) * d);
            paint.setShader(new LinearGradient(x1, y1, x2, y2,
                    Color.TRANSPARENT, withAlpha(col, alpha), Shader.TileMode.CLAMP));
            c.drawLine(x1, y1, x2, y2, paint);
        }
        paint.setShader(null);

        // Event horizon glowing ring
        drawFrostedGlassDisc(c, cx, cy, coreR * 0.92f, d, env, 0.82f);
        drawBloomSweepRing(c, cx, cy, coreR, 5f * d, sec * 220f, env, primaryColor, hotColor);

        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private void drawWirelessSonarCoil(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = easeOutBack(p / 0.25f);
        float coreR = 88f * d * scale;

        drawSoftGlow(c, cx, cy, coreR * 1.85f, primaryColor, 0.44f * env);

        // 5 concentric magnetic sonar wavefronts radiating from center coil
        for (int k = 0; k < 5; k++) {
            float rp = (sec * 0.65f + k * 0.20f) % 1f;
            float rad = coreR * 0.88f + easeOutCubic(rp) * 155f * d;
            float alpha = (1f - rp) * env;
            int col = (k % 2 == 0) ? primaryColor : secondaryColor;

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((10f * (1f - rp) + 2f) * d);
            paint.setColor(withAlpha(col, alpha * 0.22f));
            c.drawCircle(cx, cy, rad, paint);

            paint.setStrokeWidth((3.0f * (1f - rp) + 0.9f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), alpha * 0.92f));
            c.drawCircle(cx, cy, rad, paint);
        }

        // Orbiting harmonic pulse dots
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 24; i++) {
            double ang = Math.toRadians(i * 15f + sec * 32f);
            float dist = coreR * 1.15f + (float) Math.sin(sec * 4f + i * 0.8f) * 8f * d;
            paint.setColor(withAlpha(i % 2 == 0 ? hotColor : secondaryColor, 0.72f * env));
            c.drawCircle(cx + (float) Math.cos(ang) * dist, cy + (float) Math.sin(ang) * dist, 2.2f * d, paint);
        }

        drawFrostedGlassDisc(c, cx, cy, coreR * 0.94f, d, env, 0.80f);
        drawBloomSweepRing(c, cx, cy, coreR, 4.2f * d, sec * 135f, env * 0.85f, primaryColor, secondaryColor);
        drawCenterReadout(c, cx, cy, d, p, env, 38f, 11.5f, true);
    }

    private static void buildPolygonPath(Path out, float cx, float cy, float r, int sides, float startDeg) {
        out.reset();
        for (int i = 0; i < sides; i++) {
            double a = Math.toRadians(startDeg + i * (360f / sides));
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) out.moveTo(x, y);
            else out.lineTo(x, y);
        }
        out.close();
    }
}
