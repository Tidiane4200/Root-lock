package dev.flexy.screenfx;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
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
    private final RectF workRect = new RectF();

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

        // Smooth organic openness: 0 = fully veiled (dark), 1 = fully open (clear)
        float open = isWake ? easeOrganicOut(progress) : (1f - easeOrganicIn(progress));

        switch (style) {
            case Settings.STYLE_PIXEL_WAVE:
                drawPixelWave(canvas, w, h, open, progress);
                break;
            case Settings.STYLE_CRT_TV:
                drawCrtTv(canvas, w, h, open, progress);
                break;
            case Settings.STYLE_CINEMA_CURTAIN:
                drawCinemaCurtain(canvas, w, h, open, progress);
                break;
            case Settings.STYLE_CIRCULAR_IRIS:
                drawCircularIris(canvas, w, h, open, progress);
                break;
            case Settings.STYLE_AURORA_FLASH:
                drawAuroraFlash(canvas, w, h, open, progress);
                break;
            case Settings.STYLE_RADIAL_HALO:
            default:
                drawRadialHalo(canvas, w, h, open, progress);
                break;
        }
    }

    private void drawPixelWave(Canvas canvas, int w, int h, float open, float raw) {
        float px = w;
        float py = h * 0.42f;
        float maxR = (float) Math.hypot(w, Math.max(py, h - py)) * 1.18f;
        float r = maxR * open;
        float feather = dpF(84f) * (0.45f + 0.55f * (float) Math.sin(open * Math.PI));

        // 1. Softly feathered dark veil radiating from the right-edge power button
        float veilAlphaFactor = 1f - smoothstep(0.84f, 1f, open);
        int outerDark = clamp255(Math.round(248f * veilAlphaFactor));
        if (outerDark > 0) {
            paint.setStyle(Paint.Style.FILL);
            if (r <= dpF(4f)) {
                paint.setShader(null);
                paint.setColor(Color.argb(outerDark, 0, 0, 0));
                canvas.drawRect(0f, 0f, w, h, paint);
            } else {
                float gradR = r + feather;
                float innerStop = clamp01((r - feather * 0.65f) / gradR);
                float midStop = clamp01(r / gradR);
                paint.setShader(new RadialGradient(
                        px, py, Math.max(1f, gradR),
                        new int[]{
                                Color.TRANSPARENT,
                                Color.argb(clamp255(Math.round(outerDark * 0.55f)), 2, 6, 14),
                                Color.argb(outerDark, 0, 0, 0)
                        },
                        new float[]{innerStop, midStop, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, h, paint);
                paint.setShader(null);
            }
        }

        // 2. Organic atmospheric light bloom + crisp wavefront crest
        float waveEnv = (float) Math.sin(clamp01(open) * Math.PI);
        float bloomFade = waveEnv * (1f - smoothstep(0.82f, 1f, open));
        if (r > dpF(6f) && bloomFade > 0.01f) {
            float bloomOuter = r + dpF(56f);
            float s0 = clamp01((r - dpF(44f)) / bloomOuter);
            float s1 = clamp01((r - dpF(8f)) / bloomOuter);
            float s2 = clamp01((r + dpF(6f)) / bloomOuter);
            float s3 = clamp01((r + dpF(26f)) / bloomOuter);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(
                    px, py, Math.max(1f, bloomOuter),
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(125f * bloomFade)), 96, 165, 250),
                            Color.argb(clamp255(Math.round(215f * bloomFade)), 240, 249, 255),
                            Color.argb(clamp255(Math.round(70f * bloomFade)), 125, 211, 252),
                            Color.TRANSPARENT
                    },
                    new float[]{s0, s1, s2, s3, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, bloomOuter, paint);
            paint.setShader(null);

            // Subtle trailing harmonic ripple
            float trailR = r * 0.84f;
            if (trailR > dpF(12f)) {
                strokePaint.setShader(null);
                strokePaint.setStrokeWidth(dpF(2.2f));
                strokePaint.setColor(Color.argb(clamp255(Math.round(68f * bloomFade)), 186, 230, 253));
                canvas.drawCircle(px, py, trailR, strokePaint);
            }
        }
    }

    private void drawCrtTv(Canvas canvas, int w, int h, float open, float raw) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;

        // Phase 1 (open 0..0.36): center phosphor ignition -> horizontal glowing CRT beam
        // Phase 2 (open 0.36..1.0): organic vertical aperture opening with feathered phosphor bloom
        if (open < 0.36f) {
            float t = clamp01(open / 0.36f);
            float beamT = easeOrganicOut(t);

            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            canvas.drawRect(0f, 0f, w, h, paint);

            float lineHalfW = (w * 0.52f) * beamT;
            float lineHalfH = dpF(1.8f) + dpF(2.6f) * (1f - t);

            // Wide soft atmospheric phosphor halo around the beam
            float haloH = dpF(26f) * (0.45f + 0.55f * beamT);
            paint.setShader(new LinearGradient(
                    0f, cy - haloH, 0f, cy + haloH,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(130f * (0.4f + 0.6f * beamT))), 147, 197, 253),
                            Color.argb(clamp255(Math.round(235f * (0.5f + 0.5f * beamT))), 255, 255, 255),
                            Color.argb(clamp255(Math.round(130f * (0.4f + 0.6f * beamT))), 147, 197, 253),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.34f, 0.5f, 0.66f, 1f},
                    Shader.TileMode.CLAMP));
            workRect.set(cx - lineHalfW, cy - haloH, cx + lineHalfW, cy + haloH);
            canvas.drawRect(workRect, paint);
            paint.setShader(null);

            // Incandescent white CRT scanline core
            paint.setColor(Color.argb(clamp255(Math.round(255f * smoothstep(0f, 0.12f, t))), 255, 255, 255));
            workRect.set(cx - lineHalfW, cy - lineHalfH, cx + lineHalfW, cy + lineHalfH);
            canvas.drawRoundRect(workRect, lineHalfH, lineHalfH, paint);

            // Central hot phosphor bloom dot
            float dotR = dpF(24f) * (1f - 0.55f * t) + dpF(6f);
            paint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, dotR),
                    new int[]{
                            Color.argb(255, 255, 255, 255),
                            Color.argb(140, 186, 230, 253),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.42f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, dotR, paint);
            paint.setShader(null);
        } else {
            float t = clamp01((open - 0.36f) / 0.64f);
            float easeT = easeOrganicOut(t);
            float openHalfH = (h * 0.52f) * easeT;
            float topEdge = Math.max(0f, cy - openHalfH);
            float botEdge = Math.min(h, cy + openHalfH);
            float glowFade = (1f - t) * (1f - t * 0.35f);

            // Top and bottom black shutters
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            if (topEdge > 0f) canvas.drawRect(0f, 0f, w, topEdge, paint);
            if (botEdge < h) canvas.drawRect(0f, botEdge, w, h, paint);

            // Soft phosphor wash fading out cleanly inside the opening aperture
            int washAlpha = clamp255(Math.round(88f * glowFade * glowFade));
            if (washAlpha > 0) {
                paint.setColor(Color.argb(washAlpha, 224, 242, 254));
                canvas.drawRect(0f, topEdge, w, botEdge, paint);
            }

            // Feathered phosphor bloom at top & bottom shutter edges
            if (glowFade > 0.01f) {
                float edgeBloom = dpF(24f) * glowFade + dpF(4f);
                int coreA = clamp255(Math.round(235f * glowFade));
                int midA = clamp255(Math.round(115f * glowFade));

                paint.setShader(new LinearGradient(
                        0f, topEdge, 0f, topEdge + edgeBloom,
                        new int[]{
                                Color.argb(coreA, 255, 255, 255),
                                Color.argb(midA, 147, 197, 253),
                                Color.TRANSPARENT
                        },
                        new float[]{0f, 0.28f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0f, topEdge, w, topEdge + edgeBloom, paint);

                paint.setShader(new LinearGradient(
                        0f, botEdge, 0f, botEdge - edgeBloom,
                        new int[]{
                                Color.argb(coreA, 255, 255, 255),
                                Color.argb(midA, 147, 197, 253),
                                Color.TRANSPARENT
                        },
                        new float[]{0f, 0.28f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0f, botEdge - edgeBloom, w, botEdge, paint);
                paint.setShader(null);
            }
        }
    }

    private void drawCinemaCurtain(Canvas canvas, int w, int h, float open, float raw) {
        float closedH = (h * 0.5f) * (1f - open);
        float curtainFade = 1f - smoothstep(0.92f, 1f, open);
        int baseAlpha = clamp255(Math.round(252f * curtainFade));

        if (closedH > 0.5f && baseAlpha > 0) {
            paint.setStyle(Paint.Style.FILL);
            // Rich velvet-obsidian top curtain
            paint.setShader(new LinearGradient(
                    0f, 0f, 0f, Math.max(1f, closedH),
                    Color.argb(baseAlpha, 6, 7, 11),
                    Color.argb(baseAlpha, 14, 15, 22),
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, closedH, paint);

            // Rich velvet-obsidian bottom curtain
            paint.setShader(new LinearGradient(
                    0f, h, 0f, Math.min(h - 1f, h - closedH),
                    Color.argb(baseAlpha, 6, 7, 11),
                    Color.argb(baseAlpha, 14, 15, 22),
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, h - closedH, w, h, paint);
            paint.setShader(null);

            // Soft feathered shadow cast just beyond each curtain lip
            float shadowH = dpF(26f) * (1f - open);
            if (shadowH > 1f) {
                int shAlpha = clamp255(Math.round(135f * curtainFade));
                paint.setShader(new LinearGradient(
                        0f, closedH, 0f, closedH + shadowH,
                        Color.argb(shAlpha, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, closedH, w, closedH + shadowH, paint);

                paint.setShader(new LinearGradient(
                        0f, h - closedH, 0f, h - closedH - shadowH,
                        Color.argb(shAlpha, 0, 0, 0), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, h - closedH - shadowH, w, h - closedH, paint);
                paint.setShader(null);
            }
        }

        // Warm champagne-gold cinema seam with soft golden bloom
        float seamFade = (float) Math.sin(clamp01(open) * Math.PI) * (1f - smoothstep(0.86f, 1f, open));
        if (seamFade > 0.01f) {
            float bloomH = dpF(16f);
            int goldGlow = clamp255(Math.round(105f * seamFade));
            int goldCore = clamp255(Math.round(235f * seamFade));

            paint.setShader(new LinearGradient(
                    0f, closedH - bloomH, 0f, closedH + bloomH,
                    new int[]{Color.TRANSPARENT, Color.argb(goldGlow, 245, 198, 102), Color.TRANSPARENT},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, closedH - bloomH, w, closedH + bloomH, paint);

            float botY = h - closedH;
            paint.setShader(new LinearGradient(
                    0f, botY - bloomH, 0f, botY + bloomH,
                    new int[]{Color.TRANSPARENT, Color.argb(goldGlow, 245, 198, 102), Color.TRANSPARENT},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, botY - bloomH, w, botY + bloomH, paint);
            paint.setShader(null);

            // Crisp luminous gold rim
            paint.setColor(Color.argb(goldCore, 253, 224, 152));
            float lineH = dpF(1.8f);
            canvas.drawRect(0f, closedH - lineH * 0.5f, w, closedH + lineH * 0.5f, paint);
            canvas.drawRect(0f, botY - lineH * 0.5f, w, botY + lineH * 0.5f, paint);
        }
    }

    private void drawCircularIris(Canvas canvas, int w, int h, float open, float raw) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.14f;
        float r = maxR * open;
        float feather = dpF(42f) * (0.35f + 0.65f * (float) Math.sin(open * Math.PI));

        // 1. Smooth feathered optical aperture mask (zero harsh jagged cut)
        float maskFade = 1f - smoothstep(0.88f, 1f, open);
        int outerAlpha = clamp255(Math.round(252f * maskFade));
        if (outerAlpha > 0) {
            paint.setStyle(Paint.Style.FILL);
            if (r <= dpF(3f)) {
                paint.setShader(null);
                paint.setColor(Color.argb(outerAlpha, 0, 0, 0));
                canvas.drawRect(0f, 0f, w, h, paint);
            } else {
                float gradR = r + feather;
                float s0 = clamp01((r - feather * 0.5f) / gradR);
                float s1 = clamp01((r + feather * 0.15f) / gradR);
                paint.setShader(new RadialGradient(
                        cx, cy, Math.max(1f, gradR),
                        new int[]{
                                Color.TRANSPARENT,
                                Color.argb(clamp255(Math.round(outerAlpha * 0.62f)), 4, 6, 12),
                                Color.argb(outerAlpha, 0, 0, 0)
                        },
                        new float[]{s0, s1, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, h, paint);
                paint.setShader(null);
            }
        }

        // 2. Delicate optical lens rim bloom
        float rimFade = (float) Math.sin(clamp01(open) * Math.PI) * (1f - smoothstep(0.84f, 1f, open));
        if (r > dpF(4f) && rimFade > 0.01f) {
            float bloomR = r + dpF(32f);
            float b0 = clamp01((r - dpF(24f)) / bloomR);
            float b1 = clamp01(r / bloomR);
            paint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, bloomR),
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(145f * rimFade)), 224, 242, 254),
                            Color.TRANSPARENT
                    },
                    new float[]{b0, b1, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, bloomR, paint);
            paint.setShader(null);

            strokePaint.setShader(null);
            strokePaint.setColor(Color.argb(clamp255(Math.round(215f * rimFade)), 255, 255, 255));
            strokePaint.setStrokeWidth(dpF(2.0f));
            canvas.drawCircle(cx, cy, r, strokePaint);
        }
    }

    private void drawAuroraFlash(Canvas canvas, int w, int h, float open, float raw) {
        // 1. Deep night atmospheric veil dissolving organically
        float darkFrac = (1f - open) * (1f - open * 0.2f);
        int veilA = clamp255(Math.round(240f * darkFrac));
        if (veilA > 0) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(veilA, 4, 8, 18));
            canvas.drawRect(0f, 0f, w, h, paint);
        }

        // 2. Primary sweeping iridescent aurora curtain
        float intensity = (float) Math.sin(clamp01(open) * Math.PI);
        float silkTail = intensity * (1f - smoothstep(0.86f, 1f, open));
        if (silkTail > 0.01f) {
            float sweepY = isWake ? (h * (1.18f - 1.38f * open)) : (h * (1.22f * (1f - open) - 0.12f));
            float bandH = h * 0.58f;
            float driftX = w * 0.14f * (float) Math.sin(open * Math.PI * 1.5f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(
                    driftX, sweepY - bandH * 0.5f,
                    w * 0.36f + driftX, sweepY + bandH * 0.5f,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(145f * silkTail)), 16, 185, 129),
                            Color.argb(clamp255(Math.round(205f * silkTail)), 56, 189, 248),
                            Color.argb(clamp255(Math.round(165f * silkTail)), 139, 92, 246),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.24f, 0.50f, 0.76f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, paint);

            // Secondary harmonic shimmer ribbon slightly offset
            float sweep2 = sweepY + h * 0.14f * (isWake ? 1f : -1f);
            float band2H = h * 0.36f;
            paint.setShader(new LinearGradient(
                    w * 0.8f - driftX, sweep2 - band2H * 0.5f,
                    w * 0.2f - driftX, sweep2 + band2H * 0.5f,
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(110f * silkTail)), 167, 243, 208),
                            Color.argb(clamp255(Math.round(130f * silkTail)), 196, 181, 253),
                            Color.TRANSPARENT
                    },
                    new float[]{0f, 0.42f, 0.68f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, paint);
            paint.setShader(null);
        }
    }

    private void drawRadialHalo(Canvas canvas, int w, int h, float open, float raw) {
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float maxR = (float) Math.hypot(cx, cy) * 1.24f;
        float r = Math.max(dpF(18f), maxR * open);

        // 1. Soft radial dark vignette lifting organically from center
        float veilFade = 1f - smoothstep(0.84f, 1f, open);
        int centerAlpha = clamp255(Math.round(235f * (1f - easeOrganicOut(clamp01(open * 1.35f))) * veilFade));
        int edgeAlpha = clamp255(Math.round(248f * veilFade));
        if (edgeAlpha > 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, r),
                    new int[]{
                            Color.argb(centerAlpha, 0, 0, 0),
                            Color.argb(clamp255(Math.round((centerAlpha + edgeAlpha) * 0.52f)), 2, 5, 12),
                            Color.argb(edgeAlpha, 0, 0, 0)
                    },
                    new float[]{0.25f, 0.72f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, paint);
            paint.setShader(null);
        }

        // 2. Multi-layered celestial light bloom halo
        float haloFade = (float) Math.sin(clamp01(open) * Math.PI) * (1f - smoothstep(0.82f, 1f, open));
        if (haloFade > 0.01f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(
                    cx, cy, Math.max(1f, r * 1.08f),
                    new int[]{
                            Color.TRANSPARENT,
                            Color.argb(clamp255(Math.round(135f * haloFade)), 147, 197, 253),
                            Color.argb(clamp255(Math.round(205f * haloFade)), 255, 255, 255),
                            Color.argb(clamp255(Math.round(80f * haloFade)), 191, 219, 254),
                            Color.TRANSPARENT
                    },
                    new float[]{0.56f, 0.78f, 0.88f, 0.94f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r * 1.08f, paint);

            // Secondary gentle inner echo ring
            float echoR = r * 0.72f;
            if (echoR > dpF(20f)) {
                paint.setShader(new RadialGradient(
                        cx, cy, echoR,
                        new int[]{
                                Color.TRANSPARENT,
                                Color.argb(clamp255(Math.round(75f * haloFade)), 224, 242, 254),
                                Color.TRANSPARENT
                        },
                        new float[]{0.72f, 0.88f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, echoR, paint);
            }
            paint.setShader(null);
        }
    }

    /**
     * Smooth organic ease-out (quartic-quintic blend with silky deceleration tail).
     */
    private static float easeOrganicOut(float t) {
        float x = clamp01(t);
        float u = 1f - x;
        float q4 = 1f - u * u * u * u;
        float q5 = 1f - u * u * u * u * u;
        return 0.45f * q4 + 0.55f * q5;
    }

    /**
     * Smooth organic ease-in for sleep transitions.
     */
    private static float easeOrganicIn(float t) {
        float x = clamp01(t);
        return x * x * x * (0.4f + 0.6f * x);
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / Math.max(0.0001f, edge1 - edge0));
        return t * t * (3f - 2f * t);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
