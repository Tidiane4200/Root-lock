package dev.flexy.volumeflow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

public final class VolumeOverlayView extends View implements Choreographer.FrameCallback {
    private final AudioManager audioManager;
    private final boolean previewMode;
    private final Runnable onDismiss;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Settings cfg;
    private int streamType = AudioManager.STREAM_MUSIC;
    private int maxVolume = 15;
    private int currentVolume = 8;

    private float targetFraction = 0.5f;
    private float displayFraction = 0.5f;
    private float fractionVel = 0f;

    private float appear = 0f;
    private float appearVel = 0f;
    private boolean dismissing = false;
    private boolean running = false;
    private boolean dragging = false;
    private float stretchBias = 0f;
    private long lastFrameNs = 0L;
    private float animPhase = 0f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pillRect = new RectF();
    private final RectF fillRect = new RectF();
    private final Path clipPath = new Path();
    private final Path speakerPath = new Path();
    private final RectF arcRect = new RectF();

    private final Runnable autoDismissTask = this::dismiss;

    public VolumeOverlayView(Context context, Settings cfg, int streamType,
                             int level, int maxLevel, boolean previewMode, Runnable onDismiss) {
        super(context);
        this.cfg = cfg != null ? cfg : new Settings();
        this.audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        this.previewMode = previewMode;
        this.onDismiss = onDismiss;
        this.streamType = streamType;
        this.maxVolume = Math.max(1, maxLevel);
        this.currentVolume = clampInt(level, 0, this.maxVolume);
        this.targetFraction = this.currentVolume / (float) this.maxVolume;
        this.displayFraction = this.targetFraction;

        setWillNotDraw(false);
        strokePaint.setStyle(Paint.Style.STROKE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public boolean isHorizontal() {
        return cfg.style == Settings.STYLE_MINIMAL_TOP;
    }

    public int getPreferredWidthPx() {
        return isHorizontal() ? dp(268) : dp(76);
    }

    public int getPreferredHeightPx() {
        return isHorizontal() ? dp(68) : dp(248);
    }

    public void updateVolume(int streamType, int level, int maxLevel, Settings newCfg) {
        if (newCfg != null) this.cfg = newCfg;
        this.streamType = streamType;
        this.maxVolume = Math.max(1, maxLevel);
        int clamped = clampInt(level, 0, this.maxVolume);
        if (clamped == this.maxVolume && level >= this.maxVolume) {
            stretchBias = Math.min(1f, stretchBias + 0.55f);
            fractionVel = Math.max(fractionVel, 0.85f);
        } else if (clamped == 0 && level <= 0) {
            stretchBias = Math.max(-1f, stretchBias - 0.55f);
            fractionVel = Math.min(fractionVel, -0.85f);
        }
        this.currentVolume = clamped;
        this.targetFraction = clamped / (float) this.maxVolume;
        this.dismissing = false;
        scheduleAutoDismiss();
        ensureRunning();
    }

    public void start() {
        dismissing = false;
        scheduleAutoDismiss();
        ensureRunning();
    }

    public void dismiss() {
        if (dismissing) return;
        dismissing = true;
        handler.removeCallbacks(autoDismissTask);
        ensureRunning();
    }

    private void scheduleAutoDismiss() {
        handler.removeCallbacks(autoDismissTask);
        if (!dragging) {
            handler.postDelayed(autoDismissTask, Math.max(1200, cfg.timeoutMs));
        }
    }

    private void ensureRunning() {
        if (!running) {
            running = true;
            lastFrameNs = 0L;
            Choreographer.getInstance().postFrameCallback(this);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        running = false;
        handler.removeCallbacks(autoDismissTask);
        try {
            Choreographer.getInstance().removeFrameCallback(this);
        } catch (Throwable ignored) {
        }
    }

    public boolean isDismissing() {
        return dismissing;
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) return;
        float dt = lastFrameNs == 0L ? (1f / 120f) : (frameTimeNanos - lastFrameNs) / 1_000_000_000f;
        lastFrameNs = frameTimeNanos;
        dt = Math.max(0.002f, Math.min(0.033f, dt));
        animPhase += dt;

        // 2x sub-stepped spring integration for guaranteed stability at low fps
        float subDt = dt * 0.5f;
        float kVol = dragging ? 420f : 260f;
        float dVol = dragging ? 32f : 22f;
        float targetAppear = dismissing ? 0f : 1f;
        float kApp = dismissing ? 220f : 280f;
        float dApp = dismissing ? 26f : 23f;

        for (int s = 0; s < 2; s++) {
            float accVol = (targetFraction - displayFraction) * kVol - fractionVel * dVol;
            fractionVel = Math.max(-18f, Math.min(18f, fractionVel + accVol * subDt));
            displayFraction += fractionVel * subDt;
            if (displayFraction < -0.06f) displayFraction = -0.06f;
            if (displayFraction > 1.06f) displayFraction = 1.06f;

            float accApp = (targetAppear - appear) * kApp - appearVel * dApp;
            appearVel = Math.max(-18f, Math.min(18f, appearVel + accApp * subDt));
            appear += appearVel * subDt;
        }

        // Relax stretch bias
        stretchBias *= (float) Math.exp(-10f * dt);

        invalidate();

        if (dismissing && appear <= 0.015f) {
            running = false;
            appear = 0f;
            if (onDismiss != null) {
                onDismiss.run();
            }
            return;
        }

        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (dismissing) return false;
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        if (action == MotionEvent.ACTION_DOWN) {
            float slop = dp(12);
            if (x >= pillRect.left - slop && x <= pillRect.right + slop
                    && y >= pillRect.top - slop && y <= pillRect.bottom + slop) {
                dragging = true;
                handler.removeCallbacks(autoDismissTask);
                applyTouchPosition(x, y);
                return true;
            }
            if (previewMode) {
                dismiss();
                return true;
            }
            return false;
        } else if (action == MotionEvent.ACTION_MOVE && dragging) {
            applyTouchPosition(x, y);
            return true;
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                dragging = false;
                scheduleAutoDismiss();
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    private void applyTouchPosition(float x, float y) {
        float frac;
        if (isHorizontal()) {
            float start = pillRect.left + dp(44);
            float end = pillRect.right - (cfg.showPercent ? dp(44) : dp(16));
            float span = Math.max(1f, end - start);
            frac = (x - start) / span;
        } else {
            float top = pillRect.top + dp(12);
            float bottom = pillRect.bottom - dp(12);
            float span = Math.max(1f, bottom - top);
            frac = 1f - ((y - top) / span);
        }
        if (frac > 1f) {
            stretchBias = Math.min(1f, (frac - 1f) * 2f);
            frac = 1f;
        } else if (frac < 0f) {
            stretchBias = Math.max(-1f, frac * 2f);
            frac = 0f;
        }
        targetFraction = frac;
        int newVol = Math.round(frac * maxVolume);
        if (newVol != currentVolume) {
            currentVolume = newVol;
            if (!previewMode && audioManager != null) {
                try {
                    audioManager.setStreamVolume(streamType, newVol, 0);
                } catch (Throwable ignored) {
                }
            }
        }
        ensureRunning();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float a = Math.max(0f, Math.min(1f, appear));
        if (a <= 0.005f) return;

        canvas.save();
        float slideOffset = (1f - a) * dp(24);
        if (isHorizontal()) {
            canvas.translate(0f, -slideOffset);
        } else {
            float dir = (cfg.side == Settings.SIDE_LEFT) ? -1f : 1f;
            canvas.translate(dir * slideOffset, 0f);
        }

        float scale = 0.90f + 0.10f * a;
        float elasticY = (cfg.style == Settings.STYLE_HYPEROS_PILL && !isHorizontal())
                ? (1f + Math.abs(stretchBias) * 0.06f) : 1f;
        float elasticX = (cfg.style == Settings.STYLE_HYPEROS_PILL && !isHorizontal())
                ? (1f - Math.abs(stretchBias) * 0.04f) : 1f;
        canvas.scale(scale * elasticX, scale * elasticY, w * 0.5f, h * 0.5f);

        int layerAlpha = Math.round(a * 255f);
        if (isHorizontal()) {
            drawMinimalTopBar(canvas, w, h, layerAlpha);
        } else {
            drawVerticalPill(canvas, w, h, layerAlpha);
        }
        canvas.restore();
    }

    private void drawMinimalTopBar(Canvas canvas, int w, int h, int alpha) {
        float padX = dp(10);
        float barH = dp(44);
        float top = (h - barH) * 0.5f;
        pillRect.set(padX, top, w - padX, top + barH);
        float radius = barH * 0.5f;

        // Shadow + Glass background
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(applyAlpha(Color.parseColor("#E6141822"), alpha));
        canvas.drawRoundRect(pillRect, radius, radius, paint);

        // Rim border
        strokePaint.setShader(null);
        strokePaint.setStrokeWidth(dpF(1.1f));
        strokePaint.setColor(applyAlpha(Color.parseColor("#44FFFFFF"), alpha));
        canvas.drawRoundRect(pillRect, radius, radius, strokePaint);

        // Speaker icon on left
        float iconCx = pillRect.left + dp(22);
        float iconCy = pillRect.centerY();
        drawSpeakerIcon(canvas, iconCx, iconCy, dpF(8.5f),
                applyAlpha(Color.WHITE, alpha), displayFraction);

        // Progress track
        float trackLeft = pillRect.left + dp(42);
        float trackRight = pillRect.right - (cfg.showPercent ? dp(46) : dp(16));
        float trackH = dpF(8f);
        float trackTop = pillRect.centerY() - trackH * 0.5f;
        fillRect.set(trackLeft, trackTop, trackRight, trackTop + trackH);
        paint.setColor(applyAlpha(Color.parseColor("#33FFFFFF"), alpha));
        canvas.drawRoundRect(fillRect, trackH * 0.5f, trackH * 0.5f, paint);

        // Progress fill
        float frac = Math.max(0f, Math.min(1f, displayFraction));
        float fillW = Math.max(trackH, (trackRight - trackLeft) * frac);
        if (frac > 0.005f) {
            fillRect.set(trackLeft, trackTop, trackLeft + fillW, trackTop + trackH);
            paint.setShader(new LinearGradient(
                    fillRect.left, 0f, fillRect.right, 0f,
                    applyAlpha(Color.parseColor("#38BDF8"), alpha),
                    applyAlpha(Color.parseColor("#FFFFFF"), alpha),
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(fillRect, trackH * 0.5f, trackH * 0.5f, paint);
            paint.setShader(null);
        }

        // Percentage on right
        if (cfg.showPercent) {
            int pct = Math.round(Math.max(0f, Math.min(1f, targetFraction)) * 100f);
            textPaint.setColor(applyAlpha(Color.parseColor("#E6F1FF"), alpha));
            textPaint.setTextSize(dpF(12f));
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float ty = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(pct + "%", pillRect.right - dp(24), ty, textPaint);
        }
    }

    private void drawVerticalPill(Canvas canvas, int w, int h, int alpha) {
        float pillW = (cfg.style == Settings.STYLE_HYPEROS_PILL) ? dpF(54f) : dpF(56f);
        float pillH = h - dp(20);
        float left = (w - pillW) * 0.5f;
        float top = dp(10) - stretchBias * dp(6);
        pillRect.set(left, top, left + pillW, top + pillH);
        float radius = (cfg.style == Settings.STYLE_NOTHING_MATRIX) ? dpF(18f) : pillW * 0.5f;
        float frac = Math.max(0f, Math.min(1f, displayFraction));

        // 1. Outer Glow for Neon Cyber
        if (cfg.style == Settings.STYLE_NEON_CYBER) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(animPhase * 5.0f);
            strokePaint.setShader(new LinearGradient(
                    pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                    applyAlpha(Color.parseColor("#00F5FF"), Math.round(alpha * 0.45f * pulse)),
                    applyAlpha(Color.parseColor("#FF2E93"), Math.round(alpha * 0.45f * pulse)),
                    Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(dpF(7f));
            canvas.drawRoundRect(pillRect, radius, radius, strokePaint);
            strokePaint.setShader(null);
        }

        // 2. Background capsule
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        int bgColor;
        switch (cfg.style) {
            case Settings.STYLE_LIQUID_GLASS:
                bgColor = Color.parseColor("#661B2332");
                break;
            case Settings.STYLE_HYPEROS_PILL:
                bgColor = Color.parseColor("#EB151820");
                break;
            case Settings.STYLE_NOTHING_MATRIX:
                bgColor = Color.parseColor("#F0101114");
                break;
            case Settings.STYLE_NEON_CYBER:
                bgColor = Color.parseColor("#E80B0F1A");
                break;
            case Settings.STYLE_SAMSUNG_GLASS:
            default:
                bgColor = Color.parseColor("#CC161C29");
                break;
        }
        paint.setColor(applyAlpha(bgColor, alpha));
        canvas.drawRoundRect(pillRect, radius, radius, paint);

        // 3. Clipped inner fill
        canvas.save();
        clipPath.reset();
        clipPath.addRoundRect(pillRect, radius, radius, Path.Direction.CW);
        canvas.clipPath(clipPath);

        if (cfg.style == Settings.STYLE_NOTHING_MATRIX) {
            drawMatrixFill(canvas, frac, alpha);
        } else {
            float fillTop = pillRect.bottom - pillRect.height() * frac;
            fillRect.set(pillRect.left, fillTop, pillRect.right, pillRect.bottom);
            if (frac > 0.005f) {
                if (cfg.style == Settings.STYLE_LIQUID_GLASS) {
                    paint.setShader(new LinearGradient(
                            pillRect.left, fillTop, pillRect.right, pillRect.bottom,
                            applyAlpha(Color.parseColor("#F2FFFFFF"), alpha),
                            applyAlpha(Color.parseColor("#CCBEEBFF"), alpha),
                            Shader.TileMode.CLAMP));
                } else if (cfg.style == Settings.STYLE_HYPEROS_PILL) {
                    paint.setShader(new LinearGradient(
                            0f, fillTop, 0f, pillRect.bottom,
                            applyAlpha(Color.parseColor("#FFFFFFFF"), alpha),
                            applyAlpha(Color.parseColor("#FFE2E8F0"), alpha),
                            Shader.TileMode.CLAMP));
                } else if (cfg.style == Settings.STYLE_NEON_CYBER) {
                    paint.setShader(new LinearGradient(
                            0f, fillTop, 0f, pillRect.bottom,
                            applyAlpha(Color.parseColor("#FF00F5FF"), alpha),
                            applyAlpha(Color.parseColor("#FFFF2E93"), alpha),
                            Shader.TileMode.CLAMP));
                } else {
                    // Samsung Glass+
                    paint.setShader(new LinearGradient(
                            0f, fillTop, 0f, pillRect.bottom,
                            applyAlpha(Color.parseColor("#FF60A5FA"), alpha),
                            applyAlpha(Color.parseColor("#FF3B82F6"), alpha),
                            Shader.TileMode.CLAMP));
                }
                canvas.drawRect(fillRect, paint);
                paint.setShader(null);

                // Specular glass highlight at liquid meniscus
                if (cfg.style == Settings.STYLE_LIQUID_GLASS || cfg.style == Settings.STYLE_SAMSUNG_GLASS) {
                    paint.setColor(applyAlpha(Color.parseColor("#88FFFFFF"), alpha));
                    canvas.drawRect(pillRect.left, fillTop, pillRect.right, fillTop + dpF(2.2f), paint);
                }
            }

            // Glass vertical sheen for Liquid Glass
            if (cfg.style == Settings.STYLE_LIQUID_GLASS) {
                paint.setShader(new LinearGradient(
                        pillRect.left, pillRect.top, pillRect.left + pillRect.width() * 0.45f, pillRect.top,
                        applyAlpha(Color.parseColor("#40FFFFFF"), alpha),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP));
                canvas.drawRect(pillRect, paint);
                paint.setShader(null);
            }
        }
        canvas.restore();

        // 4. Capsule border
        if (cfg.style == Settings.STYLE_NEON_CYBER) {
            strokePaint.setShader(new LinearGradient(
                    pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                    applyAlpha(Color.parseColor("#FF00F5FF"), alpha),
                    applyAlpha(Color.parseColor("#FFFF2E93"), alpha),
                    Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(dpF(1.8f));
        } else if (cfg.style == Settings.STYLE_LIQUID_GLASS) {
            strokePaint.setShader(new LinearGradient(
                    pillRect.left, pillRect.top, pillRect.right, pillRect.bottom,
                    applyAlpha(Color.parseColor("#99FFFFFF"), alpha),
                    applyAlpha(Color.parseColor("#33FFFFFF"), alpha),
                    Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(dpF(1.4f));
        } else if (cfg.style == Settings.STYLE_NOTHING_MATRIX) {
            strokePaint.setShader(null);
            strokePaint.setColor(applyAlpha(Color.parseColor("#44FFFFFF"), alpha));
            strokePaint.setStrokeWidth(dpF(1.2f));
        } else {
            strokePaint.setShader(null);
            strokePaint.setColor(applyAlpha(Color.parseColor("#40FFFFFF"), alpha));
            strokePaint.setStrokeWidth(dpF(1.1f));
        }
        canvas.drawRoundRect(pillRect, radius, radius, strokePaint);
        strokePaint.setShader(null);

        // 5. Speaker icon near bottom of pill
        boolean lightFillUnderIcon = frac > 0.14f
                && (cfg.style == Settings.STYLE_LIQUID_GLASS || cfg.style == Settings.STYLE_HYPEROS_PILL);
        int iconColor = lightFillUnderIcon
                ? applyAlpha(Color.parseColor("#FF121620"), alpha)
                : applyAlpha(Color.WHITE, alpha);
        drawSpeakerIcon(canvas, pillRect.centerX(), pillRect.bottom - dp(22), dpF(8.5f), iconColor, frac);

        // 6. Optional percentage near top of pill
        if (cfg.showPercent) {
            int pct = Math.round(Math.max(0f, Math.min(1f, targetFraction)) * 100f);
            boolean lightFillUnderText = frac > 0.86f
                    && (cfg.style == Settings.STYLE_LIQUID_GLASS || cfg.style == Settings.STYLE_HYPEROS_PILL);
            int txtColor = lightFillUnderText
                    ? applyAlpha(Color.parseColor("#FF121620"), alpha)
                    : applyAlpha(Color.WHITE, alpha);
            textPaint.setColor(txtColor);
            textPaint.setTextSize(dpF(11.5f));
            canvas.drawText(pct + "%", pillRect.centerX(), pillRect.top + dp(22), textPaint);
        }
    }

    private void drawMatrixFill(Canvas canvas, float frac, int alpha) {
        int cols = 4;
        int rows = 14;
        float padX = dpF(11f);
        float topArea = cfg.showPercent ? dpF(34f) : dpF(16f);
        float botArea = dpF(40f);
        float gridW = pillRect.width() - padX * 2f;
        float gridH = pillRect.height() - topArea - botArea;
        if (gridH <= 0f) return;

        float stepX = gridW / Math.max(1, cols - 1);
        float stepY = gridH / Math.max(1, rows - 1);
        float dotR = dpF(2.8f);
        int litRows = Math.round(frac * rows);

        for (int r = 0; r < rows; r++) {
            int rowFromBottom = rows - 1 - r;
            boolean lit = rowFromBottom < litRows;
            boolean highZone = rowFromBottom >= rows - 2;
            int dotColor;
            if (lit) {
                dotColor = highZone ? Color.parseColor("#FFEF4444") : Color.WHITE;
            } else {
                dotColor = Color.parseColor("#2AFFFFFF");
            }
            paint.setColor(applyAlpha(dotColor, alpha));
            float cy = pillRect.top + topArea + r * stepY;
            for (int c = 0; c < cols; c++) {
                float cx = pillRect.left + padX + c * stepX;
                canvas.drawCircle(cx, cy, dotR, paint);
            }
        }
    }

    private void drawSpeakerIcon(Canvas canvas, float cx, float cy, float r, int color, float frac) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);

        speakerPath.reset();
        float x0 = cx - r * 0.95f;
        float x1 = cx - r * 0.42f;
        float x2 = cx + r * 0.12f;
        speakerPath.moveTo(x0, cy - r * 0.36f);
        speakerPath.lineTo(x1, cy - r * 0.36f);
        speakerPath.lineTo(x2, cy - r * 0.82f);
        speakerPath.lineTo(x2, cy + r * 0.82f);
        speakerPath.lineTo(x1, cy + r * 0.36f);
        speakerPath.lineTo(x0, cy + r * 0.36f);
        speakerPath.close();
        canvas.drawPath(speakerPath, paint);

        strokePaint.setShader(null);
        strokePaint.setColor(color);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeWidth(dpF(1.7f));

        if (frac <= 0.01f) {
            // Muted X
            float mx = cx + r * 0.58f;
            float d = r * 0.32f;
            canvas.drawLine(mx - d, cy - d, mx + d, cy + d, strokePaint);
            canvas.drawLine(mx + d, cy - d, mx - d, cy + d, strokePaint);
        } else {
            // Sound wave 1
            float w1 = r * 0.48f;
            arcRect.set(x2 - w1 * 0.5f, cy - w1, x2 + w1 * 1.1f, cy + w1);
            canvas.drawArc(arcRect, -48f, 96f, false, strokePaint);
            if (frac > 0.48f) {
                float w2 = r * 0.84f;
                arcRect.set(x2 - w2 * 0.45f, cy - w2, x2 + w2 * 1.05f, cy + w2);
                canvas.drawArc(arcRect, -50f, 100f, false, strokePaint);
            }
        }
    }

    private static int applyAlpha(int color, int alpha) {
        int a = (Color.alpha(color) * alpha) / 255;
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private float dpF(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
