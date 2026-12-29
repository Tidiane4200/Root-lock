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
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

/**
 * Authentic, minimalist industrial-design OEM charging animations (120Hz Choreographer).
 * Zero rainbow soup, zero chaotic sparks, zero BlurMaskFilter.
 * Wired styles anchor cleanly near the bottom USB-C port; wireless styles center on the coil.
 */
public final class ChargeAnimView extends View implements Choreographer.FrameCallback {
    private final boolean wireless;
    private final int style;
    private final int level;
    private final String powerLabel;
    private final int durationMs;
    private final int accentColor;
    private final boolean showWatts;
    private final boolean dimBg;
    private final Runnable onFinished;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pctSignPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint monoPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface lightTf;
    private final Typeface medTf;
    private final RectF rect = new RectF();
    private final RectF rect2 = new RectF();
    private final Path boltPath = new Path();

    // Smooth damped springs for authentic OEM physical motion
    private final Spring entrySpring = new Spring();
    private final Spring gaugeSpring = new Spring();
    private boolean exitTriggered = false;

    private long startMs = 0L;
    private long lastFrameNs = 0L;
    private float elapsedSec = 0f;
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
        this.accentColor = resolveAccent(cfg.colorMode, style, this.level);

        this.lightTf = Typeface.create("sans-serif-light", Typeface.NORMAL);
        this.medTf = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        Typeface monoTf = Typeface.create("monospace", Typeface.NORMAL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(medTf);
        textPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            textPaint.setFontFeatureSettings("tnum");
        }

        pctSignPaint.setColor(Color.argb(210, 255, 255, 255));
        pctSignPaint.setTypeface(lightTf);
        pctSignPaint.setTextAlign(Paint.Align.LEFT);

