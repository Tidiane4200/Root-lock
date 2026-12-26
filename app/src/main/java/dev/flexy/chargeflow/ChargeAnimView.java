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
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

public final class ChargeAnimView extends View implements Choreographer.FrameCallback {
    private final boolean wireless;
    private final int style;
    private final int level;
    private final String powerLabel;
    private final int durationMs;
    private final int primaryColor;
    private final int secondaryColor;
    private final boolean showWatts;
    private final boolean dimBg;
    private final Runnable onFinished;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();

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

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);

        subTextPaint.setColor(Color.argb(215, 235, 242, 255));
        subTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        subTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    private static int[] resolveColors(int colorMode, int level, boolean wireless) {
        switch (colorMode) {
            case 1: return new int[]{Color.parseColor("#10B981"), Color.parseColor("#34D399")};
            case 2: return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#38BDF8")};
            case 3: return new int[]{Color.parseColor("#2B7BFF"), Color.parseColor("#60A5FA")};
            case 4: return new int[]{Color.parseColor("#8B5CF6"), Color.parseColor("#C084FC")};
            case 5: return new int[]{Color.parseColor("#F59E0B"), Color.parseColor("#FDE047")};
            case 6: return new int[]{Color.parseColor("#EC4899"), Color.parseColor("#FB7185")};
            case 0:
            default:
                if (level <= 20) return new int[]{Color.parseColor("#F97316"), Color.parseColor("#FB923C")};
                if (wireless) return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#8B5CF6")};
                return new int[]{Color.parseColor("#10B981"), Color.parseColor("#38BDF8")};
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

    private static float easeOutCubic(float x) {
        float t = Math.max(0f, Math.min(1f, x));
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    private static float easeOutBack(float x) {
        float t = Math.max(0f, Math.min(1f, x));
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }

    private int withAlpha(int color, float alpha01) {
        int a = Math.max(0, Math.min(255, Math.round(alpha01 * 255f)));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long elapsed = SystemClock.uptimeMillis() - startMs;
        float progress = Math.max(0f, Math.min(1f, elapsed / (float) durationMs));
        float sec = elapsed / 1000f;
        float d = getResources().getDisplayMetrics().density;

        // Smooth fade in (0..0.14) and fade out (0.82..1.0)
        float envIn = easeOutCubic(progress / 0.14f);
        float envOut = progress > 0.82f ? 1f - easeOutCubic((progress - 0.82f) / 0.18f) : 1f;
        float env = envIn * envOut;

        if (dimBg) {
            canvas.drawColor(Color.argb(Math.round(env * 165f), 5, 8, 15));
        }

        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h * 0.60f;

        if (wireless) {
            drawWirelessAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        } else {
            drawWiredAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        }
    }

    private void drawWiredAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                    float p, float sec, float env, float envIn) {
        float portY = h - 18f * d;

        switch (style) {
            case Settings.PAIR_MAGSAFE: {
                // Glowing liquid pill rising from USB-C port + shockwave
                float rise = easeOutBack(Math.min(1f, p / 0.24f));
                float pillY = portY - rise * (h * 0.16f);
                float pillW = 210f * d;
                float pillH = 74f * d;

                // Bottom USB-C shockwave arcs
                for (int k = 0; k < 2; k++) {
                    float wp = ((sec * 0.9f + k * 0.5f) % 1f);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setShader(null);
                    paint.setStrokeWidth((4f - wp * 3f) * d);
                    paint.setColor(withAlpha(primaryColor, (1f - wp) * 0.65f * env));
                    float rad = (30f + wp * 190f) * d;
                    c.drawCircle(cx, portY, rad, paint);
                }

                // Soft glow behind pill
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, pillY, pillW * 0.75f,
                        withAlpha(primaryColor, 0.45f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawCircle(cx, pillY, pillW * 0.75f, paint);

                // Frosted pill body
                paint.setShader(new LinearGradient(cx - pillW * 0.5f, pillY, cx + pillW * 0.5f, pillY,
                        withAlpha(primaryColor, 0.92f * env), withAlpha(secondaryColor, 0.92f * env), Shader.TileMode.CLAMP));
                rect.set(cx - pillW * 0.5f, pillY - pillH * 0.5f, cx + pillW * 0.5f, pillY + pillH * 0.5f);
                c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

                // Inner dark glass pill
                paint.setShader(null);
                paint.setColor(Color.argb(Math.round(210 * env), 14, 18, 28));
                rect.inset(3f * d, 3f * d);
                c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

                drawPercentAndSubtitle(c, cx, pillY - 2f * d, d, env, 24f, 12f, true);
                break;
            }
            case Settings.PAIR_HYPEROS: {
                // Vertical beam of energy particles shooting from bottom port into a glowing turbine ring
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(cx, portY, cx, cy,
                        withAlpha(primaryColor, 0.75f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                rect.set(cx - 28f * d, cy, cx + 28f * d, portY);
                c.drawRect(rect, paint);

                // Rising particles
                paint.setShader(null);
                for (int i = 0; i < 24; i++) {
                    float t = ((sec * 1.4f + i * 0.17f) % 1f);
                    float py = portY - t * (portY - cy + 40f * d);
                    float px = cx + (float) Math.sin(i * 2.3f + sec * 5f) * (18f + (1f - t) * 32f) * d;
                    float r = (2.2f + (i % 3) * 1.4f) * d * (1f - t * 0.5f);
                    paint.setColor(withAlpha(i % 2 == 0 ? primaryColor : secondaryColor, (1f - t) * env));
                    c.drawCircle(px, py, r, paint);
                }

                // Glowing turbine ring
                float rad = 92f * d * easeOutBack(Math.min(1f, p / 0.25f));
                drawRotatingSweepRing(c, cx, cy, rad, 8f * d, sec * 220f, env);
                drawPercentAndSubtitle(c, cx, cy, d, env, 36f, 13f, false);
                break;
            }
            case Settings.PAIR_COLOROS: {
                // Rising liquid wave from bottom of screen + rising bubbles
                float waveHeight = (h * 0.34f) * easeOutCubic(Math.min(1f, p / 0.32f));
                float baseY = h - waveHeight;
                path.reset();
                path.moveTo(0, h);
                path.lineTo(0, baseY);
                int steps = 28;
                for (int i = 0; i <= steps; i++) {
                    float x = (w * i) / (float) steps;
                    float y = baseY + (float) Math.sin(i * 0.45f + sec * 6f) * 14f * d;
                    path.lineTo(x, y);
                }
                path.lineTo(w, h);
                path.close();

                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(0, baseY - 20f * d, 0, h,
                        withAlpha(primaryColor, 0.72f * env), withAlpha(secondaryColor, 0.92f * env), Shader.TileMode.CLAMP));
                c.drawPath(path, paint);

                // Bubbles
                paint.setShader(null);
                for (int i = 0; i < 16; i++) {
                    float bt = (sec * 0.85f + i * 0.21f) % 1f;
                    float bx = w * (0.15f + 0.7f * ((i * 37 % 100) / 100f));
                    float by = h - bt * waveHeight * 1.15f;
                    float br = (4f + (i % 4) * 2.2f) * d;
                    paint.setColor(Color.argb(Math.round((1f - bt) * 180 * env), 255, 255, 255));
                    c.drawCircle(bx, by, br, paint);
                }

                drawPercentAndSubtitle(c, cx, baseY + waveHeight * 0.5f, d, env, 40f, 14f, false);
                break;
            }
            case Settings.PAIR_NEON_CYBER: {
                // Lightning stem rising from USB-C to a glowing neon hexagon
                float grow = easeOutCubic(Math.min(1f, p / 0.22f));
                float hexR = 96f * d * grow;
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                paint.setStrokeWidth(4f * d);
                paint.setColor(withAlpha(primaryColor, 0.9f * env));
                c.drawLine(cx, portY, cx, cy + hexR, paint);

                // Hexagon
                path.reset();
                for (int i = 0; i < 6; i++) {
                    double a = Math.toRadians(i * 60 - 90 + sec * 18f);
                    float hx = cx + (float) Math.cos(a) * hexR;
                    float hy = cy + (float) Math.sin(a) * hexR;
                    if (i == 0) path.moveTo(hx, hy); else path.lineTo(hx, hy);
                }
                path.close();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(Math.round(140 * env), 10, 14, 24));
                c.drawPath(path, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(5f * d);
                paint.setShader(new SweepGradient(cx, cy, new int[]{primaryColor, secondaryColor, primaryColor}, null));
                c.drawPath(path, paint);

                drawPercentAndSubtitle(c, cx, cy, d, env, 34f, 13f, false);
                break;
            }
            case Settings.PAIR_AURORA: {
                // Bottom aurora curtain flowing upwards
                float curtainH = h * 0.48f * envIn;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, h, curtainH * 1.25f,
                        new int[]{withAlpha(primaryColor, 0.85f * env), withAlpha(secondaryColor, 0.45f * env), Color.TRANSPARENT},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(cx, h, curtainH * 1.25f, paint);

                // Shimmer ribbons
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 4; i++) {
                    float offset = (float) Math.sin(sec * 2.5f + i) * 35f * d;
                    paint.setStrokeWidth((12f - i * 2f) * d);
                    paint.setColor(withAlpha(i % 2 == 0 ? primaryColor : secondaryColor, 0.25f * env));
                    c.drawArc(cx - (140 + i * 35) * d + offset, h - (180 + i * 30) * d,
                            cx + (140 + i * 35) * d + offset, h + (180 + i * 30) * d, 195, 150, false, paint);
                }
                drawPercentAndSubtitle(c, cx, h - 165f * d, d, env, 42f, 14f, false);
                break;
            }
            case Settings.PAIR_PLASMA: {
                // Electric plasma jagged bolts rising from bottom port
                float coreY = h * 0.66f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int b = 0; b < 3; b++) {
                    path.reset();
                    path.moveTo(cx, portY);
                    int segs = 8;
                    for (int s = 1; s <= segs; s++) {
                        float frac = s / (float) segs;
                        float jitter = (float) Math.sin(sec * 28f + s * 3.7f + b * 2.1f) * (18f * d * (1f - frac * 0.4f));
                        path.lineTo(cx + jitter, portY - frac * (portY - coreY));
                    }
                    paint.setStrokeWidth((b == 0 ? 4.5f : 2f) * d);
                    paint.setColor(withAlpha(b == 0 ? Color.WHITE : primaryColor, (b == 0 ? 0.9f : 0.7f) * env));
                    c.drawPath(path, paint);
                }

                // Plasma core glow
                paint.setStyle(Paint.Style.FILL);
                float pulse = (82f + (float) Math.sin(sec * 10f) * 8f) * d;
                paint.setShader(new RadialGradient(cx, coreY, pulse * 1.4f,
                        withAlpha(primaryColor, 0.8f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawCircle(cx, coreY, pulse * 1.4f, paint);

                drawPercentAndSubtitle(c, cx, coreY, d, env, 38f, 13f, false);
                break;
            }
            case Settings.PAIR_PIXEL: {
                // Clean Material Expressive bottom pill with spring bounce & progress bar
                float bounce = easeOutBack(Math.min(1f, p / 0.25f));
                float cardW = w * 0.76f;
                float cardH = 82f * d;
                float cardY = h - (56f * d) - bounce * (80f * d);

                paint.setStyle(Paint.Style.FILL);
                paint.setShader(null);
                paint.setColor(Color.argb(Math.round(235 * env), 22, 26, 36));
                rect.set(cx - cardW * 0.5f, cardY - cardH * 0.5f, cx + cardW * 0.5f, cardY + cardH * 0.5f);
                c.drawRoundRect(rect, 28f * d, 28f * d, paint);

                // Progress fill bar inside
                float fillW = (cardW - 12f * d) * (level / 100f) * easeOutCubic(Math.min(1f, p / 0.4f));
                paint.setColor(withAlpha(primaryColor, 0.30f * env));
                rect.set(cx - cardW * 0.5f + 6f * d, cardY - cardH * 0.5f + 6f * d,
                        cx - cardW * 0.5f + 6f * d + Math.max(24f * d, fillW), cardY + cardH * 0.5f - 6f * d);
                c.drawRoundRect(rect, 22f * d, 22f * d, paint);

                drawPercentAndSubtitle(c, cx, cardY, d, env, 24f, 12f, true);
                break;
            }
            case Settings.PAIR_LIQUID_GLASS: {
                // Translucent glass drop rising smoothly from USB-C
                float rise = easeOutBack(Math.min(1f, p / 0.28f));
                float gy = portY - rise * (h * 0.34f);
                float r = 90f * d;

                // Soft chromatic halo
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, gy, r * 1.45f,
                        withAlpha(primaryColor, 0.50f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawCircle(cx, gy, r * 1.45f, paint);

                // Glass body
                paint.setShader(new LinearGradient(cx - r, gy - r, cx + r, gy + r,
                        Color.argb(Math.round(95 * env), 255, 255, 255),
                        Color.argb(Math.round(35 * env), 255, 255, 255), Shader.TileMode.CLAMP));
                c.drawCircle(cx, gy, r, paint);

                // Specular glass rim
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.2f * d);
                paint.setColor(Color.argb(Math.round(170 * env), 255, 255, 255));
                c.drawCircle(cx, gy, r, paint);

                drawPercentAndSubtitle(c, cx, gy, d, env, 36f, 13f, false);
                break;
            }
            case Settings.PAIR_WARP: {
                // Vertical starfield streaks rushing up from the bottom
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int i = 0; i < 32; i++) {
                    float t = (sec * 1.7f + i * 0.13f) % 1f;
                    float sx = w * (((i * 53 + 17) % 100) / 100f);
                    float sy = h - t * h;
                    float len = (22f + (i % 4) * 18f) * d;
                    paint.setStrokeWidth((1.5f + (i % 2)) * d);
                    paint.setColor(withAlpha(i % 2 == 0 ? primaryColor : secondaryColor, (1f - t) * 0.85f * env));
                    c.drawLine(sx, sy, sx, sy + len, paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 44f, 14f, false);
                break;
            }
            case Settings.PAIR_SONAR:
            default: {
                // Rising concentric sonar arcs from USB-C port
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int k = 0; k < 4; k++) {
                    float rp = (sec * 0.75f + k * 0.25f) % 1f;
                    float rad = (40f + rp * (w * 0.75f)) * d * 0.45f;
                    paint.setStrokeWidth((5f - rp * 3.5f) * d);
                    paint.setColor(withAlpha(k % 2 == 0 ? primaryColor : secondaryColor, (1f - rp) * 0.85f * env));
                    c.drawCircle(cx, portY, rad, paint);
                }
                drawPercentAndSubtitle(c, cx, h - 180f * d, d, env, 40f, 14f, false);
                break;
            }
        }
    }

    private void drawWirelessAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                       float p, float sec, float env, float envIn) {
        float scale = easeOutBack(Math.min(1f, p / 0.26f));

        switch (style) {
            case Settings.PAIR_MAGSAFE: {
                // Classic circular MagSafe ring filling around center coil
                float rad = 104f * d * scale;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, cy, rad * 1.45f,
                        withAlpha(primaryColor, 0.35f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, rad * 1.45f, paint);

                // Dark inner disc
                paint.setShader(null);
                paint.setColor(Color.argb(Math.round(185 * env), 12, 16, 24));
                c.drawCircle(cx, cy, rad, paint);

                // Track ring
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(11f * d);
                paint.setColor(withAlpha(primaryColor, 0.22f * env));
                c.drawCircle(cx, cy, rad - 8f * d, paint);

                // Animated progress arc
                float sweep = 360f * (level / 100f) * easeOutCubic(Math.min(1f, p / 0.45f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(withAlpha(primaryColor, env));
                rect.set(cx - (rad - 8f * d), cy - (rad - 8f * d), cx + (rad - 8f * d), cy + (rad - 8f * d));
                c.drawArc(rect, -90f, Math.max(24f, sweep), false, paint);

                drawPercentAndSubtitle(c, cx, cy, d, env, 38f, 13f, false);
                break;
            }
            case Settings.PAIR_HYPEROS: {
                // Dual orbital rings + spiraling particles around center coil
                float r1 = 100f * d * scale;
                float r2 = 126f * d * scale;
                drawRotatingSweepRing(c, cx, cy, r1, 7f * d, sec * 240f, env);
                drawRotatingSweepRing(c, cx, cy, r2, 3.5f * d, -sec * 160f, env * 0.7f);

                paint.setStyle(Paint.Style.FILL);
                paint.setShader(null);
                for (int i = 0; i < 18; i++) {
                    double a = Math.toRadians(i * 20 + sec * 130f);
                    float orbit = r1 + (float) Math.sin(sec * 4f + i) * 18f * d;
                    float px = cx + (float) Math.cos(a) * orbit;
                    float py = cy + (float) Math.sin(a) * orbit;
                    paint.setColor(withAlpha(i % 2 == 0 ? primaryColor : secondaryColor, 0.85f * env));
                    c.drawCircle(px, py, (2.5f + (i % 3)) * d, paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 38f, 13f, false);
                break;
            }
            case Settings.PAIR_COLOROS: {
                // Pulsating liquid sphere in center with concentric ripples
                float r = (95f + (float) Math.sin(sec * 5.5f) * 7f) * d * scale;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, cy, r * 1.4f,
                        new int[]{withAlpha(primaryColor, 0.9f * env), withAlpha(secondaryColor, 0.45f * env), Color.TRANSPARENT},
                        new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, r * 1.4f, paint);

                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 3; k++) {
                    float rp = (sec * 0.8f + k * 0.33f) % 1f;
                    paint.setStrokeWidth((4f - rp * 3f) * d);
                    paint.setColor(withAlpha(Color.WHITE, (1f - rp) * 0.55f * env));
                    c.drawCircle(cx, cy, r * (0.75f + rp * 0.85f), paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 40f, 13f, false);
                break;
            }
            case Settings.PAIR_NEON_CYBER: {
                // Cybernetic segmented radar rings
                float rad = 108f * d * scale;
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                paint.setStrokeCap(Paint.Cap.BUTT);
                for (int ring = 0; ring < 3; ring++) {
                    float rr = rad - ring * 16f * d;
                    float rot = (ring % 2 == 0 ? 1 : -1) * sec * (90f + ring * 45f);
                    paint.setStrokeWidth((5f - ring) * d);
                    paint.setColor(withAlpha(ring % 2 == 0 ? primaryColor : secondaryColor, (0.95f - ring * 0.2f) * env));
                    rect.set(cx - rr, cy - rr, cx + rr, cy + rr);
                    for (int seg = 0; seg < 4; seg++) {
                        c.drawArc(rect, rot + seg * 90f, 52f, false, paint);
                    }
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 34f, 12f, false);
                break;
            }
            case Settings.PAIR_AURORA: {
                // Circular multicolor aurora halo opening from center
                float rad = 145f * d * scale;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, cy, rad,
                        new int[]{withAlpha(secondaryColor, 0.35f * env), withAlpha(primaryColor, 0.72f * env), Color.TRANSPARENT},
                        new float[]{0.2f, 0.65f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, rad, paint);
                drawRotatingSweepRing(c, cx, cy, 98f * d * scale, 10f * d, sec * 110f, env * 0.85f);
                drawPercentAndSubtitle(c, cx, cy, d, env, 40f, 13f, false);
                break;
            }
            case Settings.PAIR_PLASMA: {
                // 3-arm rotating plasma vortex
                float rad = 112f * d * scale;
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int arm = 0; arm < 3; arm++) {
                    path.reset();
                    for (int s = 0; s <= 18; s++) {
                        float frac = s / 18f;
                        double ang = Math.toRadians(arm * 120f + sec * 260f + frac * 140f);
                        float rr = (34f + frac * 90f) * d * scale;
                        float px = cx + (float) Math.cos(ang) * rr;
                        float py = cy + (float) Math.sin(ang) * rr;
                        if (s == 0) path.moveTo(px, py); else path.lineTo(px, py);
                    }
                    paint.setStrokeWidth(5f * d);
                    paint.setColor(withAlpha(arm == 0 ? Color.WHITE : (arm == 1 ? primaryColor : secondaryColor), 0.85f * env));
                    c.drawPath(path, paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 36f, 13f, false);
                break;
            }
            case Settings.PAIR_PIXEL: {
                // Clean crisp minimal ring
                float rad = 94f * d * scale;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(null);
                paint.setColor(Color.argb(Math.round(220 * env), 20, 24, 34));
                c.drawCircle(cx, cy, rad, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(6f * d);
                paint.setColor(withAlpha(primaryColor, env));
                rect.set(cx - rad, cy - rad, cx + rad, cy + rad);
                float sweep = 360f * easeOutCubic(Math.min(1f, p / 0.45f));
                c.drawArc(rect, -90f, sweep, false, paint);
                drawPercentAndSubtitle(c, cx, cy, d, env, 36f, 12f, false);
                break;
            }
            case Settings.PAIR_LIQUID_GLASS: {
                // Frosted glass disc with refraction waves
                float r = 104f * d * scale;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx, cy, r * 1.55f,
                        withAlpha(primaryColor, 0.45f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, r * 1.55f, paint);

                paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                        Color.argb(Math.round(105 * env), 255, 255, 255),
                        Color.argb(Math.round(30 * env), 255, 255, 255), Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, r, paint);

                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.4f * d);
                paint.setColor(Color.argb(Math.round(180 * env), 255, 255, 255));
                c.drawCircle(cx, cy, r, paint);
                drawPercentAndSubtitle(c, cx, cy, d, env, 38f, 13f, false);
                break;
            }
            case Settings.PAIR_WARP: {
                // Radial starfield converging onto center wireless coil
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int i = 0; i < 36; i++) {
                    float t = (sec * 1.4f + i * 0.11f) % 1f;
                    double ang = Math.toRadians(i * 10f);
                    float rOut = (230f - t * 155f) * d;
                    float rIn = Math.max(55f * d, rOut - 34f * d);
                    paint.setStrokeWidth((1.5f + (i % 2)) * d);
                    paint.setColor(withAlpha(i % 2 == 0 ? primaryColor : secondaryColor, (1f - t) * 0.9f * env));
                    c.drawLine(
                            cx + (float) Math.cos(ang) * rOut, cy + (float) Math.sin(ang) * rOut,
                            cx + (float) Math.cos(ang) * rIn, cy + (float) Math.sin(ang) * rIn, paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 40f, 13f, false);
                break;
            }
            case Settings.PAIR_SONAR:
            default: {
                // Concentric sonar ripples from center
                paint.setStyle(Paint.Style.STROKE);
                paint.setShader(null);
                for (int k = 0; k < 4; k++) {
                    float rp = (sec * 0.8f + k * 0.25f) % 1f;
                    float rad = (48f + rp * 165f) * d;
                    paint.setStrokeWidth((5f - rp * 3.5f) * d);
                    paint.setColor(withAlpha(k % 2 == 0 ? primaryColor : secondaryColor, (1f - rp) * 0.85f * env));
                    c.drawCircle(cx, cy, rad, paint);
                }
                drawPercentAndSubtitle(c, cx, cy, d, env, 40f, 13f, false);
                break;
            }
        }
    }

    private void drawRotatingSweepRing(Canvas c, float cx, float cy, float rad, float stroke, float deg, float env) {
        c.save();
        c.rotate(deg, cx, cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{withAlpha(primaryColor, 0.05f * env), withAlpha(primaryColor, env), withAlpha(secondaryColor, env)},
                new float[]{0f, 0.65f, 1f}));
        c.drawCircle(cx, cy, rad, paint);
        paint.setShader(null);
        c.restore();
    }

    private void drawPercentAndSubtitle(Canvas c, float cx, float cy, float d, float env,
                                        float pctSp, float subSp, boolean compact) {
        textPaint.setTextSize(pctSp * d);
        textPaint.setAlpha(Math.round(255 * env));
        String pctStr = "⚡ " + level + "%";
        float yPct = compact ? cy + (pctSp * d * 0.1f) : cy + (pctSp * d * 0.12f);
        c.drawText(pctStr, cx, yPct, textPaint);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextSize(subSp * d);
            subTextPaint.setAlpha(Math.round(215 * env));
            float ySub = yPct + (subSp * d * 1.45f);
            c.drawText(powerLabel, cx, ySub, subTextPaint);
        }
    }
}
