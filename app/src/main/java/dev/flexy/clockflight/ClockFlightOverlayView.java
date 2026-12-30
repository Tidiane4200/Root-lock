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

    // Dual-spring organic physics: position spring + slightly lagging scale spring
    private float posProgress = 0f;
    private float posVel = 0f;
    private float scaleProgress = 0f;
    private float scaleVel = 0f;

    private float elapsedSec = 0f;
    private final float durationSec;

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
        posProgress = 0f;
        posVel = 0f;
        scaleProgress = 0f;
        scaleVel = 0f;
        elapsedSec = 0f;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void stepPhysics(float dt) {
        float timeScale = 0.48f / Math.max(0.26f, durationSec);
        float timeScaleSq = timeScale * timeScale;

        float posK;
        float posD;
        float scaleK;
        float scaleD;

        switch (cfg.style) {
            case Settings.STYLE_IOS_SPRING:
                posK = 230f;
                posD = 27.5f;
                scaleK = 195f;
                scaleD = 24.5f;
                break;
            case Settings.STYLE_HYPEROS_ZOOM:
                posK = 245f;
                posD = 21.5f;
                scaleK = 180f;
                scaleD = 19.5f;
                break;
            case Settings.STYLE_ORIGAMI_3D:
                posK = 185f;
                posD = 21.0f;
                scaleK = 155f;
                scaleD = 20.0f;
                break;
            case Settings.STYLE_ONEGLASS_ARC:
            default:
                posK = 195f;
                posD = 22.5f;
                scaleK = 165f;
                scaleD = 21.0f;
                break;
        }

        float pK = posK * timeScaleSq;
        float pD = posD * timeScale;
        float sK = scaleK * timeScaleSq;
        float sD = scaleD * timeScale;

        // 2x sub-stepped semi-implicit Euler integration for silky 120Hz stability
        float subDt = dt * 0.5f;
        for (int i = 0; i < 2; i++) {
            float posAccel = -pK * (posProgress - 1f) - pD * posVel;
            posVel += posAccel * subDt;
            posProgress += posVel * subDt;

            float scaleAccel = -sK * (scaleProgress - 1f) - sD * scaleVel;
            scaleVel += scaleAccel * subDt;
            scaleProgress += scaleVel * subDt;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (clockBitmap == null || clockBitmap.isRecycled()) return;
        int vw = getWidth();
        int vh = getHeight();
        if (vw <= 0 || vh <= 0) return;

        float u = Math.max(0f, Math.min(1f, elapsedSec / durationSec));
        float p = posProgress;
        float pClamped = Math.max(0f, Math.min(1f, p));
        float sp = scaleProgress;

        float startCx = startRect.centerX();
        float startCy = startRect.centerY();
        float endCx = endRect.centerX();
        float endCy = endRect.centerY();

        float cx = startCx + (endCx - startCx) * p;
        float cy = startCy + (endCy - startCy) * p;

        // Subtle parabolic arc lift
        float arcPx = (cfg.arcHeight / 100f) * Math.min(vw, vh) * 0.16f;
        float arcMult;
        switch (cfg.style) {
            case Settings.STYLE_IOS_SPRING:
                arcMult = 0.28f;
                break;
            case Settings.STYLE_HYPEROS_ZOOM:
                arcMult = 0.60f;
                break;
            case Settings.STYLE_ORIGAMI_3D:
                arcMult = 1.05f;
                break;
            case Settings.STYLE_ONEGLASS_ARC:
            default:
                arcMult = 1.0f;
                break;
        }
        cy -= (float) Math.sin(Math.PI * pClamped) * arcPx * arcMult;

        // Aspect-ratio preserving uniform scale (zero squished/distorted digits)
        float bw = Math.max(1f, clockBitmap.getWidth());
        float bh = Math.max(1f, clockBitmap.getHeight());
        float startScale = Math.min(startRect.width() / bw, startRect.height() / bh);
        float endScale = Math.min(endRect.width() / bw, endRect.height() / bh);

        float curScale = startScale + (endScale - startScale) * sp;

        // Subtle organic depth breathing
        float breathEnv = (float) Math.sin(Math.PI * u);
        float extraScale = 1f;
        if (cfg.style == Settings.STYLE_HYPEROS_ZOOM) {
            extraScale = 1f + 0.11f * breathEnv;
        } else if (cfg.style == Settings.STYLE_ONEGLASS_ARC) {
            extraScale = 1f + 0.035f * breathEnv;
        } else if (cfg.style == Settings.STYLE_ORIGAMI_3D) {
            extraScale = 1f + 0.055f * breathEnv;
        }
        curScale = Math.max(0.05f, curScale * extraScale);

        // Smooth initial alpha hold (0..0.68) + velvety quintic crossfade out (0.68..1.00)
        float alpha = 1f;
        if (u > 0.68f) {
            float t = (u - 0.68f) / 0.32f;
            t = Math.max(0f, Math.min(1f, t));
            float quintic = t * t * t * (t * (t * 6f - 15f) + 10f);
            alpha = 1f - quintic;
        }
        int alphaInt = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        if (alphaInt <= 0) return;
        bmpPaint.setAlpha(alphaInt);

        drawMatrix.reset();
        drawMatrix.postTranslate(-bw * 0.5f, -bh * 0.5f);
        drawMatrix.postScale(curScale, curScale);

        if (cfg.style == Settings.STYLE_ORIGAMI_3D) {
            float dx = endCx - startCx;
            float dy = endCy - startCy;
            float tiltX = (dy >= 0f ? -13f : 13f) * breathEnv;
            float tiltY = Math.max(-11f, Math.min(11f, (dx / Math.max(1f, vw)) * 26f)) * breathEnv;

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
