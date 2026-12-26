package dev.flexy.snapflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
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

    private final int style;
    private final int durationMs;
    private final Runnable onFinish;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Matrix shaderMatrix = new Matrix();

    private SweepGradient appleShader;
    private int shaderW = 0;
    private int shaderH = 0;

    private boolean running = false;
    private long startNs = 0L;
    private float progress = 0f;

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
        progress = 0f;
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
        }
        float elapsedMs = (frameTimeNanos - startNs) / 1_000_000f;
        progress = Math.max(0f, Math.min(1f, elapsedMs / durationMs));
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
                drawAppleIntelligenceGlow(canvas, w, h, progress);
                break;
            case Settings.STYLE_CINEMA_SHUTTER:
                drawCinemaShutter(canvas, w, h, progress);
                break;
            case Settings.STYLE_POLAROID_FLASH:
                drawPolaroidFlash(canvas, w, h, progress);
                break;
            case Settings.STYLE_NEON_PULSE:
                drawNeonPulse(canvas, w, h, progress);
                break;
            case Settings.STYLE_LIQUID_RIPPLE:
            default:
                drawLiquidRipple(canvas, w, h, progress);
                break;
        }
    }

    private void drawAppleIntelligenceGlow(Canvas canvas, int w, int h, float p) {
        if (appleShader == null || shaderW != w || shaderH != h) {
            appleShader = new SweepGradient(w * 0.5f, h * 0.5f, APPLE_COLORS, null);
            shaderW = w;
            shaderH = h;
        }

        // Smooth fade-in (0..0.18), sustain & breathe (0.18..0.68), smooth fade-out (0.68..1.0)
        float env;
        if (p < 0.18f) {
            env = easeOutCubic(p / 0.18f);
        } else if (p > 0.68f) {
            env = 1f - easeInCubic((p - 0.68f) / 0.32f);
        } else {
            env = 1f;
        }
        if (env <= 0.005f) return;

        float angle = p * 420f;
        shaderMatrix.reset();
        shaderMatrix.postRotate(angle, w * 0.5f, h * 0.5f);
        appleShader.setLocalMatrix(shaderMatrix);

        float cornerR = dpF(40f);
        float breathe = 1f + 0.18f * (float) Math.sin(p * Math.PI * 2.5f);

        // Multi-layered soft volumetric glow hugging the rounded screen bezel
        strokePaint.setShader(appleShader);

        float[] widths = new float[] { dpF(34f) * breathe, dpF(20f) * breathe, dpF(11f) * breathe, dpF(4.5f) };
        float[] alphas = new float[] { 0.16f, 0.28f, 0.58f, 0.96f };

        for (int i = 0; i < widths.length; i++) {
            float sw = widths[i];
            float inset = sw * 0.35f;
            rect.set(inset, inset, w - inset, h - inset);
            strokePaint.setStrokeWidth(sw);
            strokePaint.setAlpha(clamp255(Math.round(255f * env * alphas[i])));
            canvas.drawRoundRect(rect, Math.max(dpF(18f), cornerR - inset * 0.4f),
                    Math.max(dpF(18f), cornerR - inset * 0.4f), strokePaint);
        }

        // Crisp specular white inner rim highlight
        strokePaint.setShader(null);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setStrokeWidth(dpF(1.6f));
        strokePaint.setAlpha(clamp255(Math.round(180f * env)));
        float innerInset = dpF(2.5f);
        rect.set(innerInset, innerInset, w - innerInset, h - innerInset);
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);
        strokePaint.setAlpha(255);
    }

    private void drawCinemaShutter(Canvas canvas, int w, int h, float p) {
        // Fast close (0..0.28), crisp white flash at 0.28, smooth reopen (0.28..1.0)
        float closeFrac;
        if (p < 0.28f) {
            closeFrac = easeOutCubic(p / 0.28f);
        } else {
            closeFrac = 1f - easeOutCubic((p - 0.28f) / 0.72f);
        }

        float barH = (h * 0.46f) * closeFrac;
        fillPaint.setShader(null);
        fillPaint.setColor(Color.argb(clamp255(Math.round(240f * closeFrac)), 6, 8, 12));
        canvas.drawRect(0f, 0f, w, barH, fillPaint);
        canvas.drawRect(0f, h - barH, w, h, fillPaint);

        // Brief bright camera flash near peak closure
        float flashDist = Math.abs(p - 0.28f);
        if (flashDist < 0.16f) {
            float f = 1f - (flashDist / 0.16f);
            fillPaint.setColor(Color.argb(clamp255(Math.round(190f * f * f)), 255, 255, 255));
            canvas.drawRect(0f, barH, w, h - barH, fillPaint);
        }

        // Crisp silver shutter blade edge
        if (closeFrac > 0.03f) {
            fillPaint.setColor(Color.argb(clamp255(Math.round(200f * closeFrac)), 226, 232, 240));
            float edge = dpF(2f);
            canvas.drawRect(0f, barH - edge, w, barH, fillPaint);
            canvas.drawRect(0f, h - barH, w, h - barH + edge, fillPaint);
        }
    }

    private void drawPolaroidFlash(Canvas canvas, int w, int h, float p) {
        // Warm white-gold photographic flash bloom
        if (p < 0.55f) {
            float f = 1f - (p / 0.55f);
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = (float) Math.hypot(cx, cy) * (0.65f + 0.55f * (p / 0.55f));
            fillPaint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, r),
                    new int[] {
                            Color.argb(clamp255(Math.round(220f * f * f)), 255, 252, 240),
                            Color.argb(clamp255(Math.round(160f * f)), 253, 230, 138),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.55f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, fillPaint);
            fillPaint.setShader(null);
        }

        // Crisp Polaroid frame shrinking slightly then fading out
        float frameEnv = p < 0.15f ? (p / 0.15f) : (1f - easeInCubic((p - 0.15f) / 0.85f));
        if (frameEnv > 0.01f) {
            float inset = dpF(8f) + dpF(22f) * easeOutCubic(p);
            float botExtra = dpF(36f) * easeOutCubic(p);
            rect.set(inset, inset, w - inset, h - inset - botExtra);
            strokePaint.setShader(null);
            strokePaint.setColor(Color.argb(clamp255(Math.round(235f * frameEnv)), 255, 253, 248));
            strokePaint.setStrokeWidth(dpF(10f));
            canvas.drawRoundRect(rect, dpF(18f), dpF(18f), strokePaint);
        }
    }

    private void drawNeonPulse(Canvas canvas, int w, int h, float p) {
        // Double pulse wave
        float pulse = (float) Math.abs(Math.sin(p * Math.PI * 2.0f));
        float env = (1f - easeInCubic(p)) * (0.45f + 0.55f * pulse);
        if (env <= 0.01f) return;

        float cornerR = dpF(34f);
        LinearGradient neon = new LinearGradient(
                0f, 0f, w, h,
                Color.parseColor("#FF00F5FF"),
                Color.parseColor("#FFFF2E93"),
                Shader.TileMode.CLAMP);

        // Outer neon halo
        strokePaint.setShader(neon);
        strokePaint.setStrokeWidth(dpF(18f));
        strokePaint.setAlpha(clamp255(Math.round(110f * env)));
        float outInset = dpF(9f);
        rect.set(outInset, outInset, w - outInset, h - outInset);
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);

        // Inner razor-sharp neon border
        strokePaint.setStrokeWidth(dpF(3.5f));
        strokePaint.setAlpha(clamp255(Math.round(255f * env)));
        float inInset = dpF(5f);
        rect.set(inInset, inInset, w - inInset, h - inInset);
        canvas.drawRoundRect(rect, cornerR, cornerR, strokePaint);

        // Viewfinder corner brackets
        strokePaint.setShader(null);
        strokePaint.setColor(Color.argb(clamp255(Math.round(240f * env)), 255, 255, 255));
        strokePaint.setStrokeWidth(dpF(3.2f));
        float m = dpF(28f);
        float len = dpF(26f);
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
        strokePaint.setAlpha(255);
    }

    private void drawLiquidRipple(Canvas canvas, int w, int h, float p) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.15f;

        // Primary liquid shockwave
        float t1 = easeOutCubic(p);
        float r1 = Math.max(dpF(12f), maxR * t1);
        float fade1 = (1f - p) * (1f - p);

        strokePaint.setShader(new SweepGradient(cx, cy, APPLE_COLORS, null));
        strokePaint.setStrokeWidth(dpF(26f) * (1f - 0.5f * t1));
        strokePaint.setAlpha(clamp255(Math.round(160f * fade1)));
        canvas.drawCircle(cx, cy, r1, strokePaint);

        // Specular white crest
        strokePaint.setShader(null);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setStrokeWidth(dpF(3.5f));
        strokePaint.setAlpha(clamp255(Math.round(230f * fade1)));
        canvas.drawCircle(cx, cy, r1, strokePaint);

        // Trailing secondary ripple
        if (p > 0.12f) {
            float p2 = Math.min(1f, (p - 0.12f) / 0.88f);
            float t2 = easeOutCubic(p2);
            float r2 = Math.max(dpF(8f), maxR * 0.85f * t2);
            float fade2 = (1f - p2) * (1f - p2);
            strokePaint.setColor(Color.parseColor("#FF38BDF8"));
            strokePaint.setStrokeWidth(dpF(10f) * (1f - 0.4f * t2));
            strokePaint.setAlpha(clamp255(Math.round(130f * fade2)));
            canvas.drawCircle(cx, cy, r2, strokePaint);
        }
        strokePaint.setAlpha(255);
    }

    private static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float easeInCubic(float t) {
        return t * t * t;
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
