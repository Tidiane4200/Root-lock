package dev.flexy.applaunchfx;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.LinearInterpolator;

/**
 * 120Hz hardware-accelerated non-touchable full-screen Launch FX overlay.
 * Renders directly onto the launcher window's DecorView (or preview stage) with
 * zero extra permissions, zero BlurMaskFilter, and automatic self-removal.
 */
public final class LaunchFxOverlayView extends View {
    private static final String OVERLAY_TAG = "fluidlock_applaunchfx_overlay";

    private final float originX;
    private final float originY;
    private final int style;
    private final float bounceNorm;
    private final float density;
    private final long durationMs;

    private float progress = 0f;
    private ValueAnimator animator;
    private boolean removed = false;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path workPath = new Path();
    private final Matrix shaderMatrix = new Matrix();

    public LaunchFxOverlayView(Context context, float cx, float cy, Settings cfg) {
        super(context);
        this.originX = cx;
        this.originY = cy;
        this.style = cfg != null ? cfg.style : Settings.STYLE_PORTAL_RIPPLE;
        this.bounceNorm = cfg != null ? (cfg.bounce / 100f) : 0.5f;
        this.density = context.getResources().getDisplayMetrics().density;
        float speedFactor = cfg != null ? (cfg.speedPercent / 100f) : 0.95f;
        this.durationMs = Math.max(220L, Math.min(680L, Math.round(420f * speedFactor)));

        setTag(OVERLAY_TAG);
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setTranslationZ(999f);
        setWillNotDraw(false);

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        rayPaint.setStyle(Paint.Style.STROKE);
        rayPaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    public static void playOnWindow(View sourceView, Settings cfg) {
        if (sourceView == null || cfg == null) return;
        try {
            View root = sourceView.getRootView();
            if (!(root instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) root;

            int[] srcLoc = new int[2];
            int[] rootLoc = new int[2];
            sourceView.getLocationInWindow(srcLoc);
            decor.getLocationInWindow(rootLoc);

            float cx = (srcLoc[0] - rootLoc[0]) + sourceView.getWidth() * 0.5f;
            float cy = (srcLoc[1] - rootLoc[1]) + sourceView.getHeight() * 0.5f;
            playInContainer(decor, cx, cy, cfg);
        } catch (Throwable ignored) {
        }
    }

    public static void playInContainer(ViewGroup container, float cx, float cy, Settings cfg) {
        if (container == null || cfg == null) return;
        try {
            // Remove any previous active overlay in this container so rapid taps stay crisp
            for (int i = container.getChildCount() - 1; i >= 0; i--) {
                View child = container.getChildAt(i);
                if (child instanceof LaunchFxOverlayView) {
                    ((LaunchFxOverlayView) child).cancelAndRemove();
                }
            }

            LaunchFxOverlayView overlay = new LaunchFxOverlayView(container.getContext(), cx, cy, cfg);
            ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT);
            container.addView(overlay, lp);
            overlay.start();
        } catch (Throwable ignored) {
        }
    }

    public void start() {
        if (animator != null) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(durationMs);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            progress = (Float) a.getAnimatedValue();
            postInvalidateOnAnimation();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                removeFromParent();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                removeFromParent();
            }
        });
        animator.start();

        // Safety cleanup guard so the overlay can never linger
        postDelayed(this::removeFromParent, durationMs + 140L);
    }

    public void cancelAndRemove() {
        if (animator != null) {
            try {
                animator.cancel();
            } catch (Throwable ignored) {
            }
        }
        removeFromParent();
    }

    private void removeFromParent() {
        if (removed) return;
        removed = true;
        try {
            ViewParent p = getParent();
            if (p instanceof ViewGroup) {
                ((ViewGroup) p).removeView(this);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null && animator.isRunning()) {
            animator.cancel();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float t = clamp01(progress);
        float maxR = computeMaxRadius(w, h, originX, originY);

        switch (style) {
            case Settings.STYLE_PORTAL_RIPPLE:
                drawPortalRipple(canvas, t, maxR);
                break;
            case Settings.STYLE_VORTEX_BLOOM:
                drawVortexBloom(canvas, t, maxR);
                break;
            case Settings.STYLE_WARP_TUNNEL:
                drawWarpTunnel(canvas, t, maxR);
                break;
            case Settings.STYLE_LIQUID_SPLASH:
                drawLiquidSplash(canvas, t, maxR);
                break;
            case Settings.STYLE_PRISM_BURST:
                drawPrismBurst(canvas, t, maxR);
                break;
            case Settings.STYLE_HYPEROS_KINETIC:
            default:
                drawHyperOsKinetic(canvas, t, w, h, maxR);
                break;
        }
    }

    // -------------------------------------------------------------------------
    // 0: Portal Ripple — Chromatic liquid-glass portal ring expanding from icon
    // -------------------------------------------------------------------------
    private void drawPortalRipple(Canvas canvas, float t, float maxR) {
        float eased = easeOutCubic(t);
        float fade = (float) Math.pow(1f - t, 1.35f);
        float r = Math.max(8f * density, eased * maxR * 0.92f);

        // Soft luminous radial glass aura (no BlurMaskFilter)
        float bandInner = Math.max(0.01f, (r - 44f * density) / r);
        fillPaint.setShader(new RadialGradient(
                originX, originY, r + 18f * density,
                new int[] {
                        Color.TRANSPARENT,
                        argb(fade * 0.14f, 56, 189, 248),
                        argb(fade * 0.42f, 125, 211, 252),
                        argb(fade * 0.22f, 168, 85, 247),
                        Color.TRANSPARENT
                },
                new float[] { 0f, bandInner * 0.85f, Math.min(0.95f, bandInner + 0.08f), 0.96f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawCircle(originX, originY, r + 18f * density, fillPaint);
        fillPaint.setShader(null);

        // Chromatic aberration twin rings (violet outer, cyan inner)
        strokePaint.setShader(null);
        strokePaint.setStrokeWidth((4.5f - 2.2f * t) * density);
        strokePaint.setColor(argb(fade * 0.72f, 168, 85, 247));
        canvas.drawCircle(originX, originY, r + 5f * density * (1f - t * 0.5f), strokePaint);

        strokePaint.setStrokeWidth((3.8f - 1.8f * t) * density);
        strokePaint.setColor(argb(fade * 0.85f, 56, 189, 248));
        canvas.drawCircle(originX, originY, Math.max(2f, r - 4f * density), strokePaint);

        // Crisp specular white portal rim
        strokePaint.setStrokeWidth((2.4f - 1.2f * t) * density);
        strokePaint.setColor(argb(fade * 0.95f, 255, 255, 255));
        canvas.drawCircle(originX, originY, r, strokePaint);

        // Initial core energy flash at icon center
        if (t < 0.45f) {
            float flashT = 1f - (t / 0.45f);
            float coreR = (26f + 38f * easeOutQuad(t / 0.45f)) * density;
            fillPaint.setShader(new RadialGradient(
                    originX, originY, coreR,
                    new int[] {
                            argb(flashT * 0.72f, 255, 255, 255),
                            argb(flashT * 0.32f, 56, 189, 248),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.45f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(originX, originY, coreR, fillPaint);
            fillPaint.setShader(null);
        }
    }

    // -------------------------------------------------------------------------
    // 1: Vortex Bloom — Spiraling light petals & radial energy bloom
    // -------------------------------------------------------------------------
    private void drawVortexBloom(Canvas canvas, float t, float maxR) {
        float eased = easeOutQuart(t);
        float fade = (float) Math.pow(1f - t, 1.25f);
        float bloomR = Math.max(12f * density, eased * maxR * 0.78f);
        float spinDeg = t * (105f + bounceNorm * 45f);

        // Spectral sweep halo
        SweepGradient sweep = new SweepGradient(
                originX, originY,
                new int[] {
                        argb(fade * 0.85f, 56, 189, 248),
                        argb(fade * 0.85f, 16, 185, 129),
                        argb(fade * 0.85f, 139, 92, 246),
                        argb(fade * 0.85f, 236, 72, 153),
                        argb(fade * 0.85f, 56, 189, 248)
                },
                null);
        shaderMatrix.reset();
        shaderMatrix.postRotate(spinDeg, originX, originY);
        sweep.setLocalMatrix(shaderMatrix);

        // 8 spiraling petals radiating from origin
        int petals = 8;
        strokePaint.setShader(sweep);
        strokePaint.setStrokeWidth((5.2f * (1f - t * 0.6f)) * density);

        for (int i = 0; i < petals; i++) {
            double baseAngle = Math.toRadians((360.0 / petals) * i + spinDeg);
            double midAngle = baseAngle + Math.toRadians(28.0 * (1f - t * 0.35f));
            double endAngle = baseAngle + Math.toRadians(54.0 * (1f - t * 0.25f));

            float rStart = bloomR * 0.12f;
            float rMid = bloomR * 0.58f;
            float rEnd = bloomR;

            float sx = originX + (float) (Math.cos(baseAngle) * rStart);
            float sy = originY + (float) (Math.sin(baseAngle) * rStart);
            float mx = originX + (float) (Math.cos(midAngle) * rMid);
            float my = originY + (float) (Math.sin(midAngle) * rMid);
            float ex = originX + (float) (Math.cos(endAngle) * rEnd);
            float ey = originY + (float) (Math.sin(endAngle) * rEnd);

            workPath.reset();
            workPath.moveTo(sx, sy);
            workPath.quadTo(mx, my, ex, ey);
            canvas.drawPath(workPath, strokePaint);

            // Orbiting bright tip spark
            fillPaint.setShader(null);
            fillPaint.setColor(argb(fade * 0.92f, 255, 255, 255));
            canvas.drawCircle(ex, ey, (3.2f * (1f - t * 0.5f)) * density, fillPaint);
        }
        strokePaint.setShader(null);

        // Radial core bloom
        float coreR = Math.max(10f * density, (34f + 85f * eased) * density);
        fillPaint.setShader(new RadialGradient(
                originX, originY, coreR,
                new int[] {
                        argb(fade * 0.65f, 255, 255, 255),
                        argb(fade * 0.34f, 139, 92, 246),
                        Color.TRANSPARENT
                },
                new float[] { 0f, 0.42f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawCircle(originX, originY, coreR, fillPaint);
        fillPaint.setShader(null);
    }

    // -------------------------------------------------------------------------
    // 2: Warp Tunnel — Hyper-speed light streaks converging from edges to icon
    // -------------------------------------------------------------------------
    private void drawWarpTunnel(Canvas canvas, float t, float maxR) {
        float fade = t < 0.15f ? (t / 0.15f) : (float) Math.pow(1f - (t - 0.15f) / 0.85f, 1.3f);
        float warp = easeInOutQuad(t);

        int streakCount = 26;
        for (int i = 0; i < streakCount; i++) {
            // Deterministic varied phase per streak
            float phase = ((i * 37) % 100) / 100f;
            float angle = (float) ((2.0 * Math.PI * i) / streakCount + (phase - 0.5f) * 0.08f);
            float cosA = (float) Math.cos(angle);
            float sinA = (float) Math.sin(angle);

            float headNorm = clamp01(1.05f - warp * (0.95f + phase * 0.35f));
            float tailNorm = clamp01(headNorm + 0.24f + 0.18f * (1f - t));
            if (tailNorm <= 0.02f) continue;

            float rHead = headNorm * maxR;
            float rTail = tailNorm * maxR;

            float x1 = originX + cosA * rTail;
            float y1 = originY + sinA * rTail;
            float x2 = originX + cosA * rHead;
            float y2 = originY + sinA * rHead;

            boolean alt = (i % 3 == 0);
            int headColor = alt
                    ? argb(fade * 0.92f, 255, 255, 255)
                    : argb(fade * 0.88f, 96, 165, 250);
            int tailColor = Color.TRANSPARENT;

            rayPaint.setStrokeWidth((alt ? 2.8f : 1.9f) * density);
            rayPaint.setShader(new LinearGradient(x1, y1, x2, y2, tailColor, headColor, Shader.TileMode.CLAMP));
            canvas.drawLine(x1, y1, x2, y2, rayPaint);
        }
        rayPaint.setShader(null);

        // Collapsing warp focus ring around icon
        float ringR = Math.max(12f * density, (1f - easeOutCubic(t)) * 130f * density + 16f * density);
        strokePaint.setStrokeWidth((3.0f * (1f - t * 0.5f)) * density);
        strokePaint.setColor(argb(fade * 0.85f, 125, 211, 252));
        canvas.drawCircle(originX, originY, ringR, strokePaint);

        // Center warp ignition flash
        float coreR = (28f + 46f * (1f - Math.abs(t - 0.38f) * 1.6f)) * density;
        if (coreR > 8f) {
            fillPaint.setShader(new RadialGradient(
                    originX, originY, coreR,
                    new int[] {
                            argb(fade * 0.70f, 255, 255, 255),
                            argb(fade * 0.32f, 59, 130, 246),
                            Color.TRANSPARENT
                    },
                    new float[] { 0f, 0.45f, 1f },
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(originX, originY, coreR, fillPaint);
            fillPaint.setShader(null);
        }
    }

    // -------------------------------------------------------------------------
    // 3: Liquid Splash — Organic spring-damped droplet wave + satellite drops
    // -------------------------------------------------------------------------
    private void drawLiquidSplash(Canvas canvas, float t, float maxR) {
        float eased = easeOutCubic(t);
        float fade = (float) Math.pow(1f - t, 1.3f);
        float baseR = Math.max(14f * density, eased * maxR * 0.74f);
        float wobbleAmp = (0.11f + bounceNorm * 0.08f) * (1f - t * 0.65f);
        float phase = t * 7.5f;

        // Build organic undulating wave path
        workPath.reset();
        int steps = 64;
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            float mod = 1f
                    + wobbleAmp * (float) Math.sin(5.0 * theta + phase)
                    + (wobbleAmp * 0.55f) * (float) Math.cos(3.0 * theta - phase * 0.8f);
            float r = baseR * mod;
            float px = originX + (float) (Math.cos(theta) * r);
            float py = originY + (float) (Math.sin(theta) * r);
            if (i == 0) workPath.moveTo(px, py);
            else workPath.lineTo(px, py);
        }
        workPath.close();

        // Translucent aqua-emerald liquid fill
        fillPaint.setShader(new RadialGradient(
                originX, originY, baseR * 1.15f,
                new int[] {
                        Color.TRANSPARENT,
                        argb(fade * 0.16f, 20, 184, 166),
                        argb(fade * 0.34f, 56, 189, 248),
                        Color.TRANSPARENT
                },
                new float[] { 0f, 0.62f, 0.90f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawPath(workPath, fillPaint);
        fillPaint.setShader(null);

        // Crisp glossy liquid rim
        strokePaint.setStrokeWidth((3.2f * (1f - t * 0.5f)) * density);
        strokePaint.setColor(argb(fade * 0.90f, 186, 230, 253));
        canvas.drawPath(workPath, strokePaint);

        // 10 glossy satellite droplets arcing outward
        int drops = 10;
        for (int i = 0; i < drops; i++) {
            double a = (2.0 * Math.PI * i) / drops + 0.25;
            float speed = 0.85f + ((i * 29) % 40) / 100f;
            float dist = baseR * (0.98f + 0.32f * speed * t);
            float dx = originX + (float) (Math.cos(a) * dist);
            float dy = originY + (float) (Math.sin(a) * dist);
            float dropR = (5.2f - 3.4f * t) * density * (i % 2 == 0 ? 1.0f : 0.72f);
            if (dropR <= 0.5f) continue;

            fillPaint.setColor(argb(fade * 0.82f, 56, 189, 248));
            canvas.drawCircle(dx, dy, dropR, fillPaint);
            fillPaint.setColor(argb(fade * 0.95f, 255, 255, 255));
            canvas.drawCircle(dx - dropR * 0.28f, dy - dropR * 0.28f, dropR * 0.34f, fillPaint);
        }
    }

    // -------------------------------------------------------------------------
    // 4: Prism Burst — Crisp geometric light rays + rotating prism halo
    // -------------------------------------------------------------------------
    private void drawPrismBurst(Canvas canvas, float t, float maxR) {
        float eased = easeOutQuart(t);
        float fade = (float) Math.pow(1f - t, 1.3f);
        float rayMax = eased * maxR * 0.85f;
        float rotDeg = t * 38f;

        int[] prismColors = new int[] {
                Color.rgb(56, 189, 248),
                Color.rgb(250, 204, 21),
                Color.rgb(236, 72, 153),
                Color.rgb(129, 140, 248)
        };

        // 12 crisp radiating geometric rays
        int rayCount = 12;
        for (int i = 0; i < rayCount; i++) {
            double a = Math.toRadians((360.0 / rayCount) * i + rotDeg * 0.35f);
            boolean major = (i % 2 == 0);
            float rIn = (major ? 14f : 22f) * density + rayMax * 0.16f;
            float rOut = Math.max(rIn + 4f, rayMax * (major ? 1.0f : 0.68f));

            float x1 = originX + (float) (Math.cos(a) * rIn);
            float y1 = originY + (float) (Math.sin(a) * rIn);
            float x2 = originX + (float) (Math.cos(a) * rOut);
            float y2 = originY + (float) (Math.sin(a) * rOut);

            int c = prismColors[i % prismColors.length];
            rayPaint.setStrokeWidth((major ? 3.2f : 2.0f) * (1f - t * 0.45f) * density);
            rayPaint.setShader(new LinearGradient(
                    x1, y1, x2, y2,
                    argb(fade * 0.95f, 255, 255, 255),
                    argb(fade * 0.15f, Color.red(c), Color.green(c), Color.blue(c)),
                    Shader.TileMode.CLAMP));
            canvas.drawLine(x1, y1, x2, y2, rayPaint);
        }
        rayPaint.setShader(null);

        // Rotating hexagonal prism halo ring
        float hexR = Math.max(12f * density, eased * maxR * 0.56f);
        workPath.reset();
        for (int i = 0; i <= 6; i++) {
            double a = Math.toRadians(60.0 * i + rotDeg);
            float px = originX + (float) (Math.cos(a) * hexR);
            float py = originY + (float) (Math.sin(a) * hexR);
            if (i == 0) workPath.moveTo(px, py);
            else workPath.lineTo(px, py);
        }
        workPath.close();

        strokePaint.setStrokeWidth((2.8f * (1f - t * 0.45f)) * density);
        strokePaint.setColor(argb(fade * 0.88f, 255, 255, 255));
        canvas.drawPath(workPath, strokePaint);

        // Secondary counter-rotated inner prism
        float hexR2 = hexR * 0.72f;
        workPath.reset();
        for (int i = 0; i <= 6; i++) {
            double a = Math.toRadians(60.0 * i - rotDeg * 1.4f);
            float px = originX + (float) (Math.cos(a) * hexR2);
            float py = originY + (float) (Math.sin(a) * hexR2);
            if (i == 0) workPath.moveTo(px, py);
            else workPath.lineTo(px, py);
        }
        workPath.close();
        strokePaint.setStrokeWidth((2.0f * (1f - t * 0.45f)) * density);
        strokePaint.setColor(argb(fade * 0.75f, 56, 189, 248));
        canvas.drawPath(workPath, strokePaint);
    }

    // -------------------------------------------------------------------------
    // 5: HyperOS Kinetic — Snappy elastic halo pulse + directional glass sweep
    // -------------------------------------------------------------------------
    private void drawHyperOsKinetic(Canvas canvas, float t, int w, int h, float maxR) {
        float eased = easeOutQuart(t);
        float fade = (float) Math.pow(1f - t, 1.25f);

        // Crisp elastic micro-ring snap right around the icon
        float ringR = (24f + eased * (96f + bounceNorm * 34f)) * density;
        strokePaint.setStrokeWidth((3.4f * (1f - t * 0.65f)) * density);
        strokePaint.setColor(argb(fade * 0.92f, 255, 255, 255));
        canvas.drawCircle(originX, originY, ringR, strokePaint);

        // Directional diagonal glass light sweep across the screen
        float diag = (float) Math.hypot(w, h);
        float sweepPos = -diag * 0.35f + eased * (diag * 1.55f);
        float bandW = 135f * density;

        canvas.save();
        canvas.translate(originX, originY);
        canvas.rotate(-28f);
        float xStart = sweepPos - originX - bandW;
        float xEnd = sweepPos - originX + bandW;
        fillPaint.setShader(new LinearGradient(
                xStart, 0f, xEnd, 0f,
                new int[] {
                        Color.TRANSPARENT,
                        argb(fade * 0.14f, 186, 230, 253),
                        argb(fade * 0.36f, 255, 255, 255),
                        argb(fade * 0.14f, 186, 230, 253),
                        Color.TRANSPARENT
                },
                new float[] { 0f, 0.30f, 0.50f, 0.70f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawRect(xStart, -diag, xEnd, diag, fillPaint);
        fillPaint.setShader(null);
        canvas.restore();

        // Subtle radiant icon aura
        float coreR = (32f + 42f * eased) * density;
        fillPaint.setShader(new RadialGradient(
                originX, originY, coreR,
                new int[] {
                        argb(fade * 0.45f, 255, 255, 255),
                        argb(fade * 0.18f, 59, 130, 246),
                        Color.TRANSPARENT
                },
                new float[] { 0f, 0.55f, 1f },
                Shader.TileMode.CLAMP));
        canvas.drawCircle(originX, originY, coreR, fillPaint);
        fillPaint.setShader(null);
    }

    // -------------------------------------------------------------------------
    // Math & color helpers
    // -------------------------------------------------------------------------

    private static float computeMaxRadius(int w, int h, float cx, float cy) {
        float d1 = (float) Math.hypot(cx, cy);
        float d2 = (float) Math.hypot(w - cx, cy);
        float d3 = (float) Math.hypot(cx, h - cy);
        float d4 = (float) Math.hypot(w - cx, h - cy);
        return Math.max(Math.max(d1, d2), Math.max(d3, d4));
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float easeOutQuad(float t) {
        return 1f - (1f - t) * (1f - t);
    }

    private static float easeOutCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static float easeOutQuart(float t) {
        float u = 1f - t;
        return 1f - u * u * u * u;
    }

    private static float easeInOutQuad(float t) {
        return t < 0.5f ? (2f * t * t) : (1f - (float) Math.pow(-2f * t + 2f, 2) * 0.5f);
    }

    private static int argb(float alpha01, int r, int g, int b) {
        int a = Math.max(0, Math.min(255, Math.round(alpha01 * 255f)));
        return Color.argb(a, r, g, b);
    }
}
