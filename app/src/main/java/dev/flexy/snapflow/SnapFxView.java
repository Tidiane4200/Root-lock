package dev.flexy.snapflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.View;

public final class SnapFxView extends View implements Choreographer.FrameCallback {
    private final int style;
    private final int durationMs;
    private final Runnable onFinish;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean running = false;
    private long startNs = 0L;
    private long lastFrameNs = 0L;
    private float elapsedMs = 0f;
    private float progress = 0f;

    // Critically / lightly damped physical spring for tactile OS motion
    private final Spring frameSpring = new Spring();

    public SnapFxView(Context context, int style, int durationMs, Runnable onFinish) {
        super(context);
        this.style = style;
        this.durationMs = Math.max(350, durationMs);
        this.onFinish = onFinish;
        setWillNotDraw(false);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.SQUARE);
        strokePaint.setStrokeJoin(Paint.Join.MITER);
    }

    public void start() {
        if (running) return;
        running = true;
        startNs = 0L;
        lastFrameNs = 0L;
        elapsedMs = 0f;
        progress = 0f;

        switch (style) {
            case Settings.STYLE_APPLE_GLOW:
                // Authentic iOS hairline shrink-and-bounce
                frameSpring.reset(0f, 5.2f, 1f, 260f, 18.5f);
                break;
            case Settings.STYLE_CINEMA_SHUTTER:
                // Crisp mechanical Leica reticle settle
                frameSpring.reset(0f, 3.8f, 1f, 320f, 26.0f);
                break;
            case Settings.STYLE_POLAROID_FLASH:
                // Calm editorial gallery frame settle (zero overshoot)
                frameSpring.reset(0f, 1.4f, 1f, 165f, 25.5f);
                break;
            case Settings.STYLE_NEON_PULSE:
                // Tight Nothing crop-mark snap
                frameSpring.reset(0f, 4.0f, 1f, 310f, 24.0f);
                break;
            case Settings.STYLE_LIQUID_RIPPLE:
            default:
                // Soft One UI silk perimeter breath
                frameSpring.reset(0f, 2.0f, 1f, 150f, 22.0f);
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

        elapsedMs = (frameTimeNanos - startNs) / 1_000_000f;
        progress = clamp01(elapsedMs / durationMs);

        if (style == Settings.STYLE_APPLE_GLOW && progress > 0.56f) {
            frameSpring.setTarget(0.35f, 120f, 20.0f);
        }

        frameSpring.step(dt);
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

        switch (style) {
            case Settings.STYLE_APPLE_GLOW:
                drawIosFlashBounce(canvas, w, h, elapsedMs, progress);
                break;
            case Settings.STYLE_CINEMA_SHUTTER:
                drawLeicaShutter(canvas, w, h, elapsedMs, progress);
                break;
            case Settings.STYLE_POLAROID_FLASH:
                drawEditorialFrame(canvas, w, h, progress);
                break;
            case Settings.STYLE_NEON_PULSE:
                drawNothingMinimal(canvas, w, h, progress);
                break;
            case Settings.STYLE_LIQUID_RIPPLE:
            default:
                drawOneUiSilk(canvas, w, h, progress);
                break;
        }
    }

    // =========================================================================
    // 0. iOS FLASH & REBOND — Authentic 110ms soft white flash + thin hairline bounce
    // =========================================================================
    private void drawIosFlashBounce(Canvas canvas, int w, int h, float ms, float p) {
        // 110ms soft white photographic camera flash
        if (ms <= 115f) {
            float flashIn = smootherstep(0f, 22f, ms);
            float flashOut = 1f - smootherstep(22f, 110f, ms);
            float flashAlpha = flashIn * flashOut * 0.80f;
            if (flashAlpha > 0.004f) {
                fillPaint.setColor(Color.argb(clamp255(Math.round(255f * flashAlpha)), 255, 255, 255));
                canvas.drawRect(0f, 0f, w, h, fillPaint);
            }
        }

        // Crisp thin hairline frame shrink-and-bounce
        float envIn = smootherstep(0.03f, 0.14f, p);
        float envOut = 1f - smootherstep(0.62f, 1.0f, p);
        float env = envIn * envOut;
        if (env <= 0.004f) return;

        float springVal = Math.max(0f, frameSpring.pos);
        float inset = dpF(11f) * springVal;
        float cornerR = Math.max(dpF(20f), dpF(40f) - inset * 0.45f);

        rect.set(inset, inset, w - inset, h - inset);

        // Subtle soft outer edge for legibility on bright wallpapers
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeWidth(dpF(3.5f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(38f * env)), 0, 0, 0));
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);

        // Razor-crisp white hairline frame
        strokePaint.setStrokeWidth(dpF(1.5f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(235f * env)), 255, 255, 255));
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);
    }

    // =========================================================================
    // 1. OBTURATEUR LEICA — 90ms rapid dark optical blink + silver center crosshair
    // =========================================================================
    private void drawLeicaShutter(Canvas canvas, int w, int h, float ms, float p) {
        // Ultra-clean 90ms rapid dark optical blink
        if (ms <= 95f) {
            float blinkIn = smootherstep(0f, 26f, ms);
            float blinkOut = 1f - smootherstep(26f, 90f, ms);
            float blinkAlpha = blinkIn * blinkOut * 0.80f;
            if (blinkAlpha > 0.004f) {
                fillPaint.setColor(Color.argb(clamp255(Math.round(255f * blinkAlpha)), 8, 9, 11));
                canvas.drawRect(0f, 0f, w, h, fillPaint);
            }
        }

        // Razor-thin silver viewfinder crosshair tick in the center
        float retIn = smootherstep(0.06f, 0.16f, p);
        float retOut = 1f - smootherstep(0.58f, 1.0f, p);
        float env = retIn * retOut;
        if (env <= 0.004f) return;

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float settle = 0.88f + 0.12f * clamp01(frameSpring.pos);
        float gap = dpF(8f) * settle;
        float arm = dpF(16f) * settle;

        strokePaint.setStrokeCap(Paint.Cap.SQUARE);
        // Subtle dark shadow pass for contrast over light content
        strokePaint.setStrokeWidth(dpF(2.2f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(64f * env)), 0, 0, 0));
        drawCrosshair(canvas, cx, cy, gap, arm);

        // Precision brushed silver reticle
        strokePaint.setStrokeWidth(dpF(1.0f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(230f * env)), 229, 231, 235));
        drawCrosshair(canvas, cx, cy, gap, arm);

        // Micro center pin-dot
        fillPaint.setColor(Color.argb(clamp255(Math.round(215f * env)), 229, 231, 235));
        canvas.drawCircle(cx, cy, dpF(1.25f), fillPaint);
    }

    private void drawCrosshair(Canvas canvas, float cx, float cy, float gap, float arm) {
        canvas.drawLine(cx - gap - arm, cy, cx - gap, cy, strokePaint);
        canvas.drawLine(cx + gap, cy, cx + gap + arm, cy, strokePaint);
        canvas.drawLine(cx, cy - gap - arm, cx, cy - gap, strokePaint);
        canvas.drawLine(cx, cy + gap, cx, cy + gap + arm, strokePaint);
    }

    // =========================================================================
    // 2. CADRE ÉDITORIAL — Subtle matte white gallery frame inset, calm settle & fade
    // =========================================================================
    private void drawEditorialFrame(Canvas canvas, int w, int h, float p) {
        float envIn = smootherstep(0f, 0.18f, p);
        float envOut = 1f - smootherstep(0.60f, 1.0f, p);
        float env = envIn * envOut;
        if (env <= 0.004f) return;

        float settle = clamp01(frameSpring.pos);
        float side = dpF(10f) + dpF(8f) * settle;
        float top = side;
        float bottom = side + dpF(18f) * settle;
        float frameStroke = dpF(6.5f);
        float cornerR = dpF(14f);

        rect.set(side, top, w - side, h - bottom);

        // Subtle gallery shadow hairline for clean separation
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        strokePaint.setStrokeWidth(frameStroke + dpF(2.0f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(32f * env)), 0, 0, 0));
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);

        // Matte editorial off-white gallery border (zero garish gold glow)
        strokePaint.setStrokeWidth(frameStroke);
        strokePaint.setColor(Color.argb(clamp255(Math.round(238f * env)), 247, 247, 245));
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);

        // Crisp 0.75dp inner passe-partout edge
        float inner = frameStroke * 0.5f;
        rect.inset(inner, inner);
        strokePaint.setStrokeWidth(dpF(0.75f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(90f * env)), 180, 180, 176));
        canvas.drawRoundRect(rect, Math.max(dpF(6f), cornerR - inner), Math.max(dpF(6f), cornerR - inner), strokePaint);
    }

    // =========================================================================
    // 3. NOTHING MINIMAL — Monochrome white corner crop-marks + dot-matrix pulse
    // =========================================================================
    private void drawNothingMinimal(Canvas canvas, int w, int h, float p) {
        float envIn = smootherstep(0f, 0.14f, p);
        float envOut = 1f - smootherstep(0.64f, 1.0f, p);
        float env = envIn * envOut;
        if (env <= 0.004f) return;

        float snap = clamp01(frameSpring.pos);
        float m = dpF(18f) + dpF(8f) * snap;
        float len = dpF(20f);

        strokePaint.setStrokeCap(Paint.Cap.SQUARE);
        strokePaint.setStrokeJoin(Paint.Join.MITER);

        // Soft contrast underlay so white marks stay legible on bright screens
        strokePaint.setStrokeWidth(dpF(3.2f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(55f * env)), 0, 0, 0));
        drawCornerCropMarks(canvas, w, h, m, len);

        // Monochrome crisp white corner crop-marks
        strokePaint.setStrokeWidth(dpF(1.6f));
        strokePaint.setColor(Color.argb(clamp255(Math.round(245f * env)), 255, 255, 255));
        drawCornerCropMarks(canvas, w, h, m, len);

        // Single clean dot-matrix indicator pulse (5 crisp monochrome dots)
        int dots = 5;
        float spacing = dpF(9f);
        float dotR = dpF(2.1f);
        float startX = w * 0.5f - ((dots - 1) * spacing) * 0.5f;
        float y = h - m - dpF(6f);

        // Wave travels once left-to-right across the 5 dots
        float wavePos = -0.6f + p * (dots + 1.2f);
        for (int i = 0; i < dots; i++) {
            float dist = Math.abs(i - wavePos);
            float pulse = Math.max(0f, 1f - dist * 0.72f);
            float dotAlpha = env * (0.34f + 0.66f * pulse);
            float r = dotR * (0.88f + 0.30f * pulse);
            float x = startX + i * spacing;

            fillPaint.setColor(Color.argb(clamp255(Math.round(50f * dotAlpha)), 0, 0, 0));
            canvas.drawCircle(x, y, r + dpF(0.8f), fillPaint);

            fillPaint.setColor(Color.argb(clamp255(Math.round(248f * dotAlpha)), 255, 255, 255));
            canvas.drawCircle(x, y, r, fillPaint);
        }
    }

    private void drawCornerCropMarks(Canvas canvas, int w, int h, float m, float len) {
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
    // 4. ONE UI SOIE — Ultra-discreet soft frosted white edge halo pulsing once
    // =========================================================================
    private void drawOneUiSilk(Canvas canvas, int w, int h, float p) {
        // Single calm silk pulse around the screen perimeter
        float envIn = smootherstep(0f, 0.24f, p);
        float envOut = 1f - smootherstep(0.42f, 1.0f, p);
        float env = envIn * envOut;
        if (env <= 0.004f) return;

        float cornerR = dpF(40f);
        float breath = 0.85f + 0.15f * clamp01(frameSpring.pos);

        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        // Restrained frosted white perimeter layers (zero neon, zero BlurMaskFilter)
        float[] widths = new float[] { dpF(18f) * breath, dpF(9f) * breath, dpF(3.5f), dpF(1.2f) };
        float[] alphas = new float[] { 0.06f, 0.12f, 0.24f, 0.56f };

        for (int i = 0; i < widths.length; i++) {
            float sw = Math.max(1f, widths[i]);
            float inset = sw * 0.38f;
            float r = Math.max(dpF(18f), cornerR - inset * 0.4f);
            rect.set(inset, inset, w - inset, h - inset);
            strokePaint.setStrokeWidth(sw);
            strokePaint.setColor(Color.argb(clamp255(Math.round(255f * env * alphas[i])), 255, 255, 255));
            canvas.drawRoundRect(rect, r, r, strokePaint);
        }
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
