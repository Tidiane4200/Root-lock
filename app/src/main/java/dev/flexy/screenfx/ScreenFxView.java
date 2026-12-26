package dev.flexy.screenfx;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.Choreographer;
import android.view.View;

public final class ScreenFxView extends View implements Choreographer.FrameCallback {
    private final int style;
    private final int durationMs;
    private final boolean isWake;
    private final Runnable onFinish;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path maskPath = new Path();

    private boolean running = false;
    private long startNs = 0L;
    private float progress = 0f;

    public ScreenFxView(Context context, int style, int durationMs, boolean isWake, Runnable onFinish) {
        super(context);
        this.style = style;
        this.durationMs = Math.max(200, durationMs);
        this.isWake = isWake;
        this.onFinish = onFinish;
        setWillNotDraw(false);
        strokePaint.setStyle(Paint.Style.STROKE);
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

        // Effective openness: 0 = fully closed (dark), 1 = fully open (clear)
        float open = isWake ? easeOutCubic(progress) : (1f - easeInCubic(progress));

        switch (style) {
            case Settings.STYLE_PIXEL_WAVE:
                drawPixelWave(canvas, w, h, open);
                break;
            case Settings.STYLE_CRT_TV:
                drawCrtTv(canvas, w, h, open);
                break;
            case Settings.STYLE_CINEMA_CURTAIN:
                drawCinemaCurtain(canvas, w, h, open);
                break;
            case Settings.STYLE_CIRCULAR_IRIS:
                drawCircularIris(canvas, w, h, open);
                break;
            case Settings.STYLE_AURORA_FLASH:
                drawAuroraFlash(canvas, w, h, open);
                break;
            case Settings.STYLE_RADIAL_HALO:
            default:
                drawRadialHalo(canvas, w, h, open);
                break;
        }
    }

