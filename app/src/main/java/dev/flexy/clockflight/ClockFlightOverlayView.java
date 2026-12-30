package dev.flexy.clockflight;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Choreographer;
import android.view.View;

public final class ClockFlightOverlayView extends View {
    private Bitmap clockBitmap;
    private final RectF startRect;
    private final RectF endRect;
    private final Settings cfg;
    private final Runnable onFinished;

    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Matrix drawMatrix = new Matrix();
    private final Camera camera = new Camera();
    private final Matrix cameraMatrix = new Matrix();

    private boolean running = false;
    private boolean finished = false;
    private boolean bitmapRecycled = false;

    private long startNanos = 0L;
    private long lastNanos = 0L;

    private float springPos = 0f;
    private float springVel = 0f;
    private float elapsedSec = 0f;
    private float durationSec = 0.48f;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!running || finished) return;
            if (startNanos == 0L) {
                startNanos = frameTimeNanos;
                lastNanos = frameTimeNanos;
                invalidate();
                Choreographer.getInstance().postFrameCallback(this);
                return;
            }

            float dt = (frameTimeNanos - lastNanos) * 1e-9f;
            lastNanos = frameTimeNanos;
            if (dt < 0.001f) dt = 0.001f;
            else if (dt > 0.033f) dt = 0.033f;

            elapsedSec += dt;
            stepPhysics(dt);
            invalidate();

            if (elapsedSec >= durationSec) {
                finishOnce();
            } else {
                Choreographer.getInstance().postFrameCallback(this);
            }
        }
    };

    public ClockFlightOverlayView(Context ctx, Bitmap clockBitmap, RectF startRect,
                                  RectF endRect, Settings cfg, Runnable onFinished) {
        super(ctx);
        this.clockBitmap = clockBitmap;
        this.startRect = new RectF(startRect);
        this.endRect = new RectF(endRect);
        this.cfg = cfg != null ? cfg : new Settings();
        this.onFinished = onFinished;
        this.durationSec = Math.max(0.26f, Math.min(0.85f, this.cfg.durationMs / 1000f));
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
    }

    public void start() {
        if (running || finished) return;
        running = true;
        startNanos = 0L;
        lastNanos = 0L;
        springPos = 0f;
        springVel = 0f;
        elapsedSec = 0f;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void stepPhysics(float dt) {
        float timeScale = 0.48f / Math.max(0.26f, durationSec);
        float omega;
        float zeta;
        switch (cfg.style) {
            case Settings.STYLE_IOS_SPRING:
                omega = 14.5f * timeScale;
                zeta = 0.92f;
                break;
            case Settings.STYLE_HYPEROS_ZOOM:
                omega = 15.4f * timeScale;
                zeta = 0.72f;
                break;
            case Settings.STYLE_ORIGAMI_3D:
                omega = 12.8f * timeScale;
                zeta = 0.82f;
                break;
            case Settings.STYLE_COLOROS_ARC:
            default:
                omega = 12.4f * timeScale;
                zeta = 0.86f;
                break;
        }

        // 2x sub-stepped damped spring integration
        float subDt = dt * 0.5f;
        float stiffness = omega * omega;
        float damping = 2f * zeta * omega;
        for (int i = 0; i < 2; i++) {
            float disp = springPos - 1f;
            float accel = -stiffness * disp - damping * springVel;
            springVel += accel * subDt;
            springPos += springVel * subDt;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (clockBitmap == null || clockBitmap.isRecycled()) return;
        int vw = getWidth();
        int vh = getHeight();
        if (vw <= 0 || vh <= 0) return;

        float u = Math.max(0f, Math.min(1f, elapsedSec / durationSec));
        float p = springPos;
        float pClamped = Math.max(0f, Math.min(1f, p));

        float startCx = startRect.centerX();
        float startCy = startRect.centerY();
        float endCx = endRect.centerX();
        float endCy = endRect.centerY();

        float cx = startCx + (endCx - startCx) * p;
        float cy = startCy + (endCy - startCy) * p;

        // Parabolic arc lift
        float arcBase = (cfg.arcHeight / 100f) * Math.min(vw, vh) * 0.18f;
        float arcMult;
        switch (cfg.style) {
            case Settings.STYLE_IOS_SPRING:
                arcMult = 0.30f;
                break;
            case Settings.STYLE_HYPEROS_ZOOM:
                arcMult = 0.65f;
                break;
            case Settings.STYLE_ORIGAMI_3D:
                arcMult = 1.05f;
                break;
            case Settings.STYLE_COLOROS_ARC:
            default:
                arcMult = 1.0f;
                break;
        }
        float arcSine = (float) Math.sin(Math.PI * pClamped);
        cy -= arcBase * arcMult * arcSine;

        // Interpolated width & height
        float curW = startRect.width() + (endRect.width() - startRect.width()) * p;
        float curH = startRect.height() + (endRect.height() - startRect.height()) * p;

        // Style-specific depth/breathing scale modulation
        float extraScale = 1f;
        if (cfg.style == Settings.STYLE_HYPEROS_ZOOM) {
            extraScale = 1f + 0.13f * (float) Math.sin(Math.PI * u);
        } else if (cfg.style == Settings.STYLE_COLOROS_ARC) {
            extraScale = 1f + 0.045f * (float) Math.sin(Math.PI * u);
        } else if (cfg.style == Settings.STYLE_ORIGAMI_3D) {
            extraScale = 1f + 0.06f * (float) Math.sin(Math.PI * u);
        }

        curW = Math.max(4f, curW * extraScale);
        curH = Math.max(4f, curH * extraScale);

        // Smooth quintic crossfade out over 0.72..1.00
        float alpha = 1f;
        if (u > 0.72f) {
            float t = (u - 0.72f) / 0.28f;
            t = Math.max(0f, Math.min(1f, t));
            float quintic = t * t * t * (t * (t * 6f - 15f) + 10f);
            alpha = 1f - quintic;
        }
        int alphaInt = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        if (alphaInt <= 0) return;
        bmpPaint.setAlpha(alphaInt);

        float bw = Math.max(1f, clockBitmap.getWidth());
        float bh = Math.max(1f, clockBitmap.getHeight());
        float sx = curW / bw;
        float sy = curH / bh;

        drawMatrix.reset();
        drawMatrix.postTranslate(-bw * 0.5f, -bh * 0.5f);
        drawMatrix.postScale(sx, sy);

        if (cfg.style == Settings.STYLE_ORIGAMI_3D) {
            float env = (float) Math.sin(Math.PI * u);
            float dx = endCx - startCx;
            float dy = endCy - startCy;
            float tiltX = (dy >= 0f ? -14f : 14f) * env;
            float tiltY = Math.max(-12f, Math.min(12f, (dx / Math.max(1f, vw)) * 28f)) * env;

            camera.save();
            camera.setLocation(0f, 0f, -12f);
            camera.rotateX(tiltX);
            camera.rotateY(tiltY);
            camera.getMatrix(cameraMatrix);
            camera.restore();

            drawMatrix.postConcat(cameraMatrix);
        }

        drawMatrix.postTranslate(cx, cy);
        canvas.drawBitmap(clockBitmap, drawMatrix, bmpPaint);
    }

    private void finishOnce() {
        if (finished) return;
        finished = true;
        cleanup();
        if (onFinished != null) {
            try {
                onFinished.run();
            } catch (Throwable ignored) {
            }
        }
    }

    private void cleanup() {
        running = false;
        try {
            Choreographer.getInstance().removeFrameCallback(frameCallback);
        } catch (Throwable ignored) {
        }
        recycleBitmapSafely();
    }

    private void recycleBitmapSafely() {
        if (bitmapRecycled) return;
        bitmapRecycled = true;
        Bitmap bmp = clockBitmap;
        clockBitmap = null;
        if (bmp != null && !bmp.isRecycled()) {
            try {
                bmp.recycle();
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cleanup();
    }
}