        subTextPaint.setColor(Color.argb(185, 235, 238, 245));
        subTextPaint.setTypeface(medTf);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            subTextPaint.setLetterSpacing(0.04f);
        }

        monoPaint.setColor(Color.WHITE);
        monoPaint.setTypeface(monoTf);
        monoPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            monoPaint.setFontFeatureSettings("tnum");
            monoPaint.setLetterSpacing(0.08f);
        }

        resetSprings();
    }

    private static int resolveAccent(int colorMode, int style, int level) {
        if (colorMode > 0) {
            switch (colorMode) {
                case 1: return Color.parseColor("#30D158");
                case 2: return Color.parseColor("#38BDF8");
                case 3: return Color.parseColor("#3B82F6");
                case 4: return Color.parseColor("#A78BFA");
                case 5: return Color.parseColor("#F59E0B");
                case 6: return Color.parseColor("#F472B6");
                default: break;
            }
        }
        // Authentic OEM default signature color per style
        switch (style) {
            case Settings.PAIR_MAGSAFE:
                return level <= 15 ? Color.parseColor("#FF9F0A") : Color.parseColor("#30D158");
            case Settings.PAIR_COLOROS:
                return Color.parseColor("#10B981");
            case Settings.PAIR_NEON_CYBER: // Nothing OS
            case Settings.PAIR_PLASMA:     // Monochrome OLED
            case Settings.PAIR_LIQUID_GLASS:
            case Settings.PAIR_SONAR:      // Minimal Line
                return Color.WHITE;
            case Settings.PAIR_AURORA:     // One UI Minimal
                return Color.parseColor("#5EA8FF");
            case Settings.PAIR_PIXEL:      // Google Pixel
                return Color.parseColor("#A8C7FA");
            case Settings.PAIR_WARP:       // Amber Warm
                return Color.parseColor("#F59E0B");
            case Settings.PAIR_HYPEROS:
            default:
                return level <= 15 ? Color.parseColor("#F59E0B") : Color.parseColor("#34D399");
        }
    }

    private void resetSprings() {
        exitTriggered = false;
        // Critically-damped / slightly crisp OEM entry (no sloppy wobble)
        entrySpring.reset(0f, 1.4f, 1f, 210f, 24.5f);
        gaugeSpring.reset(0f, 0f, 1f, 76f, 17.5f);
    }

    public void start() {
        if (running) return;
        running = true;
        dismissed = false;
        startMs = SystemClock.uptimeMillis();
        lastFrameNs = 0L;
        elapsedSec = 0f;
        resetSprings();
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
        if (lastFrameNs == 0L) {
            lastFrameNs = frameTimeNanos;
        }
        float dt = (frameTimeNanos - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        dt = Math.max(0.001f, Math.min(0.033f, dt));

        long elapsed = SystemClock.uptimeMillis() - startMs;
        if (elapsed >= durationMs) {
            dismissNow();
            return;
        }

        elapsedSec = elapsed / 1000f;
        float progress = clamp01(elapsed / (float) durationMs);

        if (!exitTriggered && progress > 0.84f) {
            exitTriggered = true;
            entrySpring.setTarget(0.92f, 80f, 18.0f);
        }

        entrySpring.step(dt);
        gaugeSpring.step(dt);

        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long elapsed = SystemClock.uptimeMillis() - startMs;
        float progress = clamp01(elapsed / (float) durationMs);
        float d = getResources().getDisplayMetrics().density;

        float envIn = smootherstep(0f, 0.14f, progress);
        float envOut = 1f - smootherstep(0.80f, 1.0f, progress);
        float env = envIn * envOut;
        if (env <= 0.003f) return;

        if (dimBg) {
            drawCleanBackdrop(canvas, w, h, env);
        }

        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h - 108f * d;
        float entry = clamp01(entrySpring.pos);
        float gauge = clamp01(gaugeSpring.pos);
        float pctFraction = (level / 100f) * gauge;

        switch (style) {
            case Settings.PAIR_MAGSAFE:
                drawAppleMagSafe(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_HYPEROS:
                drawHyperOsCapsule(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_COLOROS:
                drawColorOsArc(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_NEON_CYBER:
                drawNothingOs(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_AURORA:
                drawOneUiMinimal(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_PLASMA:
                drawMonochromeOled(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_PIXEL:
                drawGooglePixel(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_LIQUID_GLASS:
                drawLiquidGlass(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_WARP:
                drawAmberWarm(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
            case Settings.PAIR_SONAR:
            default:
                drawMinimalLine(canvas, w, h, cx, cy, d, entry, pctFraction, env);
                break;
        }
    }

    // =========================================================================
    // CLEAN DARK TRANSLUCENT BACKDROP (ZERO RAINBOW SOUP)
    // =========================================================================
    private void drawCleanBackdrop(Canvas c, int w, int h, float env) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        if (style == Settings.PAIR_PLASMA) {
            // Monochrome OLED: pure true black
            paint.setColor(Color.argb(clamp255(Math.round(224f * env)), 0, 0, 0));
        } else {
            // Neutral dark obsidian translucent veil
            paint.setColor(Color.argb(clamp255(Math.round(168f * env)), 5, 6, 8));
        }
        c.drawRect(0f, 0f, w, h, paint);
    }

    // =========================================================================
    // 0. APPLE MAGSAFE — Crisp #30D158 ring + centered bolt + exact iOS % label
    // =========================================================================
    private void drawAppleMagSafe(Canvas c, int w, int h, float cx, float cy, float d,
                                  float entry, float pctFrac, float env) {
        if (wireless) {
            float scale = 0.88f + 0.12f * entry;
            float r = 92f * d * scale;
            float stroke = 11f * d;

            // Clean dark translucent circular well
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(clamp255(Math.round(140f * env)), 16, 18, 22));
            c.drawCircle(cx, cy, r + stroke * 0.65f, paint);

            // Subtle track ring
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(accentColor, 0.22f * env));
            c.drawCircle(cx, cy, r, paint);

            // Precision MagSafe green progress arc
            rect.set(cx - r, cy - r, cx + r, cy + r);
            paint.setColor(withAlpha(accentColor, 0.96f * env));
            c.drawArc(rect, -90f, Math.max(4f, 360f * pctFrac), false, paint);

            // Clean centered Apple-style bolt inside ring
            drawCleanBolt(c, cx, cy, 42f * d * scale, withAlpha(accentColor, env));

            // Exact iOS-style percentage label cleanly below ring
            drawExactPercent(c, cx, cy + r + 48f * d, d, 26f, env, false);
            drawSubtleWatts(c, cx, cy + r + 72f * d, d, env, withAlpha(Color.WHITE, 0.62f * env));
        } else {
            // Wired: clean bottom USB-C capsule pill rising gently
            float pillW = Math.min(w - 48f * d, 248f * d);
            float pillH = 58f * d;
            float y = h - 76f * d + (1f - entry) * 26f * d;
            rect.set(cx - pillW * 0.5f, y - pillH * 0.5f, cx + pillW * 0.5f, y + pillH * 0.5f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(clamp255(Math.round(220f * env)), 22, 24, 28));
            c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * d);
            paint.setColor(Color.argb(clamp255(Math.round(42f * env)), 255, 255, 255));
            c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

            // Left circular mini-ring + bolt
            float ringX = rect.left + 29f * d;
            float ringR = 14f * d;
            paint.setStrokeWidth(3f * d);
            paint.setColor(withAlpha(accentColor, 0.24f * env));
            c.drawCircle(ringX, y, ringR, paint);
            rect2.set(ringX - ringR, y - ringR, ringX + ringR, y + ringR);
            paint.setColor(withAlpha(accentColor, 0.98f * env));
            c.drawArc(rect2, -90f, Math.max(6f, 360f * pctFrac), false, paint);
            drawCleanBolt(c, ringX, y, 12f * d, withAlpha(accentColor, env));

            // Right text: percentage + watts
            drawInlinePillText(c, rect.left + 58f * d, rect.right - 20f * d, y, d, env, accentColor);
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.75f);
        }
    }

    // =========================================================================
    // 1. HYPEROS CAPSULE — Minimalist frosted pill capsule rising cleanly
    // =========================================================================
    private void drawHyperOsCapsule(Canvas c, int w, int h, float cx, float cy, float d,
                                    float entry, float pctFrac, float env) {
        float pillW = Math.min(w - 52f * d, wireless ? 228f * d : 264f * d);
        float pillH = wireless ? 96f * d : 66f * d;
        float y = wireless
                ? cy + (1f - entry) * 18f * d
                : h - 84f * d + (1f - entry) * 32f * d;

        rect.set(cx - pillW * 0.5f, y - pillH * 0.5f, cx + pillW * 0.5f, y + pillH * 0.5f);
        float r = wireless ? 28f * d : pillH * 0.5f;

        // Frosted dark surface
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                Color.argb(clamp255(Math.round(225f * env)), 34, 38, 46),
                Color.argb(clamp255(Math.round(232f * env)), 20, 23, 29),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, r, r, paint);
        paint.setShader(null);

        // Subtle frosted rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * d);
        paint.setColor(Color.argb(clamp255(Math.round(62f * env)), 255, 255, 255));
        c.drawRoundRect(rect, r, r, paint);

        if (wireless) {
            drawExactPercent(c, cx, y - 4f * d, d, 30f, env, false);
            // Sleek horizontal progress track inside capsule
            float barW = pillW - 44f * d;
            float barY = y + 18f * d;
            drawMinimalBar(c, cx - barW * 0.5f, barY, barW, 4f * d, pctFrac, accentColor, env);
            drawSubtleWatts(c, cx, y + 36f * d, d, env, Color.argb(clamp255(Math.round(160f * env)), 220, 226, 235));
        } else {
            // Wired capsule with crisp bar along bottom interior
            float barW = pillW - 44f * d;
            drawCleanBolt(c, rect.left + 26f * d, y - 4f * d, 16f * d, withAlpha(accentColor, env));
            drawInlinePillText(c, rect.left + 44f * d, rect.right - 22f * d, y - 4f * d, d, env, accentColor);
            drawMinimalBar(c, cx - barW * 0.5f, rect.bottom - 11f * d, barW, 3f * d, pctFrac, accentColor, env);
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.65f);
        }
    }

    // =========================================================================
    // 2. COLOROS / OXYGENOS — Minimalist emerald arc + crisp wattage readout
    // =========================================================================
    private void drawColorOsArc(Canvas c, int w, int h, float cx, float cy, float d,
                                float entry, float pctFrac, float env) {
        if (wireless) {
            float r = 88f * d * (0.90f + 0.10f * entry);
            float stroke = 4.5f * d;

            // Subtle dark backing circle
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(clamp255(Math.round(135f * env)), 12, 16, 15));
            c.drawCircle(cx, cy, r + 10f * d, paint);

            // Track
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(accentColor, 0.18f * env));
            c.drawCircle(cx, cy, r, paint);

            // Minimalist emerald arc
            rect.set(cx - r, cy - r, cx + r, cy + r);
            paint.setColor(withAlpha(accentColor, 0.96f * env));
            c.drawArc(rect, -90f, Math.max(4f, 360f * pctFrac), false, paint);

            drawCleanBolt(c, cx, cy - 32f * d, 18f * d, withAlpha(accentColor, env));
            drawExactPercent(c, cx, cy + 14f * d, d, 36f, env, false);
            drawSubtleWatts(c, cx, cy + 40f * d, d, env, withAlpha(accentColor, 0.88f * env));
        } else {
            // Wired: sleek open emerald arch anchored cleanly above bottom USB-C port
            float r = 112f * d * (0.92f + 0.08f * entry);
            float archCy = h + 18f * d;
            float stroke = 4f * d;

            rect.set(cx - r, archCy - r, cx + r, archCy + r);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(stroke);
            paint.setColor(withAlpha(accentColor, 0.18f * env));
            c.drawArc(rect, 210f, 120f, false, paint);

            paint.setColor(withAlpha(accentColor, 0.95f * env));
            c.drawArc(rect, 210f, Math.max(4f, 120f * pctFrac), false, paint);

            float textY = h - 76f * d + (1f - entry) * 14f * d;
            drawCleanBolt(c, cx, textY - 38f * d, 16f * d, withAlpha(accentColor, env));
            drawExactPercent(c, cx, textY, d, 32f, env, false);
            drawSubtleWatts(c, cx, textY + 24f * d, d, env, withAlpha(accentColor, 0.90f * env));
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.85f);
        }
    }

    // =========================================================================
    // 3. NOTHING OS — Dot-matrix battery bar & monochrome pixel percentage
    // =========================================================================
    private void drawNothingOs(Canvas c, int w, int h, float cx, float cy, float d,
                               float entry, float pctFrac, float env) {
        if (wireless) {
            // Centered 36-dot circular dot-matrix ring
            int totalDots = 36;
            int activeDots = Math.max(1, Math.round(totalDots * pctFrac));
            float r = 86f * d * (0.92f + 0.08f * entry);
            float dotR = 2.6f * d;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            for (int i = 0; i < totalDots; i++) {
                double ang = -Math.PI * 0.5 + (i / (double) totalDots) * Math.PI * 2.0;
                float x = cx + (float) Math.cos(ang) * r;
                float y = cy + (float) Math.sin(ang) * r;
                boolean on = i < activeDots;
                paint.setColor(withAlpha(accentColor, (on ? 0.95f : 0.18f) * env));
                c.drawCircle(x, y, on ? dotR : dotR * 0.78f, paint);
            }

            // Monochrome tabular percentage
            drawNothingMonoPercent(c, cx, cy + 10f * d, d, 34f, env);
            drawSubtleWatts(c, cx, cy + 36f * d, d, env, Color.argb(clamp255(Math.round(155f * env)), 255, 255, 255));
        } else {
            // Wired: clean bottom USB-C dot-matrix battery bar (20 crisp dots)
            float y = h - 78f * d + (1f - entry) * 20f * d;
            int totalDots = 20;
            int activeDots = Math.max(1, Math.round(totalDots * pctFrac));
            float spacing = 10.5f * d;
            float barW = (totalDots - 1) * spacing;
            float startX = cx - barW * 0.5f;
            float dotR = 2.4f * d;

            drawNothingMonoPercent(c, cx, y - 22f * d, d, 30f, env);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            for (int i = 0; i < totalDots; i++) {
                boolean on = i < activeDots;
                paint.setColor(withAlpha(accentColor, (on ? 0.96f : 0.20f) * env));
                c.drawCircle(startX + i * spacing, y + 4f * d, on ? dotR : dotR * 0.78f, paint);
            }

            drawSubtleWatts(c, cx, y + 28f * d, d, env, Color.argb(clamp255(Math.round(150f * env)), 255, 255, 255));
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.6f);
        }
    }

    private void drawNothingMonoPercent(Canvas c, float cx, float baselineY, float d, float sp, float env) {
        String label = displayLevel() + "%";
        monoPaint.setTextSize(sp * d);
        monoPaint.setColor(Color.argb(clamp255(Math.round(248f * env)), 255, 255, 255));
        c.drawText(label, cx, baselineY, monoPaint);
    }

    // =========================================================================
    // 4. ONE UI MINIMAL — Sleek ring & bottom USB-C soft light bar
    // =========================================================================
    private void drawOneUiMinimal(Canvas c, int w, int h, float cx, float cy, float d,
                                  float entry, float pctFrac, float env) {
        if (wireless) {
            float r = 84f * d * (0.90f + 0.10f * entry);
            float breath = 1f + 0.015f * (float) Math.sin(elapsedSec * 2.8f);
            float stroke = 3.2f * d;

            // Subtle halo under ring (single soft radial, restrained)
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(
                    cx, cy, r * 1.28f,
                    new int[] { Color.TRANSPARENT, withAlpha(accentColor, 0.10f * env), Color.TRANSPARENT },
                    new float[] { 0.62f, 0.80f, 1f },
                    Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r * 1.28f, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(stroke);
            paint.setColor(Color.argb(clamp255(Math.round(40f * env)), 255, 255, 255));
            c.drawCircle(cx, cy, r * breath, paint);

            rect.set(cx - r * breath, cy - r * breath, cx + r * breath, cy + r * breath);
            paint.setColor(withAlpha(accentColor, 0.94f * env));
            c.drawArc(rect, -90f, Math.max(4f, 360f * pctFrac), false, paint);

            drawExactPercent(c, cx, cy + 11f * d, d, 32f, env, false);
            drawSubtleWatts(c, cx, cy + 36f * d, d, env, Color.argb(clamp255(Math.round(170f * env)), 225, 235, 250));
        } else {
            // Wired: bottom USB-C soft light bar + clean One UI typography above it
            float barW = Math.min(w * 0.52f, 196f * d) * (0.75f + 0.25f * entry);
            float barY = h - 18f * d;

            // Soft feathered USB-C light bar
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(
                    cx - barW * 0.5f, barY, cx + barW * 0.5f, barY,
                    new int[] { Color.TRANSPARENT, withAlpha(accentColor, 0.92f * env), Color.TRANSPARENT },
                    new float[] { 0f, 0.5f, 1f },
                    Shader.TileMode.CLAMP));
            rect.set(cx - barW * 0.5f, barY - 2.2f * d, cx + barW * 0.5f, barY + 2.2f * d);
            c.drawRoundRect(rect, 2.2f * d, 2.2f * d, paint);
            paint.setShader(null);

            float textY = h - 72f * d + (1f - entry) * 16f * d;
            drawCleanBolt(c, cx, textY - 36f * d, 15f * d, withAlpha(accentColor, env));
            drawExactPercent(c, cx, textY, d, 30f, env, false);
            drawSubtleWatts(c, cx, textY + 22f * d, d, env, Color.argb(clamp255(Math.round(165f * env)), 225, 235, 250));
        }
    }

    // =========================================================================
    // 5. MONOCHROME OLED — Pure black + razor-thin white architectural ring
    // =========================================================================
    private void drawMonochromeOled(Canvas c, int w, int h, float cx, float cy, float d,
                                    float entry, float pctFrac, float env) {
        if (wireless) {
            float r = 88f * d * (0.94f + 0.06f * entry);
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeCap(Paint.Cap.BUTT);

            // Hairline architectural track
            paint.setStrokeWidth(1.0f * d);
            paint.setColor(Color.argb(clamp255(Math.round(48f * env)), 255, 255, 255));
            c.drawCircle(cx, cy, r, paint);

            // Razor-thin white progress ring
            paint.setStrokeWidth(1.6f * d);
            paint.setColor(Color.argb(clamp255(Math.round(245f * env)), 255, 255, 255));
            rect.set(cx - r, cy - r, cx + r, cy + r);
            c.drawArc(rect, -90f, Math.max(3f, 360f * pctFrac), false, paint);

            // Minimal 12 o'clock tick
            c.drawLine(cx, cy - r - 5f * d, cx, cy - r + 5f * d, paint);

            drawExactPercent(c, cx, cy + 12f * d, d, 34f, env, true);
            drawSubtleWatts(c, cx, cy + 38f * d, d, env, Color.argb(clamp255(Math.round(145f * env)), 255, 255, 255));
        } else {
            // Wired: pure architectural white hairline frame near bottom port
            float boxW = Math.min(w - 64f * d, 224f * d);
            float boxH = 54f * d;
            float y = h - 78f * d + (1f - entry) * 18f * d;
            rect.set(cx - boxW * 0.5f, y - boxH * 0.5f, cx + boxW * 0.5f, y + boxH * 0.5f);

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth(1.1f * d);
            paint.setColor(Color.argb(clamp255(Math.round(110f * env)), 255, 255, 255));
            c.drawRoundRect(rect, boxH * 0.5f, boxH * 0.5f, paint);

            drawInlinePillText(c, rect.left + 22f * d, rect.right - 22f * d, y, d, env, Color.WHITE);
            drawMinimalBar(c, cx - 44f * d, h - 18f * d, 88f * d, 1.5f * d, pctFrac, Color.WHITE, env);
        }
    }

    // =========================================================================
    // 6. GOOGLE PIXEL — Material You pill with subtle tonal surface elevation
    // =========================================================================
    private void drawGooglePixel(Canvas c, int w, int h, float cx, float cy, float d,
                                 float entry, float pctFrac, float env) {
        float pillW = Math.min(w - 56f * d, wireless ? 220f * d : 246f * d);
        float pillH = wireless ? 82f * d : 60f * d;
        float y = wireless
                ? cy + (1f - entry) * 14f * d
                : h - 82f * d + (1f - entry) * 24f * d;

        rect.set(cx - pillW * 0.5f, y - pillH * 0.5f, cx + pillW * 0.5f, y + pillH * 0.5f);
        float r = pillH * 0.5f;

        // Material You elevated tonal container (#1E222B)
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.argb(clamp255(Math.round(238f * env)), 30, 34, 43));
        c.drawRoundRect(rect, r, r, paint);

        // Subtle tonal outline
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.0f * d);
        paint.setColor(withAlpha(accentColor, 0.24f * env));
        c.drawRoundRect(rect, r, r, paint);

        if (wireless) {
            float ringX = rect.left + 41f * d;
            float ringR = 20f * d;
            paint.setStrokeWidth(3.5f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(withAlpha(accentColor, 0.20f * env));
            c.drawCircle(ringX, y, ringR, paint);

            rect2.set(ringX - ringR, y - ringR, ringX + ringR, y + ringR);
            paint.setColor(withAlpha(accentColor, 0.96f * env));
            c.drawArc(rect2, -90f, Math.max(6f, 360f * pctFrac), false, paint);
            drawCleanBolt(c, ringX, y, 16f * d, withAlpha(accentColor, env));

            drawInlinePillText(c, rect.left + 76f * d, rect.right - 22f * d, y, d, env, accentColor);
        } else {
            // Wired Material You pill with tonal progress fill on left
            float pad = 18f * d;
            float barW = pillW - pad * 2f;
            drawCleanBolt(c, rect.left + 26f * d, y - 5f * d, 15f * d, withAlpha(accentColor, env));
            drawInlinePillText(c, rect.left + 44f * d, rect.right - 20f * d, y - 5f * d, d, env, accentColor);
            drawMinimalBar(c, cx - barW * 0.5f, rect.bottom - 11f * d, barW, 3.2f * d, pctFrac, accentColor, env);
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.65f);
        }
    }

    // =========================================================================
    // 7. LIQUID GLASS — Frosted monochrome glass disc with white specular rim
    // =========================================================================
    private void drawLiquidGlass(Canvas c, int w, int h, float cx, float cy, float d,
                                 float entry, float pctFrac, float env) {
        if (wireless) {
            float r = 88f * d * (0.90f + 0.10f * entry);

            // Frosted monochrome glass disc fill
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(
                    cx - r, cy - r, cx + r, cy + r,
                    Color.argb(clamp255(Math.round(58f * env)), 255, 255, 255),
                    Color.argb(clamp255(Math.round(18f * env)), 255, 255, 255),
                    Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, paint);

            // Subtle top-left white specular rim
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f * d);
            paint.setShader(new LinearGradient(
                    cx - r, cy - r, cx + r, cy + r,
                    Color.argb(clamp255(Math.round(165f * env)), 255, 255, 255),
                    Color.argb(clamp255(Math.round(28f * env)), 255, 255, 255),
                    Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, paint);
            paint.setShader(null);

            // Crisp thin inner progress arc
            float ir = r - 8f * d;
            paint.setStrokeWidth(2.2f * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(Color.argb(clamp255(Math.round(220f * env)), 255, 255, 255));
            rect.set(cx - ir, cy - ir, cx + ir, cy + ir);
            c.drawArc(rect, -90f, Math.max(4f, 360f * pctFrac), false, paint);

            drawExactPercent(c, cx, cy + 11f * d, d, 32f, env, true);
            drawSubtleWatts(c, cx, cy + 36f * d, d, env, Color.argb(clamp255(Math.round(175f * env)), 245, 247, 250));
        } else {
            // Wired: frosted monochrome glass pill anchored near USB-C port
            float pillW = Math.min(w - 56f * d, 240f * d);
            float pillH = 58f * d;
            float y = h - 80f * d + (1f - entry) * 22f * d;
            rect.set(cx - pillW * 0.5f, y - pillH * 0.5f, cx + pillW * 0.5f, y + pillH * 0.5f);
            float r = pillH * 0.5f;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    Color.argb(clamp255(Math.round(62f * env)), 255, 255, 255),
                    Color.argb(clamp255(Math.round(20f * env)), 255, 255, 255),
                    Shader.TileMode.CLAMP));
            c.drawRoundRect(rect, r, r, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * d);
            paint.setShader(new LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    Color.argb(clamp255(Math.round(165f * env)), 255, 255, 255),
                    Color.argb(clamp255(Math.round(32f * env)), 255, 255, 255),
                    Shader.TileMode.CLAMP));
            c.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);

            drawCleanBolt(c, rect.left + 26f * d, y, 15f * d, Color.argb(clamp255(Math.round(235f * env)), 255, 255, 255));
            drawInlinePillText(c, rect.left + 46f * d, rect.right - 22f * d, y, d, env, Color.WHITE);
            drawPortTick(c, cx, h - 10f * d, d, Color.WHITE, env * 0.55f);
        }
    }

    // =========================================================================
    // 8. AMBER WARM — Warm minimal tungsten pill
    // =========================================================================
    private void drawAmberWarm(Canvas c, int w, int h, float cx, float cy, float d,
                               float entry, float pctFrac, float env) {
        int warmSurface = Color.rgb(26, 21, 16);
        int warmText = Color.rgb(254, 243, 199);

        float pillW = Math.min(w - 56f * d, wireless ? 216f * d : 244f * d);
        float pillH = wireless ? 88f * d : 60f * d;
        float y = wireless
                ? cy + (1f - entry) * 14f * d
                : h - 80f * d + (1f - entry) * 22f * d;
        rect.set(cx - pillW * 0.5f, y - pillH * 0.5f, cx + pillW * 0.5f, y + pillH * 0.5f);
        float r = pillH * 0.5f;

        // Warm dark tungsten pill surface
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(withAlpha(warmSurface, 0.92f * env));
        c.drawRoundRect(rect, r, r, paint);

        // Understated warm amber rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * d);
        paint.setColor(withAlpha(accentColor, 0.36f * env));
        c.drawRoundRect(rect, r, r, paint);

        if (wireless) {
            drawCleanBolt(c, cx, y - 24f * d, 14f * d, withAlpha(accentColor, env));
            drawExactPercent(c, cx, y + 8f * d, d, 28f, env, false);
            float barW = pillW - 56f * d;
            drawMinimalBar(c, cx - barW * 0.5f, y + 24f * d, barW, 2.8f * d, pctFrac, accentColor, env);
            drawSubtleWatts(c, cx, y + pillH * 0.5f + 22f * d, d, env, withAlpha(warmText, 0.72f * env));
        } else {
            drawCleanBolt(c, rect.left + 26f * d, y - 4f * d, 15f * d, withAlpha(accentColor, env));
            drawInlinePillText(c, rect.left + 44f * d, rect.right - 22f * d, y - 4f * d, d, env, accentColor);
            float barW = pillW - 44f * d;
            drawMinimalBar(c, cx - barW * 0.5f, rect.bottom - 10f * d, barW, 2.6f * d, pctFrac, accentColor, env);
            drawPortTick(c, cx, h - 10f * d, d, accentColor, env * 0.72f);
        }
    }

    // =========================================================================
    // 9. MINIMAL LINE — Single ultra-thin progress hairline across bottom/center
    // =========================================================================
    private void drawMinimalLine(Canvas c, int w, int h, float cx, float cy, float d,
                                 float entry, float pctFrac, float env) {
        float lineW = Math.min(w - 72f * d, 240f * d) * (0.82f + 0.18f * entry);
        float y = wireless ? cy : h - 56f * d;

        drawExactPercent(c, cx, y - 16f * d, d, 28f, env, true);
        drawMinimalBar(c, cx - lineW * 0.5f, y, lineW, 2.0f * d, pctFrac, accentColor, env);
        drawSubtleWatts(c, cx, y + 22f * d, d, env, Color.argb(clamp255(Math.round(150f * env)), 240, 242, 245));
    }

    // =========================================================================
    // SHARED PRECISION PRIMITIVES
    // =========================================================================

    private void drawMinimalBar(Canvas c, float x, float y, float width, float height,
                                float frac, int col, float env) {
        float rad = height * 0.5f;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.argb(clamp255(Math.round(38f * env)), 255, 255, 255));
        rect2.set(x, y - rad, x + width, y + rad);
        c.drawRoundRect(rect2, rad, rad, paint);

        float fillW = Math.max(height, width * clamp01(frac));
        paint.setColor(withAlpha(col, 0.94f * env));
        rect2.set(x, y - rad, x + fillW, y + rad);
        c.drawRoundRect(rect2, rad, rad, paint);
    }

    private void drawPortTick(Canvas c, float cx, float y, float d, int col, float alpha) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(withAlpha(col, alpha));
        rect2.set(cx - 18f * d, y - 1.5f * d, cx + 18f * d, y + 1.5f * d);
        c.drawRoundRect(rect2, 1.5f * d, 1.5f * d, paint);
    }

    private void drawCleanBolt(Canvas c, float cx, float cy, float size, int color) {
        if (size <= 1f) return;
        float halfH = size * 0.5f;
        float halfW = size * 0.34f;
        boltPath.reset();
        boltPath.moveTo(cx + halfW * 0.16f, cy - halfH);
        boltPath.lineTo(cx - halfW * 0.92f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.04f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.18f, cy + halfH);
        boltPath.lineTo(cx + halfW * 0.92f, cy - halfH * 0.10f);
        boltPath.lineTo(cx + halfW * 0.04f, cy - halfH * 0.10f);
        boltPath.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(color);
        c.drawPath(boltPath, paint);
    }

    private void drawExactPercent(Canvas c, float cx, float baselineY, float d, float sp,
                                  float env, boolean lightWeight) {
        String numStr = String.valueOf(displayLevel());
        float pctPx = sp * d;
        float signPx = pctPx * 0.54f;

        textPaint.setTypeface(lightWeight ? lightTf : medTf);
        textPaint.setTextSize(pctPx);
        textPaint.setColor(Color.argb(clamp255(Math.round(248f * env)), 255, 255, 255));

        pctSignPaint.setTextSize(signPx);
        pctSignPaint.setColor(Color.argb(clamp255(Math.round(205f * env)), 255, 255, 255));

        float numW = textPaint.measureText(numStr);
        float signW = pctSignPaint.measureText("%");
        float numCenterX = cx - signW * 0.5f;

        c.drawText(numStr, numCenterX, baselineY, textPaint);
        c.drawText("%", numCenterX + numW * 0.5f + 2f * d, baselineY - pctPx * 0.04f, pctSignPaint);
    }

    private void drawInlinePillText(Canvas c, float leftX, float rightX, float centerY,
                                    float d, float env, int badgeColor) {
        String pctStr = displayLevel() + "%";
        textPaint.setTypeface(medTf);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(19f * d);
        textPaint.setColor(Color.argb(clamp255(Math.round(248f * env)), 255, 255, 255));
        float pctBaseline = centerY + 6.5f * d;
        c.drawText(pctStr, leftX, pctBaseline, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.RIGHT);
            subTextPaint.setTextSize(11.5f * d);
            subTextPaint.setColor(withAlpha(badgeColor, 0.88f * env));
            c.drawText(powerLabel, rightX, centerY + 4.2f * d, subTextPaint);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawSubtleWatts(Canvas c, float cx, float baselineY, float d, float env, int color) {
        if (!showWatts || powerLabel == null || powerLabel.isEmpty()) return;
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        subTextPaint.setTextSize(11.5f * d);
        subTextPaint.setColor(color);
        c.drawText(powerLabel, cx, baselineY, subTextPaint);
    }

    private int displayLevel() {
        float countP = clamp01(gaugeSpring.pos);
        int start = Math.max(0, level - Math.min(level, 10));
        return Math.min(level, start + Math.round((level - start) * countP));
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

    private static float smootherstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / Math.max(0.0001f, e1 - e0));
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static int clamp255(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int withAlpha(int color, float alpha01) {
        int a = clamp255(Math.round(clamp01(alpha01) * 255f));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }
}