    private void drawPixelWave(Canvas canvas, int w, int h, float open) {
        float px = w;
        float py = h * 0.42f;
        float maxR = (float) Math.hypot(w, Math.max(py, h - py)) * 1.08f;
        float r = maxR * open;

        // Dark veil outside the expanding/contracting circle
        maskPath.reset();
        maskPath.setFillType(Path.FillType.EVEN_ODD);
        maskPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        if (r > 1f) {
            maskPath.addCircle(px, py, r, Path.Direction.CW);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        int darkAlpha = Math.round(245f * (1f - Math.max(0f, (open - 0.85f) / 0.15f)));
        paint.setColor(Color.argb(clamp255(darkAlpha), 0, 0, 0));
        canvas.drawPath(maskPath, paint);

        // Luminous wave ring at the expanding edge
        if (r > 4f && open < 0.98f) {
            float ringFade = (float) Math.sin(open * Math.PI);
            strokePaint.setShader(null);
            strokePaint.setColor(Color.argb(clamp255(Math.round(130f * ringFade)), 125, 211, 252));
            strokePaint.setStrokeWidth(dpF(18f));
            canvas.drawCircle(px, py, r, strokePaint);

            strokePaint.setColor(Color.argb(clamp255(Math.round(220f * ringFade)), 255, 255, 255));
            strokePaint.setStrokeWidth(dpF(3.2f));
            canvas.drawCircle(px, py, r, strokePaint);
        }
    }

    private void drawCrtTv(Canvas canvas, int w, int h, float open) {
        float cy = h * 0.5f;
        float cx = w * 0.5f;

        // Phase 1 (open 0..0.38): center phosphor dot -> horizontal bright line
        // Phase 2 (open 0.38..1.0): horizontal line opens vertically to full screen
        if (open < 0.38f) {
            float t = open / 0.38f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            canvas.drawRect(0f, 0f, w, h, paint);

            float lineHalfW = (w * 0.5f) * easeOutCubic(t);
            float lineHalfH = dpF(2.5f) + dpF(2.5f) * (1f - t);

            // Outer phosphor glow
            paint.setColor(Color.argb(140, 186, 230, 253));
            canvas.drawRoundRect(cx - lineHalfW, cy - lineHalfH * 3.2f,
                    cx + lineHalfW, cy + lineHalfH * 3.2f, dpF(8f), dpF(8f), paint);

            // Bright white CRT beam
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(cx - lineHalfW, cy - lineHalfH,
                    cx + lineHalfW, cy + lineHalfH, dpF(4f), dpF(4f), paint);

            // Central hot spot
            float dotR = dpF(16f) * (1f - 0.5f * t);
            paint.setShader(new RadialGradient(cx, cy, Math.max(1f, dotR),
                    Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, dotR, paint);
            paint.setShader(null);
        } else {
            float t = (open - 0.38f) / 0.62f;
            float openHalfH = (h * 0.5f) * easeOutCubic(t);
            float topShutterBottom = Math.max(0f, cy - openHalfH);
            float botShutterTop = Math.min(h, cy + openHalfH);

            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            canvas.drawRect(0f, 0f, w, topShutterBottom, paint);
            canvas.drawRect(0f, botShutterTop, w, h, paint);

            // Bright phosphor edges fading out as screen opens
            float glowFade = 1f - t;
            paint.setColor(Color.argb(clamp255(Math.round(230f * glowFade)), 255, 255, 255));
            float edgeH = dpF(3f) * glowFade + dpF(1f);
            canvas.drawRect(0f, topShutterBottom, w, topShutterBottom + edgeH, paint);
            canvas.drawRect(0f, botShutterTop - edgeH, w, botShutterTop, paint);

            // Subtle white CRT flash wash
            paint.setColor(Color.argb(clamp255(Math.round(90f * glowFade * glowFade)), 220, 240, 255));
            canvas.drawRect(0f, topShutterBottom, w, botShutterTop, paint);
        }
    }

    private void drawCinemaCurtain(Canvas canvas, int w, int h, float open) {
        float closedH = (h * 0.5f) * (1f - open);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.parseColor("#FA07080C"));

        // Top and bottom velvet curtains
        canvas.drawRect(0f, 0f, w, closedH, paint);
        canvas.drawRect(0f, h - closedH, w, h, paint);

        // Warm cinema gold edge seam
        if (open < 0.96f) {
            float seamFade = (float) Math.sin(open * Math.PI);
            int gold = Color.argb(clamp255(Math.round(210f * seamFade)), 245, 198, 102);
            paint.setColor(gold);
            float lineH = dpF(2.2f);
            canvas.drawRect(0f, closedH - lineH, w, closedH, paint);
            canvas.drawRect(0f, h - closedH, w, h - closedH + lineH, paint);
        }
    }

    private void drawCircularIris(Canvas canvas, int w, int h, float open) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.05f;
        float r = maxR * open;

        maskPath.reset();
        maskPath.setFillType(Path.FillType.EVEN_ODD);
        maskPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        if (r > 1f) {
            maskPath.addCircle(cx, cy, r, Path.Direction.CW);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        canvas.drawPath(maskPath, paint);

        if (r > 2f && open < 0.98f) {
            float fade = (float) Math.sin(open * Math.PI);
            strokePaint.setShader(null);
            strokePaint.setColor(Color.argb(clamp255(Math.round(200f * fade)), 255, 255, 255));
            strokePaint.setStrokeWidth(dpF(2.4f));
            canvas.drawCircle(cx, cy, r, strokePaint);
        }
    }

    private void drawAuroraFlash(Canvas canvas, int w, int h, float open) {
        // Dark veil fading out smoothly
        float darkFrac = 1f - open;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(clamp255(Math.round(220f * darkFrac)), 4, 8, 18));
        canvas.drawRect(0f, 0f, w, h, paint);

        // Sweeping iridescent aurora band
        float sweepY = isWake ? (h * (1.2f - 1.4f * open)) : (h * (1.2f * (1f - open) - 0.1f));
        float bandH = h * 0.52f;
        float intensity = (float) Math.sin(open * Math.PI);
        int a1 = clamp255(Math.round(165f * intensity));
        int a2 = clamp255(Math.round(195f * intensity));
        int a3 = clamp255(Math.round(150f * intensity));

        paint.setShader(new LinearGradient(
                0f, sweepY - bandH * 0.5f, w * 0.35f, sweepY + bandH * 0.5f,
                new int[] {
                        Color.TRANSPARENT,
                        Color.argb(a1, 16, 185, 129),
                        Color.argb(a2, 56, 189, 248),
                        Color.argb(a3, 139, 92, 246),
                        Color.TRANSPARENT
                },
                new float[] { 0f, 0.25f, 0.5f, 0.75f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, paint);
        paint.setShader(null);
    }

    private void drawRadialHalo(Canvas canvas, int w, int h, float open) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.15f;
        float r = Math.max(dpF(20f), maxR * open);

        // Soft radial vignette closing/opening
        int centerAlpha = clamp255(Math.round(120f * (1f - open)));
        int edgeAlpha = clamp255(Math.round(245f * (1f - open * 0.92f)));
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx, cy, r,
                new int[] {
                        Color.argb(centerAlpha, 0, 0, 0),
                        Color.argb(edgeAlpha, 0, 0, 0)
                },
                new float[] { 0.45f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, paint);

        // Blooming bright halo ring
        float haloFade = (float) Math.sin(open * Math.PI);
        if (haloFade > 0.01f) {
            paint.setShader(new RadialGradient(
                    cx, cy, r,
                    new int[] {
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(150f * haloFade)), 147, 197, 253),
                            Color.argb(clamp255(Math.round(180f * haloFade)), 255, 255, 255),
                            Color.TRANSPARENT
                    },
                    new float[] { 0.62f, 0.84f, 0.92f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
        }
        paint.setShader(null);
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
