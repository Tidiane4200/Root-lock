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
import android.os.Build;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

public final class ChargeAnimView extends View implements Choreographer.FrameCallback {
    private static final int PARTICLE_COUNT = 56;

    private final boolean wireless;
    private final int style;
    private final int level;
    private final String powerLabel;
    private final int durationMs;
    private final int primaryColor;
    private final int secondaryColor;
    private final int accentColor;
    private final int hotColor;
    private final boolean showWatts;
    private final boolean dimBg;
    private final Runnable onFinished;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pctSignPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF rect2 = new RectF();
    private final Path path = new Path();
    private final Path boltPath = new Path();

    // Real per-frame damped spring physics (position + velocity + inertia)
    private final Spring heroSpring = new Spring();
    private final Spring boltSpring = new Spring();
    private final Spring gaugeSpring = new Spring();
    private boolean exitSpringTriggered = false;

    // Physical wind-drifted particle state with inertia, drag & 2-step trails (zero per-frame alloc)
    private final float[] px = new float[PARTICLE_COUNT];
    private final float[] py = new float[PARTICLE_COUNT];
    private final float[] prevX = new float[PARTICLE_COUNT];
    private final float[] prevY = new float[PARTICLE_COUNT];
    private final float[] prev2X = new float[PARTICLE_COUNT];
    private final float[] prev2Y = new float[PARTICLE_COUNT];
    private final float[] pvx = new float[PARTICLE_COUNT];
    private final float[] pvy = new float[PARTICLE_COUNT];
    private final float[] pLife = new float[PARTICLE_COUNT];
    private final float[] pMaxLife = new float[PARTICLE_COUNT];
    private final float[] pSize = new float[PARTICLE_COUNT];
    private final float[] pDepth = new float[PARTICLE_COUNT];
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT];
    private final float[] pSpread = new float[PARTICLE_COUNT];
    private final float[] pAngle = new float[PARTICLE_COUNT];
    private boolean particlesSeeded = false;
    private int rngSeed;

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

        int[] colors = resolveColors(cfg.colorMode, this.level, wireless);
        this.primaryColor = colors[0];
        this.secondaryColor = colors[1];
        this.accentColor = colors[2];
        this.hotColor = blendColor(primaryColor, Color.WHITE, 0.72f);

        Typeface boldTf = Typeface.create("sans-serif", Typeface.BOLD);
        Typeface medTf = Typeface.create("sans-serif-medium", Typeface.NORMAL);

        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(boldTf);
        textPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            textPaint.setFontFeatureSettings("tnum");
        }

        pctSignPaint.setColor(Color.argb(232, 236, 246, 255));
        pctSignPaint.setTypeface(medTf);
        pctSignPaint.setTextAlign(Paint.Align.LEFT);

        subTextPaint.setColor(Color.argb(232, 238, 244, 255));
        subTextPaint.setTypeface(medTf);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        if (Build.VERSION.SDK_INT >= 21) {
            subTextPaint.setLetterSpacing(0.03f);
        }

        this.rngSeed = 0x5F3759DF ^ (style * 997) ^ (wireless ? 0x1337 : 0x7331);
        initParticleAttributes();
        resetSprings();
    }

    private void resetSprings() {
        exitSpringTriggered = false;
        // Organic underdamped hero spring: purposeful lift with silky inertia & gentle settle
        heroSpring.reset(0f, 1.8f, 1f, 165f, 16.5f);
        // Livelier bolt spring for tactile spark pop
        boltSpring.reset(0f, 2.4f, 1f, 235f, 17.5f);
        // Critically-ish smooth gauge spring for percentage & progress ring inertia
        gaugeSpring.reset(0f, 0f, 1f, 68f, 15.2f);
    }

    private void initParticleAttributes() {
        int s = rngSeed;
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            s = nextRand(s);
            pPhase[i] = (s & 0xFFFF) / 65536f;
            s = nextRand(s);
            pSpeed[i] = 0.55f + ((s & 0xFFFF) / 65536f) * 1.15f;
            s = nextRand(s);
            pSpread[i] = ((s & 0xFFFF) / 65536f) * 2f - 1f;
            s = nextRand(s);
            pSize[i] = 1.4f + ((s & 0xFFFF) / 65536f) * 3.2f;
            s = nextRand(s);
            pAngle[i] = ((s & 0xFFFF) / 65536f) * 360f;
            s = nextRand(s);
            pDepth[i] = 0.25f + ((s & 0xFFFF) / 65536f) * 0.75f;
            s = nextRand(s);
            pMaxLife[i] = 1.15f + ((s & 0xFFFF) / 65536f) * 1.45f;
            pLife[i] = pPhase[i] * pMaxLife[i];
        }
        rngSeed = s;
    }

    private float nextRand01() {
        rngSeed = nextRand(rngSeed);
        return (rngSeed & 0xFFFF) / 65536f;
    }

    private static int nextRand(int s) {
        s ^= (s << 13);
        s ^= (s >>> 17);
        s ^= (s << 5);
        return s;
    }

    private static int[] resolveColors(int colorMode, int level, boolean wireless) {
        switch (colorMode) {
            case 1: return new int[]{Color.parseColor("#10B981"), Color.parseColor("#34D399"), Color.parseColor("#6EE7B7")};
            case 2: return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#38BDF8"), Color.parseColor("#818CF8")};
            case 3: return new int[]{Color.parseColor("#2563EB"), Color.parseColor("#60A5FA"), Color.parseColor("#38BDF8")};
            case 4: return new int[]{Color.parseColor("#8B5CF6"), Color.parseColor("#C084FC"), Color.parseColor("#F472B6")};
            case 5: return new int[]{Color.parseColor("#F59E0B"), Color.parseColor("#FDE047"), Color.parseColor("#FB923C")};
            case 6: return new int[]{Color.parseColor("#EC4899"), Color.parseColor("#FB7185"), Color.parseColor("#C084FC")};
            case 0:
            default:
                if (level <= 20) {
                    return new int[]{Color.parseColor("#F97316"), Color.parseColor("#FB923C"), Color.parseColor("#FDE047")};
                }
                if (wireless) {
                    return new int[]{Color.parseColor("#06B6D4"), Color.parseColor("#8B5CF6"), Color.parseColor("#38BDF8")};
                }
                return new int[]{Color.parseColor("#10B981"), Color.parseColor("#38BDF8"), Color.parseColor("#34D399")};
        }
    }

    public void start() {
        if (running) return;
        running = true;
        dismissed = false;
        particlesSeeded = false;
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

        // Smooth physical exit recoil near end of animation (zero abrupt pop)
        if (!exitSpringTriggered && progress > 0.82f) {
            exitSpringTriggered = true;
            heroSpring.setTarget(0.86f, 65f, 15.0f);
        }

        heroSpring.step(dt);
        boltSpring.step(dt);
        gaugeSpring.step(dt);

        int w = getWidth();
        int h = getHeight();
        if (w > 0 && h > 0) {
            float d = getResources().getDisplayMetrics().density;
            stepParticles(dt, elapsedSec, w, h, d);
        }

        invalidate();
        Choreographer.getInstance().postFrameCallback(this);
    }

    // =========================================================================
    // PHYSICAL WIND-DRIFTED PARTICLE SIMULATION (INERTIA + DRAG + TRAILS)
    // =========================================================================

    private void seedParticles(int w, int h, float d) {
        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h * 0.56f;
        float portY = h - 10f * d;

        for (int i = 0; i < PARTICLE_COUNT; i++) {
            respawnParticle(i, cx, cy, portY, w, h, d, true);
        }
        particlesSeeded = true;
    }

    private void respawnParticle(int i, float cx, float cy, float portY, int w, int h, float d, boolean prewarm) {
        pMaxLife[i] = 1.10f + nextRand01() * 1.45f;
        pLife[i] = prewarm ? nextRand01() * pMaxLife[i] : 0f;

        if (wireless) {
            double ang = nextRand01() * Math.PI * 2.0;
            float r = (128f + nextRand01() * 78f) * d;
            px[i] = cx + (float) Math.cos(ang) * r;
            py[i] = cy + (float) Math.sin(ang) * r;
            // Tangential orbital velocity + gentle inward drift
            float tangSpd = (45f + pSpeed[i] * 55f) * d;
            pvx[i] = -(float) Math.sin(ang) * tangSpd - (float) Math.cos(ang) * 28f * d;
            pvy[i] = (float) Math.cos(ang) * tangSpd - (float) Math.sin(ang) * 28f * d;
        } else {
            // Wired: originate naturally from the bottom USB-C port region
            float spreadX = (nextRand01() * 2f - 1f) * 34f * d;
            px[i] = cx + spreadX;
            py[i] = portY - (prewarm ? nextRand01() * (h * 0.36f) : nextRand01() * 14f * d);
            pvx[i] = spreadX * 0.65f + (nextRand01() * 2f - 1f) * 18f * d;
            pvy[i] = -(115f + pSpeed[i] * 145f) * d;
        }

        prevX[i] = px[i];
        prevY[i] = py[i];
        prev2X[i] = px[i];
        prev2Y[i] = py[i];
    }

    private void stepParticles(float dt, float sec, int w, int h, float d) {
        if (!particlesSeeded) {
            seedParticles(w, h, d);
        }
        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h * 0.56f;
        float portY = h - 10f * d;
        float dragFactor = (float) Math.exp(-1.15f * dt);

        for (int i = 0; i < PARTICLE_COUNT; i++) {
            pLife[i] += dt;
            if (pLife[i] >= pMaxLife[i]) {
                respawnParticle(i, cx, cy, portY, w, h, d, false);
                continue;
            }

            // Shift 2-segment trail history
            prev2X[i] = prevX[i];
            prev2Y[i] = prevY[i];
            prevX[i] = px[i];
            prevY[i] = py[i];

            if (wireless) {
                float dx = px[i] - cx;
                float dy = py[i] - cy;
                float dist = (float) Math.hypot(dx, dy) + 0.001f;
                float nx = dx / dist;
                float ny = dy / dist;

                // Soft centripetal pull + swirling curl breeze
                float pull = (style == Settings.PAIR_WARP ? 210f : 95f) * d;
                float swirl = (style == Settings.PAIR_PLASMA || style == Settings.PAIR_HYPEROS ? 115f : 58f) * d;
                float wind = (float) Math.sin(sec * 2.1f + pPhase[i] * 6.28f) * 26f * d;

                pvx[i] += (-nx * pull - ny * swirl + wind) * dt;
                pvy[i] += (-ny * pull + nx * swirl - wind * 0.6f) * dt;
                pvx[i] *= dragFactor;
                pvy[i] *= dragFactor;
            } else {
                // Multi-octave organic wind-curl field + gentle upward buoyancy
                float windX = ((float) Math.sin(py[i] * 0.012f + sec * 2.4f + pPhase[i] * 6.28f)
                        + 0.5f * (float) Math.cos(py[i] * 0.025f - sec * 1.7f + i)) * 62f * d;
                float buoyancy = -(92f + pDepth[i] * 75f) * d;
                // Gentle horizontal attraction back toward center conduit for focused styles
                float centerPull = (style == Settings.PAIR_HYPEROS || style == Settings.PAIR_PLASMA)
                        ? (cx - px[i]) * 1.35f : (cx - px[i]) * 0.18f;

                pvx[i] += (windX + centerPull) * dt;
                pvy[i] += buoyancy * dt;
                pvx[i] *= dragFactor;
                pvy[i] *= (float) Math.exp(-0.55f * dt);
            }

            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
        }
    }

    /**
     * Draws wind-drifted physical particles with variable-opacity tapered inertia trails.
     */
    private void drawDriftedParticles(Canvas c, int count, float d, float env, float alphaScale) {
        int limit = Math.min(PARTICLE_COUNT, count);
        for (int i = 0; i < limit; i++) {
            float u = clamp01(pLife[i] / Math.max(0.01f, pMaxLife[i]));
            float lifeEnv = (float) Math.pow(Math.sin(u * Math.PI), 1.35);
            float alpha = lifeEnv * (0.45f + 0.55f * pDepth[i]) * alphaScale * env;
            if (alpha <= 0.01f) continue;

            int col = (i % 4 == 0) ? Color.WHITE : (i % 3 == 0 ? hotColor : (i % 2 == 0 ? primaryColor : secondaryColor));
            float r = pSize[i] * (0.52f + 0.35f * pDepth[i]) * d;

            // Tapered 2-segment inertia trail
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShader(null);

            paint.setStrokeWidth(r * 0.72f);
            paint.setColor(withAlpha(col, alpha * 0.24f));
            c.drawLine(prev2X[i], prev2Y[i], prevX[i], prevY[i], paint);

            paint.setStrokeWidth(r * 1.15f);
            paint.setColor(withAlpha(col, alpha * 0.56f));
            c.drawLine(prevX[i], prevY[i], px[i], py[i], paint);

            // Soft luminous particle head
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(col, alpha * 0.94f));
            c.drawCircle(px[i], py[i], r, paint);
        }
    }

    // =========================================================================
    // PHYSICS, MATH & ORGANIC CURVE HELPERS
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

    private static float easeOutCubic(float x) {
        float t = clamp01(x);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    /**
     * Soft bioluminescent breathing oscillator using two incommensurate harmonics.
     */
    private static float bioBreath(float sec, float phaseOffset) {
        return 0.62f * (float) Math.sin(sec * 2.15f + phaseOffset)
                + 0.38f * (float) Math.sin(sec * 3.47f + phaseOffset * 1.7f + 1.1f);
    }

    private static int withAlpha(int color, float alpha01) {
        int a = Math.max(0, Math.min(255, Math.round(clamp01(alpha01) * 255f)));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int blendColor(int c1, int c2, float ratio) {
        float t = clamp01(ratio);
        float inv = 1f - t;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * t);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * t);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * t);
        return Color.rgb(r, g, b);
    }

    private int displayLevel() {
        float countP = clamp01(gaugeSpring.pos);
        int start = Math.max(0, level - Math.min(level, 18));
        return Math.min(level, start + Math.round((level - start) * countP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long elapsed = SystemClock.uptimeMillis() - startMs;
        float progress = clamp01(elapsed / (float) durationMs);
        float sec = elapsedSec;
        float d = getResources().getDisplayMetrics().density;

        // Velvety C2 quintic smootherstep entry & exit envelopes (zero abrupt pops)
        float envIn = smootherstep(0f, 0.16f, progress);
        float envOut = 1f - smootherstep(0.79f, 1.0f, progress);
        float env = envIn * envOut;
        if (env <= 0.002f) return;

        float cx = w * 0.5f;
        float cy = wireless ? h * 0.48f : h * 0.56f;

        if (dimBg) {
            drawCinematicBackdrop(canvas, w, h, cx, wireless ? cy : h, sec, env);
        }

        if (wireless) {
            drawWirelessAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        } else {
            drawWiredAnimation(canvas, w, h, cx, cy, d, progress, sec, env, envIn);
        }
    }

    private void drawCinematicBackdrop(Canvas c, int w, int h, float fx, float fy, float sec, float env) {
        float breath = 1f + 0.06f * bioBreath(sec, 0f);
        float maxR = (float) Math.hypot(w, h) * 0.85f * breath;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                fx, fy, Math.max(1f, maxR),
                new int[]{
                        withAlpha(blendColor(Color.rgb(8, 12, 22), primaryColor, 0.18f), 0.72f * env),
                        Color.argb(Math.round(188 * env), 5, 8, 16),
                        Color.argb(Math.round(218 * env), 2, 4, 10)
                },
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(0f, 0f, w, h, glowPaint);
        glowPaint.setShader(null);
    }

    // =========================================================================
    // SHARED GPU-ACCELERATED VISUAL PRIMITIVES (ZERO BlurMaskFilter)
    // =========================================================================

    private void drawBloomCircle(Canvas c, float x, float y, float radius, int color, float alpha) {
        if (radius <= 1f || alpha <= 0.004f) return;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                x, y, radius,
                new int[]{
                        withAlpha(hotColor, 0.56f * alpha),
                        withAlpha(color, 0.42f * alpha),
                        withAlpha(color, 0.12f * alpha),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.28f, 0.65f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, glowPaint);
        glowPaint.setShader(null);
    }

    private void drawSoftGlow(Canvas c, float x, float y, float radius, int color, float alpha) {
        if (radius <= 1f || alpha <= 0.004f) return;
        glowPaint.setStyle(Paint.Style.FILL);
        glowPaint.setShader(new RadialGradient(
                x, y, radius,
                new int[]{
                        withAlpha(color, alpha),
                        withAlpha(color, alpha * 0.36f),
                        withAlpha(color, alpha * 0.08f),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.42f, 0.74f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, glowPaint);
        glowPaint.setShader(null);
    }

    private void drawPortAnchor(Canvas c, float cx, float portY, float d, float sec, float env) {
        float pulse = 0.90f + 0.10f * bioBreath(sec, 0.6f);
        drawSoftGlow(c, cx, portY + 8f * d, 138f * d * pulse, primaryColor, 0.48f * env);
        drawBloomCircle(c, cx, portY, 48f * d * pulse, secondaryColor, 0.74f * env);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx - 28f * d, portY, cx + 28f * d, portY,
                new int[]{Color.TRANSPARENT, withAlpha(hotColor, 0.96f * env), Color.TRANSPARENT},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rect.set(cx - 28f * d, portY - 3.4f * d, cx + 28f * d, portY + 3.4f * d);
        c.drawRoundRect(rect, 3.4f * d, 3.4f * d, paint);
        paint.setShader(null);
    }

    private void drawVectorBolt(Canvas c, float cx, float cy, float size, float env, boolean tinted) {
        if (size <= 1f || env <= 0.01f) return;
        drawSoftGlow(c, cx, cy, size * 1.48f, primaryColor, 0.58f * env);

        float halfH = size * 0.5f;
        float halfW = size * 0.36f;
        boltPath.reset();
        boltPath.moveTo(cx + halfW * 0.18f, cy - halfH);
        boltPath.lineTo(cx - halfW * 0.95f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.04f, cy + halfH * 0.08f);
        boltPath.lineTo(cx - halfW * 0.22f, cy + halfH);
        boltPath.lineTo(cx + halfW * 0.95f, cy - halfH * 0.12f);
        boltPath.lineTo(cx + halfW * 0.05f, cy - halfH * 0.12f);
        boltPath.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                cx, cy - halfH, cx, cy + halfH,
                withAlpha(Color.WHITE, env),
                withAlpha(tinted ? secondaryColor : hotColor, env),
                Shader.TileMode.CLAMP));
        c.drawPath(boltPath, paint);
        paint.setShader(null);
    }

    private void drawBloomSweepRing(Canvas c, float cx, float cy, float rad, float stroke,
                                    float deg, float env, int colA, int colB) {
        if (rad <= 2f || env <= 0.01f) return;
        c.save();
        c.rotate(deg, cx, cy);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke * 2.7f);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(colA, 0.06f * env),
                        withAlpha(colA, 0.25f * env),
                        withAlpha(colB, 0.34f * env),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.22f, 0.65f, 0.95f, 1f}));
        c.drawCircle(cx, cy, rad, paint);

        paint.setStrokeWidth(stroke);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.TRANSPARENT,
                        withAlpha(colA, 0.18f * env),
                        withAlpha(colA, 0.92f * env),
                        withAlpha(colB, env),
                        withAlpha(Color.WHITE, 0.96f * env)
                },
                new float[]{0f, 0.25f, 0.68f, 0.92f, 1f}));
        c.drawCircle(cx, cy, rad, paint);
        paint.setShader(null);

        drawBloomCircle(c, cx + rad, cy, stroke * 2.8f, colB, 0.90f * env);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(Color.WHITE, 0.95f * env));
        c.drawCircle(cx + rad, cy, stroke * 0.58f, paint);

        c.restore();
    }

    private void drawFrostedGlassDisc(Canvas c, float cx, float cy, float r, float d, float env, float tintAlpha) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                Color.argb(Math.round(215 * env), 20, 26, 40),
                Color.argb(Math.round(236 * env), 8, 11, 20),
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        paint.setShader(new RadialGradient(
                cx - r * 0.35f, cy - r * 0.38f, r * 1.15f,
                new int[]{
                        Color.argb(Math.round(78 * tintAlpha * env), 255, 255, 255),
                        withAlpha(primaryColor, 0.15f * tintAlpha * env),
                        Color.TRANSPARENT
                },
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * d);
        paint.setShader(new LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                Color.argb(Math.round(162 * env), 255, 255, 255),
                withAlpha(secondaryColor, 0.46f * env),
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private void drawCenterReadout(Canvas c, float cx, float cy, float d, float env,
                                   float pctSp, float subSp, boolean showBoltAbove) {
        int shown = displayLevel();
        String numStr = String.valueOf(shown);

        float pctPx = pctSp * d;
        float signPx = pctPx * 0.48f;
        textPaint.setTextSize(pctPx);
        textPaint.setAlpha(Math.round(255 * env));
        textPaint.setShadowLayer(12f * d, 0f, 2f * d, withAlpha(primaryColor, 0.55f * env));

        pctSignPaint.setTextSize(signPx);
        pctSignPaint.setAlpha(Math.round(230 * env));
        pctSignPaint.setShadowLayer(8f * d, 0f, 1f * d, withAlpha(primaryColor, 0.45f * env));

        float numW = textPaint.measureText(numStr);
        float signW = pctSignPaint.measureText("%");

        float boltScale = Math.max(0.05f, boltSpring.pos);
        float yNum = showBoltAbove ? cy + pctPx * 0.34f : cy + pctPx * 0.18f;

        if (showBoltAbove) {
            float boltSize = Math.max(18f * d, pctPx * 0.62f) * boltScale;
            drawVectorBolt(c, cx, cy - pctPx * 0.56f, boltSize, env, true);
        }

        float numCenterX = cx - signW * 0.5f;
        c.drawText(numStr, numCenterX, yNum, textPaint);
        c.drawText("%", numCenterX + numW * 0.5f + 2f * d, yNum - pctPx * 0.04f, pctSignPaint);

        textPaint.clearShadowLayer();
        pctSignPaint.clearShadowLayer();

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextSize(subSp * d);
            subTextPaint.setAlpha(Math.round(232 * env));
            float subY = yNum + subSp * d * 1.85f;
            float subW = subTextPaint.measureText(powerLabel);
            float pillPadX = 12f * d;
            float pillH = subSp * d * 1.85f;
            rect2.set(cx - subW * 0.5f - pillPadX, subY - pillH * 0.68f,
                    cx + subW * 0.5f + pillPadX, subY + pillH * 0.32f);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(Color.argb(Math.round(112 * env), 10, 14, 24));
            c.drawRoundRect(rect2, pillH * 0.5f, pillH * 0.5f, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * d);
            paint.setColor(withAlpha(primaryColor, 0.44f * env));
            c.drawRoundRect(rect2, pillH * 0.5f, pillH * 0.5f, paint);

            c.drawText(powerLabel, cx, subY, subTextPaint);
        }
    }

    /**
     * Smooth quadratic-midpoint Bezier closed organic loop for fluid halos & liquid rings.
     */
    private void buildSmoothClosedBlobPath(Path out, float cx, float cy, float baseR,
                                           float sec, float phase, float rotSpd,
                                           float amp1, float amp2, int pts) {
        out.reset();
        float firstX = 0f, firstY = 0f;
        float prevX = 0f, prevY = 0f;
        for (int i = 0; i <= pts; i++) {
            double ang = (i / (double) pts) * Math.PI * 2.0;
            float w1 = (float) Math.sin(ang * 3.0 + sec * rotSpd + phase) * amp1;
            float w2 = (float) Math.cos(ang * 5.0 - sec * (rotSpd * 1.35f) + phase * 1.4f) * amp2;
            float w3 = (float) Math.sin(ang * 7.0 + sec * 1.1f - phase) * (amp2 * 0.4f);
            float rr = baseR + w1 + w2 + w3;
            float x = cx + (float) Math.cos(ang) * rr;
            float y = cy + (float) Math.sin(ang) * rr;
            if (i == 0) {
                firstX = x;
                firstY = y;
                prevX = x;
                prevY = y;
                out.moveTo(x, y);
            } else {
                out.quadTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f);
                prevX = x;
                prevY = y;
            }
        }
        out.quadTo(prevX, prevY, firstX, firstY);
        out.close();
    }

    // =========================================================================
    // 10 WIRED ANIMATIONS — ORIGINATING FROM BOTTOM USB-C PORT
    // =========================================================================

    private void drawWiredAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                    float p, float sec, float env, float envIn) {
        float portY = h - 10f * d;

        switch (style) {
            case Settings.PAIR_MAGSAFE:
                drawWiredMagSafePill(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_HYPEROS:
                drawWiredHyperOsSurge(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_COLOROS:
                drawWiredColorOsLiquid(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_NEON_CYBER:
                drawWiredNeonCyber(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_AURORA:
                drawWiredAuroraCurtain(c, w, h, cx, portY, d, p, sec, env, envIn);
                break;
            case Settings.PAIR_PLASMA:
                drawWiredPlasmaArcs(c, w, h, cx, h * 0.60f, portY, d, p, sec, env);
                break;
            case Settings.PAIR_PIXEL:
                drawWiredPixelCapsule(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_LIQUID_GLASS:
                drawWiredLiquidGlass(c, w, h, cx, portY, d, p, sec, env);
                break;
            case Settings.PAIR_WARP:
                drawWiredWarpDrive(c, w, h, cx, cy, portY, d, p, sec, env);
                break;
            case Settings.PAIR_SONAR:
            default:
                drawWiredSonarPulse(c, w, h, cx, portY, d, p, sec, env);
                break;
        }
    }

    private void drawWiredMagSafePill(Canvas c, int w, int h, float cx, float portY,
                                      float d, float p, float sec, float env) {
        float rise = heroSpring.pos;
        float floatBob = bioBreath(sec, 0.3f) * 3.8f * d;
        float pillY = portY - 38f * d - rise * (h * 0.148f) + floatBob;
        float pillW = Math.min(w * 0.80f, 276f * d);
        float pillH = 82f * d;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Smooth damped radial ripples expanding from USB-C port
        for (int k = 0; k < 3; k++) {
            float wp = (sec * 0.72f + k * 0.333f) % 1f;
            float rad = (22f + easeOutCubic(wp) * 215f) * d;
            float wAlpha = smootherstep(0f, 0.12f, wp) * (1f - smootherstep(0.35f, 1f, wp)) * 0.56f * env;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((3.6f * (1f - wp) + 0.8f) * d);
            paint.setColor(withAlpha(k % 2 == 0 ? primaryColor : secondaryColor, wAlpha));
            c.drawCircle(cx, portY, rad, paint);
        }

        // Organic curved magnetic energy tether linking USB-C port to pill
        float sway = bioBreath(sec, 1.2f) * 8f * d;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx, portY, cx, pillY + pillH * 0.42f,
                new int[]{withAlpha(hotColor, 0.76f * env), withAlpha(primaryColor, 0.34f * env), Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - 22f * d, portY);
        path.quadTo(cx - 8f * d + sway, (portY + pillY) * 0.5f, cx - 16f * d, pillY + pillH * 0.36f);
        path.lineTo(cx + 16f * d, pillY + pillH * 0.36f);
        path.quadTo(cx + 8f * d + sway, (portY + pillY) * 0.5f, cx + 22f * d, portY);
        path.close();
        c.drawPath(path, paint);
        paint.setShader(null);

        // Wind-drifted rising sparks with trails
        drawDriftedParticles(c, 30, d, env, 0.88f);

        // Soft bioluminescent aura behind pill
        drawSoftGlow(c, cx, pillY, pillW * (0.76f + 0.05f * bioBreath(sec, 0f)), primaryColor, 0.44f * env);

        // Frosted obsidian pill body
        rect.set(cx - pillW * 0.5f, pillY - pillH * 0.5f, cx + pillW * 0.5f, pillY + pillH * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                Color.argb(Math.round(235 * env), 18, 23, 35),
                Color.argb(Math.round(242 * env), 9, 12, 20),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);

        // Top specular glass highlight inside pill
        rect2.set(rect.left + 8f * d, rect.top + 2.5f * d, rect.right - 8f * d, pillY);
        paint.setShader(new LinearGradient(cx, rect2.top, cx, rect2.bottom,
                Color.argb(Math.round(44 * env), 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect2, pillH * 0.42f, pillH * 0.42f, paint);

        // Luminous gradient border around pill
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.2f * d);
        paint.setShader(new LinearGradient(rect.left, pillY, rect.right, pillY,
                new int[]{withAlpha(primaryColor, 0.95f * env), withAlpha(hotColor, 0.92f * env), withAlpha(secondaryColor, 0.95f * env)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, paint);
        paint.setShader(null);

        // Left circular spring-driven progress gauge + vector lightning bolt
        float ringCx = rect.left + pillH * 0.5f + 4f * d;
        float ringR = 23f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4.5f * d);
        paint.setColor(withAlpha(primaryColor, 0.22f * env));
        c.drawCircle(ringCx, pillY, ringR, paint);

        float sweep = 360f * (level / 100f) * clamp01(gaugeSpring.pos);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(withAlpha(primaryColor, env));
        rect2.set(ringCx - ringR, pillY - ringR, ringCx + ringR, pillY + ringR);
        c.drawArc(rect2, -90f, Math.max(18f, sweep), false, paint);
        drawVectorBolt(c, ringCx, pillY, 20f * d * Math.max(0.1f, boltSpring.pos), env, true);

        // Right typography
        float textX = ringCx + ringR + 16f * d;
        int shown = displayLevel();
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(26f * d);
        textPaint.setAlpha(Math.round(255 * env));
        textPaint.setShadowLayer(8f * d, 0f, 1f * d, withAlpha(primaryColor, 0.5f * env));
        float numY = showWatts ? pillY - 2f * d : pillY + 9f * d;
        c.drawText(shown + "%", textX, numY, textPaint);
        textPaint.clearShadowLayer();
        textPaint.setTextAlign(Paint.Align.CENTER);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setTextSize(11.5f * d);
            subTextPaint.setAlpha(Math.round(208 * env));
            c.drawText(powerLabel, textX, pillY + 18f * d, subTextPaint);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawWiredHyperOsSurge(Canvas c, int w, int h, float cx, float cy, float portY,
                                       float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float ringR = 96f * d * scale;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Organic undulating fluid conduit rising from USB-C to turbine
        float beamTop = cy + ringR * 0.72f;
        float sway = bioBreath(sec, 0.9f) * 10f * d;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx, portY, cx, beamTop,
                new int[]{withAlpha(hotColor, 0.85f * env), withAlpha(primaryColor, 0.54f * env), Color.TRANSPARENT},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx - 28f * d, portY);
        path.cubicTo(cx - 10f * d + sway, portY - (portY - beamTop) * 0.35f,
                cx - 14f * d - sway * 0.6f, portY - (portY - beamTop) * 0.72f,
                cx - 22f * d, beamTop);
        path.lineTo(cx + 22f * d, beamTop);
        path.cubicTo(cx + 14f * d - sway * 0.6f, portY - (portY - beamTop) * 0.72f,
                cx + 10f * d + sway, portY - (portY - beamTop) * 0.35f,
                cx + 28f * d, portY);
        path.close();
        c.drawPath(path, paint);

        // Luminous curved center energy filament
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.2f * d);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(new LinearGradient(cx, portY, cx, beamTop,
                withAlpha(Color.WHITE, 0.92f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        path.reset();
        path.moveTo(cx, portY);
        path.quadTo(cx + sway * 0.6f, (portY + beamTop) * 0.5f, cx, beamTop);
        c.drawPath(path, paint);
        paint.setShader(null);

        // Wind-drifted high-energy particles ascending with inertia trails
        drawDriftedParticles(c, PARTICLE_COUNT, d, env, 0.95f);

        // Central HyperOS dual-turbine with breathing aura
        float breath = 1f + 0.045f * bioBreath(sec, 0f);
        drawSoftGlow(c, cx, cy, ringR * 1.68f * breath, primaryColor, 0.46f * env);
        drawFrostedGlassDisc(c, cx, cy, ringR * 0.88f, d, env, 0.85f);
        drawBloomSweepRing(c, cx, cy, ringR, 6.5f * d, sec * 245f, env, primaryColor, secondaryColor);
        drawBloomSweepRing(c, cx, cy, ringR * 1.16f, 3.0f * d, -sec * 165f + 120f, env * 0.80f, secondaryColor, accentColor);

        drawCenterReadout(c, cx, cy, d, env, 38f, 12f, true);
    }

    private void drawWiredColorOsLiquid(Canvas c, int w, int h, float cx, float portY,
                                        float d, float p, float sec, float env) {
        float targetH = h * (0.30f + 0.14f * (level / 100f));
        float waveH = targetH * Math.max(0f, heroSpring.pos);
        float baseY = h - waveH;

        drawSoftGlow(c, cx, h, w * (0.74f + 0.05f * bioBreath(sec, 0f)), primaryColor, 0.52f * env);

        // 3 overlapping smooth Bezier surface-tension liquid wave layers
        int steps = 28;
        for (int layer = 0; layer < 3; layer++) {
            float phaseShift = layer * 1.85f;
            float speed = (2.8f + layer * 1.05f) * (layer % 2 == 0 ? 1f : -1f);
            float amp = (13.5f - layer * 2.4f) * d;
            float yOff = (layer - 1) * 10f * d;

            path.reset();
            path.moveTo(0f, h);
            float prevWx = 0f;
            float prevWy = surfaceWaveY(0f, baseY + yOff, sec, speed, phaseShift, amp, layer, d);
            path.lineTo(prevWx, prevWy);

            for (int i = 1; i <= steps; i++) {
                float frac = i / (float) steps;
                float x = w * frac;
                float y = surfaceWaveY(frac, baseY + yOff, sec, speed, phaseShift, amp, layer, d);
                path.quadTo(prevWx, prevWy, (prevWx + x) * 0.5f, (prevWy + y) * 0.5f);
                prevWx = x;
                prevWy = y;
            }
            path.lineTo(w, prevWy);
            path.lineTo(w, h);
            path.close();

            paint.setStyle(Paint.Style.FILL);
            int topCol = layer == 2 ? hotColor : (layer == 1 ? primaryColor : secondaryColor);
            int botCol = layer == 2 ? primaryColor : secondaryColor;
            paint.setShader(new LinearGradient(0f, baseY - 26f * d, 0f, h,
                    withAlpha(topCol, (layer == 2 ? 0.64f : 0.34f) * env),
                    withAlpha(botCol, (layer == 2 ? 0.88f : 0.55f) * env),
                    Shader.TileMode.CLAMP));
            c.drawPath(path, paint);

            if (layer == 2) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.6f * d);
                paint.setShader(new LinearGradient(0f, baseY, w, baseY,
                        new int[]{withAlpha(secondaryColor, 0.42f * env), withAlpha(Color.WHITE, 0.94f * env), withAlpha(primaryColor, 0.42f * env)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                c.drawPath(path, paint);
            }
            paint.setShader(null);
        }

        // Effervescent wind-drifted bubbles with specular sheen
        for (int i = 0; i < 44; i++) {
            float u = clamp01(pLife[i] / Math.max(0.01f, pMaxLife[i]));
            float ba = (float) Math.pow(Math.sin(u * Math.PI), 1.3) * 0.84f * env;
            if (ba <= 0.01f) continue;
            float bx = px[i];
            float by = py[i];
            if (by < baseY - 28f * d) continue;
            float br = (2.2f + pSize[i] * 1.45f) * d * (0.65f + 0.35f * (1f - u));

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.24f));
            c.drawCircle(bx, by, br, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f * d);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.72f));
            c.drawCircle(bx, by, br, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(Color.WHITE, ba * 0.95f));
            c.drawCircle(bx - br * 0.3f, by - br * 0.3f, br * 0.22f, paint);
        }

        drawPortAnchor(c, cx, portY, d, sec, env);
        drawCenterReadout(c, cx, baseY + waveH * 0.44f, d, env, 42f, 12.5f, true);
    }

    private static float surfaceWaveY(float frac, float baseY, float sec, float speed,
                                      float phaseShift, float amp, int layer, float d) {
        float swell = (float) Math.sin(frac * Math.PI) * 14f * d;
        // 3 incommensurate surface-tension wave harmonics
        float h1 = (float) Math.sin(frac * 6.28f + sec * speed + phaseShift) * amp;
        float h2 = (float) Math.cos(frac * 11.4f - sec * 2.15f + layer * 1.3f) * (amp * 0.34f);
        float h3 = (float) Math.sin(frac * 18.7f + sec * 3.65f + phaseShift * 0.7f) * (amp * 0.14f);
        return baseY - swell + h1 + h2 + h3;
    }

    private void drawWiredNeonCyber(Canvas c, int w, int h, float cx, float cy, float portY,
                                    float d, float p, float sec, float env) {
        float grow = Math.max(0.1f, heroSpring.pos);
        float hexR = 98f * d * grow;

        drawPortAnchor(c, cx, portY, d, sec, env);

        float stemTop = cy + hexR;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(10f * d);
        paint.setColor(withAlpha(primaryColor, 0.22f * env));
        c.drawLine(cx, portY, cx, stemTop, paint);
        paint.setStrokeWidth(2.6f * d);
        paint.setColor(withAlpha(hotColor, 0.95f * env));
        c.drawLine(cx, portY, cx, stemTop, paint);

        for (int side = -1; side <= 1; side += 2) {
            float sx = cx + side * 26f * d;
            path.reset();
            path.moveTo(cx + side * 12f * d, portY);
            path.lineTo(sx, portY - 36f * d);
            path.lineTo(sx, stemTop + 26f * d);
            path.lineTo(cx + side * 14f * d, stemTop + 8f * d);
            paint.setStrokeWidth(1.6f * d);
            paint.setColor(withAlpha(secondaryColor, 0.58f * env));
            c.drawPath(path, paint);
        }

        // Smoothly accelerating luminous energy pulses climbing the conduit
        for (int i = 0; i < 6; i++) {
            float t = (sec * 1.35f + i / 6f) % 1f;
            float pyPos = portY - easeOutCubic(t) * (portY - stemTop);
            float pAlpha = smootherstep(0f, 0.15f, t) * (1f - smootherstep(0.75f, 1f, t)) * env;
            drawBloomCircle(c, cx, pyPos, 12f * d, hotColor, pAlpha);
        }

        drawDriftedParticles(c, 26, d, env, 0.65f);

        float breath = 1f + 0.045f * bioBreath(sec, 0.4f);
        drawSoftGlow(c, cx, cy, hexR * 1.65f * breath, primaryColor, 0.42f * env);

        buildPolygonPath(path, cx, cy, hexR * 1.12f, 6, -90f + sec * 14f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.5f * d);
        paint.setColor(withAlpha(secondaryColor, 0.46f * env));
        c.drawPath(path, paint);

        buildPolygonPath(path, cx, cy, hexR, 6, -90f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(Math.round(212 * env), 8, 12, 22));
        c.drawPath(path, paint);

        // Smooth breathing HUD scan beam
        float scanFrac = 0.5f + 0.5f * (float) Math.sin(sec * 2.4f);
        float scanY = cy - hexR * 0.68f + scanFrac * hexR * 1.36f;
        paint.setShader(new LinearGradient(cx - hexR * 0.75f, scanY, cx + hexR * 0.75f, scanY,
                new int[]{Color.TRANSPARENT, withAlpha(secondaryColor, 0.48f * env), Color.TRANSPARENT},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        rect.set(cx - hexR * 0.75f, scanY - 1.5f * d, cx + hexR * 0.75f, scanY + 1.5f * d);
        c.drawRect(rect, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8f * d);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawPath(path, paint);

        paint.setStrokeWidth(3.2f * d);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{primaryColor, secondaryColor, accentColor, primaryColor}, null));
        c.drawPath(path, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy, d, env, 36f, 11.5f, true);
    }

    private void drawWiredAuroraCurtain(Canvas c, int w, int h, float cx, float portY,
                                        float d, float p, float sec, float env, float envIn) {
        float curtainH = h * 0.54f * Math.max(0f, heroSpring.pos);
        float breath = 1f + 0.06f * bioBreath(sec, 0f);

        drawSoftGlow(c, cx, h + 16f * d, curtainH * 1.35f * breath, primaryColor, 0.58f * env);
        drawSoftGlow(c, cx - w * 0.24f, h, curtainH * 0.95f * breath, secondaryColor, 0.36f * env);
        drawSoftGlow(c, cx + w * 0.24f, h, curtainH * 0.95f * breath, accentColor, 0.36f * env);

        // 5 billowing cubic-Bezier silk aurora ribbons with dual-harmonic sway
        for (int r = 0; r < 5; r++) {
            float sway1 = (float) Math.sin(sec * (1.25f + r * 0.26f) + r * 1.3f) * (52f * d);
            float sway2 = (float) Math.cos(sec * (1.95f + r * 0.18f) - r * 0.9f) * (18f * d);
            float sway = sway1 + sway2;
            float rHeight = curtainH * (0.68f + (r % 3) * 0.16f);
            float baseSpread = (36f + r * 42f) * d;
            float topSpread = (92f + r * 52f) * d;

            path.reset();
            path.moveTo(cx - baseSpread, h + 10f * d);
            path.cubicTo(
                    cx - baseSpread + sway * 0.6f, h - rHeight * 0.45f,
                    cx - topSpread - sway * 0.5f, h - rHeight * 0.78f,
                    cx + sway * 0.8f, h - rHeight);
            path.cubicTo(
                    cx + topSpread + sway * 0.4f, h - rHeight * 0.72f,
                    cx + baseSpread - sway * 0.5f, h - rHeight * 0.38f,
                    cx + baseSpread, h + 10f * d);
            path.close();

            int col = (r % 3 == 0) ? primaryColor : (r % 3 == 1 ? secondaryColor : accentColor);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx, h, cx, h - rHeight,
                    new int[]{withAlpha(col, 0.44f * env), withAlpha(col, 0.22f * env), Color.TRANSPARENT},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f * d);
            paint.setShader(new LinearGradient(cx, h, cx, h - rHeight,
                    withAlpha(hotColor, 0.48f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            paint.setShader(null);
        }

        // Wind-drifted bioluminescent stardust motes
        drawDriftedParticles(c, 50, d, env, 0.85f);

        drawPortAnchor(c, cx, portY, d, sec, env);
        drawCenterReadout(c, cx, h - curtainH * 0.50f, d, env, 44f, 13f, true);
    }

    private void drawWiredPlasmaArcs(Canvas c, int w, int h, float cx, float coreY, float portY,
                                     float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float coreR = (84f + bioBreath(sec, 0.5f) * 4.5f) * d * scale;

        drawPortAnchor(c, cx, portY, d, sec, env);

        // Smooth Bezier-interpolated organic plasma tendrils rising from USB-C to core
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setShader(null);
        for (int b = 0; b < 5; b++) {
            path.reset();
            path.moveTo(cx, portY);
            int segs = 12;
            float spreadMul = (b == 0) ? 14f : (24f + b * 6f);
            float prevAx = cx;
            float prevAy = portY;
            for (int s = 1; s <= segs; s++) {
                float frac = s / (float) segs;
                float envMid = (float) Math.sin(frac * Math.PI);
                float j1 = (float) Math.sin(sec * 18f + s * 3.4f + b * 2.7f);
                float j2 = (float) Math.cos(sec * 11.5f - s * 2.1f + b * 4.1f);
                float x = cx + (j1 * 0.65f + j2 * 0.35f) * spreadMul * d * envMid;
                float y = portY - frac * (portY - (coreY + coreR * 0.7f));
                path.quadTo(prevAx, prevAy, (prevAx + x) * 0.5f, (prevAy + y) * 0.5f);
                prevAx = x;
                prevAy = y;
            }
            path.lineTo(prevAx, prevAy);

            paint.setStrokeWidth((b == 0 ? 11f : 6f) * d);
            paint.setColor(withAlpha(b % 2 == 0 ? primaryColor : secondaryColor, (b == 0 ? 0.36f : 0.22f) * env));
            c.drawPath(path, paint);

            paint.setStrokeWidth((b == 0 ? 3.0f : 1.5f) * d);
            paint.setColor(withAlpha(b == 0 ? Color.WHITE : hotColor, (b == 0 ? 0.96f : 0.75f) * env));
            c.drawPath(path, paint);
        }

        drawDriftedParticles(c, 44, d, env, 0.92f);

        drawBloomCircle(c, cx, coreY, coreR * 1.75f, primaryColor, 0.72f * env);
        drawFrostedGlassDisc(c, cx, coreY, coreR * 0.92f, d, env, 0.75f);
        drawBloomSweepRing(c, cx, coreY, coreR, 5f * d, sec * 270f, env, primaryColor, hotColor);

        drawCenterReadout(c, cx, coreY, d, env, 38f, 12f, true);
    }

    private void drawWiredPixelCapsule(Canvas c, int w, int h, float cx, float portY,
                                       float d, float p, float sec, float env) {
        float lift = heroSpring.pos;
        float floatBob = bioBreath(sec, 0.2f) * 3.0f * d;
        float cardW = Math.min(w * 0.84f, 320f * d);
        float cardH = 88f * d;
        float cardY = portY - 36f * d - lift * 88f * d + floatBob;

        drawSoftGlow(c, cx, portY, 114f * d, primaryColor, 0.36f * env);
        drawSoftGlow(c, cx, cardY, cardW * 0.64f, primaryColor, 0.30f * env);

        rect.set(cx - cardW * 0.5f, cardY - cardH * 0.5f, cx + cardW * 0.5f, cardY + cardH * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.argb(Math.round(240 * env), 20, 24, 34));
        c.drawRoundRect(rect, 32f * d, 32f * d, paint);

        float innerPad = 6f * d;
        float maxFillW = cardW - innerPad * 2f;
        float fillFrac = Math.max(0.14f, (level / 100f) * clamp01(gaugeSpring.pos));
        float fillW = maxFillW * fillFrac;
        rect2.set(rect.left + innerPad, rect.top + innerPad,
                rect.left + innerPad + fillW, rect.bottom - innerPad);

        paint.setShader(new LinearGradient(rect2.left, cardY, rect2.right, cardY,
                withAlpha(primaryColor, 0.22f * env),
                withAlpha(secondaryColor, 0.50f * env),
                Shader.TileMode.CLAMP));
        c.drawRoundRect(rect2, 26f * d, 26f * d, paint);
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * d);
        paint.setColor(Color.argb(Math.round(58 * env), 255, 255, 255));
        c.drawRoundRect(rect, 32f * d, 32f * d, paint);

        float badgeX = rect.left + 44f * d;
        drawSoftGlow(c, badgeX, cardY, 34f * d, primaryColor, 0.50f * env);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawCircle(badgeX, cardY, 22f * d, paint);
        drawVectorBolt(c, badgeX, cardY, 22f * d * Math.max(0.1f, boltSpring.pos), env, false);

        float textX = badgeX + 34f * d;
        int shown = displayLevel();
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(28f * d);
        textPaint.setAlpha(Math.round(255 * env));
        c.drawText(shown + "%", textX, showWatts ? cardY - 2f * d : cardY + 10f * d, textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);

        if (showWatts && powerLabel != null && !powerLabel.isEmpty()) {
            subTextPaint.setTextAlign(Paint.Align.LEFT);
            subTextPaint.setTextSize(12f * d);
            subTextPaint.setAlpha(Math.round(212 * env));
            c.drawText(powerLabel, textX, cardY + 20f * d, subTextPaint);
            subTextPaint.setTextAlign(Paint.Align.CENTER);
        }
    }

    private void drawWiredLiquidGlass(Canvas c, int w, int h, float cx, float portY,
                                      float d, float p, float sec, float env) {
        float rise = heroSpring.pos;
        float floatBob = bioBreath(sec, 0.7f) * 5.5f * d;
        float gy = portY - 40f * d - rise * (h * 0.30f) + floatBob;
        float r = 98f * d;

        drawPortAnchor(c, cx, portY, d, sec, env);

        float wakeAlpha = (1f - smootherstep(0.16f, 0.56f, p)) * 0.55f * env;
        if (wakeAlpha > 0.01f) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx, portY, cx, gy + r * 0.6f,
                    withAlpha(secondaryColor, wakeAlpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            path.reset();
            path.moveTo(cx - 26f * d, portY);
            path.quadTo(cx - 4f * d, (portY + gy + r) * 0.5f, cx - 22f * d, gy + r * 0.65f);
            path.lineTo(cx + 22f * d, gy + r * 0.65f);
            path.quadTo(cx + 4f * d, (portY + gy + r) * 0.5f, cx + 26f * d, portY);
            path.close();
            c.drawPath(path, paint);
            paint.setShader(null);
        }

        // Drifting refractive micro-droplets
        for (int i = 0; i < 24; i++) {
            float u = clamp01(pLife[i] / Math.max(0.01f, pMaxLife[i]));
            float da = (float) Math.pow(Math.sin(u * Math.PI), 1.3) * 0.68f * env;
            if (da <= 0.01f) continue;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.1f * d);
            paint.setColor(withAlpha(Color.WHITE, da));
            c.drawCircle(px[i], py[i], (1.8f + pSize[i] * 0.95f) * d, paint);
        }

        drawLiquidGlassOrb(c, cx, gy, r, d, sec, env);
    }

    private void drawWiredWarpDrive(Canvas c, int w, int h, float cx, float cy, float portY,
                                    float d, float p, float sec, float env) {
        drawPortAnchor(c, cx, portY, d, sec, env);
        drawSoftGlow(c, cx, cy, 178f * d * (1f + 0.05f * bioBreath(sec, 0f)), primaryColor, 0.38f * env);

        // Hyperspace vertical light-streaks with smooth fade envelopes
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (1.15f + pSpeed[i] * 0.95f) + pPhase[i]) % 1f;
            float easeT = t * t;
            float sx = cx + pSpread[i] * (w * 0.48f);
            float sy = h - easeT * (h + 90f * d);
            float len = (24f + pDepth[i] * 78f) * d * (0.4f + t * 0.9f);
            float alpha = (float) Math.pow(Math.sin(t * Math.PI), 1.25) * (0.45f + pDepth[i] * 0.55f) * env;
            int col = (i % 4 == 0) ? Color.WHITE : (i % 2 == 0 ? primaryColor : secondaryColor);

            paint.setStrokeWidth((1.0f + pDepth[i] * 2.0f) * d);
            paint.setShader(new LinearGradient(sx, sy, sx, sy + len,
                    withAlpha(col, alpha), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawLine(sx, sy, sx, sy + len, paint);
        }
        paint.setShader(null);

        float barW = 160f * d * Math.max(0.1f, heroSpring.pos);
        float barY = cy + 62f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4f * d);
        paint.setColor(withAlpha(primaryColor, 0.25f * env));
        c.drawLine(cx - barW * 0.5f, barY, cx + barW * 0.5f, barY, paint);

        float fillW = barW * (level / 100f) * clamp01(gaugeSpring.pos);
        paint.setShader(new LinearGradient(cx - barW * 0.5f, barY, cx - barW * 0.5f + fillW, barY,
                withAlpha(primaryColor, env), withAlpha(hotColor, env), Shader.TileMode.CLAMP));
        c.drawLine(cx - barW * 0.5f, barY, cx - barW * 0.5f + fillW, barY, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy - 8f * d, d, env, 44f, 12.5f, true);
    }

    private void drawWiredSonarPulse(Canvas c, int w, int h, float cx, float portY,
                                     float d, float p, float sec, float env) {
        drawPortAnchor(c, cx, portY, d, sec, env);

        float maxRad = Math.max(w * 0.62f, 290f * d);
        for (int k = 0; k < 5; k++) {
            float rp = (sec * 0.62f + k * 0.20f) % 1f;
            float rad = 28f * d + easeOutCubic(rp) * maxRad;
            float alpha = smootherstep(0f, 0.12f, rp) * (1f - smootherstep(0.30f, 1f, rp)) * env;
            int col = (k % 2 == 0) ? primaryColor : secondaryColor;

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((12f * (1f - rp) + 2f) * d);
            paint.setColor(withAlpha(col, alpha * 0.24f));
            c.drawCircle(cx, portY, rad, paint);
            paint.setStrokeWidth((3.2f * (1f - rp) + 1.0f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), alpha * 0.90f));
            c.drawCircle(cx, portY, rad, paint);
        }

        drawDriftedParticles(c, 34, d, env, 0.82f);
        drawCenterReadout(c, cx, portY - 195f * d, d, env, 42f, 12.5f, true);
    }

    // =========================================================================
    // 10 WIRELESS ANIMATIONS — RADIATING FROM CENTER WIRELESS COIL
    // =========================================================================

    private void drawWirelessAnimation(Canvas c, int w, int h, float cx, float cy, float d,
                                       float p, float sec, float env, float envIn) {
        switch (style) {
            case Settings.PAIR_MAGSAFE:
                drawWirelessMagSafe(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_HYPEROS:
                drawWirelessHyperOsVortex(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_COLOROS:
                drawWirelessColorOsOrb(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_NEON_CYBER:
                drawWirelessNeonRadar(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_AURORA:
                drawWirelessAuroraHalo(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_PLASMA:
                drawWirelessPlasmaVortex(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_PIXEL:
                drawWirelessPixelRing(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_LIQUID_GLASS:
                drawWirelessLiquidGlass(c, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_WARP:
                drawWirelessWarpTunnel(c, w, h, cx, cy, d, p, sec, env);
                break;
            case Settings.PAIR_SONAR:
            default:
                drawWirelessSonarCoil(c, cx, cy, d, p, sec, env);
                break;
        }
    }

    private void drawWirelessMagSafe(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float breath = 1f + 0.025f * bioBreath(sec, 0f);
        float rad = 112f * d * scale * breath;

        // Smooth magnetic snap-in shockwave on entry
        if (p < 0.48f) {
            float sp = easeOutCubic(p / 0.48f);
            float sa = smootherstep(0f, 0.08f, sp) * (1f - smootherstep(0.25f, 1f, sp)) * 0.85f * env;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((5f * (1f - sp) + 1f) * d);
            paint.setColor(withAlpha(hotColor, sa));
            c.drawCircle(cx, cy, rad * (0.95f + sp * 0.72f), paint);
        }

        drawSoftGlow(c, cx, cy, rad * 1.78f, primaryColor, 0.54f * env);
        drawFrostedGlassDisc(c, cx, cy, rad * 0.96f, d, env, 0.90f);

        float arcR = rad - 13f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(11f * d);
        paint.setColor(withAlpha(primaryColor, 0.18f * env));
        c.drawCircle(cx, cy, arcR, paint);

        float sweep = Math.max(20f, 360f * (level / 100f) * clamp01(gaugeSpring.pos));
        rect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
        paint.setStrokeCap(Paint.Cap.ROUND);

        paint.setStrokeWidth(22f * d);
        paint.setColor(withAlpha(primaryColor, 0.24f * env));
        c.drawArc(rect, -90f, sweep, false, paint);

        paint.setStrokeWidth(11f * d);
        c.save();
        c.rotate(-90f, cx, cy);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{withAlpha(primaryColor, env), withAlpha(secondaryColor, env), withAlpha(hotColor, env)},
                new float[]{0f, 0.65f, 1f}));
        c.drawArc(rect, 0f, sweep, false, paint);
        paint.setShader(null);
        c.restore();

        double tipRad = Math.toRadians(-90f + sweep);
        float tipX = cx + (float) Math.cos(tipRad) * arcR;
        float tipY = cy + (float) Math.sin(tipRad) * arcR;
        drawBloomCircle(c, tipX, tipY, 16f * d, hotColor, 0.86f * env);

        float notchY = cy + rad + 18f * d;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(withAlpha(primaryColor, 0.56f * env));
        rect2.set(cx - 3.5f * d, notchY - 10f * d, cx + 3.5f * d, notchY + 10f * d);
        c.drawRoundRect(rect2, 3.5f * d, 3.5f * d, paint);

        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessHyperOsVortex(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float r1 = 102f * d * scale;
        float r2 = 128f * d * scale;

        drawSoftGlow(c, cx, cy, r2 * (1.55f + 0.06f * bioBreath(sec, 0f)), primaryColor, 0.48f * env);

        // Real orbital inertia particles spiraling into the wireless coil
        drawDriftedParticles(c, PARTICLE_COUNT, d, env, 0.92f);

        drawFrostedGlassDisc(c, cx, cy, r1 * 0.90f, d, env, 0.85f);
        drawBloomSweepRing(c, cx, cy, r1, 6.5f * d, sec * 255f, env, primaryColor, secondaryColor);
        drawBloomSweepRing(c, cx, cy, r2, 3.5f * d, -sec * 175f + 90f, env * 0.85f, secondaryColor, accentColor);

        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessColorOsOrb(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float breathe = 1f + 0.036f * bioBreath(sec, 0.4f);
        float r = 104f * d * scale * breathe;

        for (int k = 0; k < 4; k++) {
            float rp = (sec * 0.65f + k * 0.25f) % 1f;
            float rr = r * (0.92f + easeOutCubic(rp) * 0.84f);
            float ra = smootherstep(0f, 0.12f, rp) * (1f - smootherstep(0.32f, 1f, rp)) * 0.56f * env;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((4f * (1f - rp) + 0.8f) * d);
            paint.setColor(withAlpha(k % 2 == 0 ? hotColor : secondaryColor, ra));
            c.drawCircle(cx, cy, rr, paint);
        }

        drawSoftGlow(c, cx, cy, r * 1.72f, primaryColor, 0.56f * env);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx - r * 0.25f, cy - r * 0.25f, r * 1.3f,
                new int[]{
                        withAlpha(hotColor, 0.85f * env),
                        withAlpha(primaryColor, 0.88f * env),
                        withAlpha(secondaryColor, 0.92f * env),
                        Color.argb(Math.round(215 * env), 12, 18, 32)
                },
                new float[]{0f, 0.35f, 0.72f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        c.save();
        path.reset();
        path.addCircle(cx, cy, r, Path.Direction.CW);
        c.clipPath(path);
        for (int i = 0; i < 3; i++) {
            c.save();
            c.rotate(sec * (34f + i * 20f) * (i % 2 == 0 ? 1 : -1), cx, cy);
            paint.setShader(new RadialGradient(
                    cx + r * 0.28f, cy - r * 0.18f, r * 0.85f,
                    withAlpha(Color.WHITE, 0.26f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            rect.set(cx - r * 0.8f, cy - r * 0.5f, cx + r * 1.1f, cy + r * 0.6f);
            c.drawOval(rect, paint);
            c.restore();
        }
        c.restore();
        paint.setShader(null);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4.5f * d);
        paint.setColor(Color.argb(Math.round(165 * env), 255, 255, 255));
        rect.set(cx - r * 0.84f, cy - r * 0.84f, cx + r * 0.84f, cy + r * 0.84f);
        c.drawArc(rect, 205f, 58f, false, paint);

        drawDriftedParticles(c, 32, d, env, 0.78f);
        drawCenterReadout(c, cx, cy, d, env, 40f, 11.5f, true);
    }

    private void drawWirelessNeonRadar(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float rad = 118f * d * scale;

        drawSoftGlow(c, cx, cy, rad * (1.55f + 0.05f * bioBreath(sec, 0f)), primaryColor, 0.42f * env);
        drawFrostedGlassDisc(c, cx, cy, rad * 0.78f, d, env, 0.70f);

        c.save();
        c.rotate(sec * 138f, cx, cy);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, withAlpha(primaryColor, 0.28f * env), withAlpha(hotColor, 0.52f * env)},
                new float[]{0f, 0.74f, 0.96f, 1f}));
        c.drawCircle(cx, cy, rad, paint);
        paint.setShader(null);
        c.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        for (int i = 0; i < 36; i++) {
            double a = Math.toRadians(i * 10f - sec * 18f);
            boolean major = (i % 3 == 0);
            float rIn = rad + (major ? 4f : 7f) * d;
            float rOut = rad + (major ? 14f : 11f) * d;
            paint.setStrokeWidth((major ? 2.2f : 1.1f) * d);
            paint.setColor(withAlpha(major ? hotColor : secondaryColor, (major ? 0.85f : 0.45f) * env));
            c.drawLine(cx + (float) Math.cos(a) * rIn, cy + (float) Math.sin(a) * rIn,
                    cx + (float) Math.cos(a) * rOut, cy + (float) Math.sin(a) * rOut, paint);
        }

        for (int ring = 0; ring < 3; ring++) {
            float rr = rad - ring * 14f * d;
            float rot = (ring % 2 == 0 ? 1 : -1) * sec * (70f + ring * 42f);
            int col = (ring == 0) ? primaryColor : (ring == 1 ? secondaryColor : accentColor);
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr);

            paint.setStrokeWidth((8f - ring * 1.5f) * d);
            paint.setColor(withAlpha(col, 0.22f * env));
            for (int seg = 0; seg < 4; seg++) {
                c.drawArc(rect, rot + seg * 90f, 54f, false, paint);
            }
            paint.setStrokeWidth((3.2f - ring * 0.6f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.25f), (0.95f - ring * 0.15f) * env));
            for (int seg = 0; seg < 4; seg++) {
                c.drawArc(rect, rot + seg * 90f, 54f, false, paint);
            }
        }

        drawCenterReadout(c, cx, cy, d, env, 36f, 11f, true);
    }

    private void drawWirelessAuroraHalo(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float baseR = 104f * d * scale;

        drawSoftGlow(c, cx, cy, baseR * (1.92f + 0.08f * bioBreath(sec, 0f)), primaryColor, 0.48f * env);

        // 4 smooth quadratic-Bezier undulating silk aurora ribbons
        for (int layer = 0; layer < 4; layer++) {
            int col = (layer == 0) ? primaryColor : (layer == 1 ? secondaryColor : (layer == 2 ? accentColor : hotColor));
            float phase = layer * 1.55f;
            float rotSpd = (layer % 2 == 0 ? 1f : -1f) * (1.15f + layer * 0.32f);

            buildSmoothClosedBlobPath(path, cx, cy, baseR + (layer - 1.5f) * 10f * d,
                    sec, phase, rotSpd, 13.5f * d, 6.5f * d, 48);

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((20f - layer * 2.5f) * d);
            paint.setColor(withAlpha(col, 0.22f * env));
            c.drawPath(path, paint);

            paint.setStrokeWidth(2.4f * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), 0.82f * env));
            c.drawPath(path, paint);
        }

        drawDriftedParticles(c, 46, d, env, 0.85f);
        drawFrostedGlassDisc(c, cx, cy, baseR * 0.86f, d, env, 0.72f);
        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessPlasmaVortex(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float coreR = 92f * d * scale;

        drawBloomCircle(c, cx, cy, coreR * (1.85f + 0.06f * bioBreath(sec, 0f)), primaryColor, 0.62f * env);

        // 4 smooth Bezier rotating plasma arms
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(null);
        for (int arm = 0; arm < 4; arm++) {
            path.reset();
            float prevAx = 0f, prevAy = 0f;
            for (int s = 0; s <= 22; s++) {
                float frac = s / 22f;
                float jitter = (float) Math.sin(sec * 18f + s * 2.0f + arm * 3f) * (4.5f * d * frac);
                double ang = Math.toRadians(arm * 90f + sec * 225f + frac * 165f);
                float rr = (48f + frac * 112f) * d * scale + jitter;
                float x = cx + (float) Math.cos(ang) * rr;
                float y = cy + (float) Math.sin(ang) * rr;
                if (s == 0) {
                    path.moveTo(x, y);
                    prevAx = x;
                    prevAy = y;
                } else {
                    path.quadTo(prevAx, prevAy, (prevAx + x) * 0.5f, (prevAy + y) * 0.5f);
                    prevAx = x;
                    prevAy = y;
                }
            }
            path.lineTo(prevAx, prevAy);

            int col = (arm % 2 == 0) ? primaryColor : secondaryColor;
            paint.setStrokeWidth(11f * d);
            paint.setColor(withAlpha(col, 0.26f * env));
            c.drawPath(path, paint);

            paint.setStrokeWidth(3.2f * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.55f), 0.92f * env));
            c.drawPath(path, paint);
        }

        drawDriftedParticles(c, 48, d, env, 0.90f);
        drawFrostedGlassDisc(c, cx, cy, coreR * 0.92f, d, env, 0.78f);
        drawBloomSweepRing(c, cx, cy, coreR, 4.5f * d, -sec * 265f, env, secondaryColor, hotColor);
        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessPixelRing(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float rad = 102f * d * scale * (1f + 0.02f * bioBreath(sec, 0f));

        drawSoftGlow(c, cx, cy, rad * 1.55f, primaryColor, 0.38f * env);
        drawFrostedGlassDisc(c, cx, cy, rad, d, env, 0.65f);

        float arcR = rad - 9f * d;
        paint.setStyle(Paint.Style.STROKE);
        paint.setShader(null);
        paint.setStrokeWidth(7.5f * d);
        paint.setColor(withAlpha(primaryColor, 0.18f * env));
        c.drawCircle(cx, cy, arcR, paint);

        float sweep = Math.max(16f, 360f * (level / 100f) * clamp01(gaugeSpring.pos));
        rect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(new LinearGradient(cx, cy - arcR, cx, cy + arcR,
                withAlpha(hotColor, env), withAlpha(primaryColor, env), Shader.TileMode.CLAMP));
        c.drawArc(rect, -90f, sweep, false, paint);
        paint.setShader(null);

        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessLiquidGlass(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float r = 108f * d * scale * (1f + 0.024f * bioBreath(sec, 0.5f));

        for (int k = 0; k < 3; k++) {
            float rp = (sec * 0.52f + k * 0.333f) % 1f;
            float rr = r * (0.98f + easeOutCubic(rp) * 0.68f);
            float ra = smootherstep(0f, 0.14f, rp) * (1f - smootherstep(0.32f, 1f, rp)) * env;
            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth(1.8f * d);
            paint.setColor(Color.argb(Math.round(115 * ra), 255, 255, 255));
            c.drawCircle(cx, cy, rr, paint);
        }

        drawLiquidGlassOrb(c, cx, cy, r, d, sec, env);
    }

    private void drawLiquidGlassOrb(Canvas c, float cx, float cy, float r, float d, float sec, float env) {
        float breath = 1f + 0.05f * bioBreath(sec, 0.2f);
        drawSoftGlow(c, cx - 8f * d, cy - 6f * d, r * 1.55f * breath, primaryColor, 0.38f * env);
        drawSoftGlow(c, cx + 8f * d, cy + 6f * d, r * 1.55f * breath, secondaryColor, 0.34f * env);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                new int[]{
                        Color.argb(Math.round(115 * env), 255, 255, 255),
                        Color.argb(Math.round(48 * env), 210, 230, 255),
                        Color.argb(Math.round(78 * env), 16, 24, 42)
                },
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);

        double ca = sec * 1.05;
        float caX = cx + (float) Math.cos(ca) * r * 0.25f;
        float caY = cy + (float) Math.sin(ca) * r * 0.25f;
        paint.setShader(new RadialGradient(caX, caY, r * 0.95f,
                withAlpha(hotColor, 0.30f * env), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 0.98f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.6f * d);
        paint.setShader(new SweepGradient(cx, cy,
                new int[]{
                        Color.argb(Math.round(230 * env), 255, 255, 255),
                        withAlpha(secondaryColor, 0.85f * env),
                        Color.argb(Math.round(140 * env), 255, 255, 255),
                        withAlpha(accentColor, 0.85f * env),
                        Color.argb(Math.round(230 * env), 255, 255, 255)
                }, null));
        c.drawCircle(cx, cy, r, paint);
        paint.setShader(null);

        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(4.2f * d);
        paint.setColor(Color.argb(Math.round(195 * env), 255, 255, 255));
        rect.set(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f);
        c.drawArc(rect, 202f, 54f, false, paint);

        paint.setStrokeWidth(2.4f * d);
        paint.setColor(withAlpha(secondaryColor, 0.72f * env));
        c.drawArc(rect, 25f, 45f, false, paint);

        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessWarpTunnel(Canvas c, int w, int h, float cx, float cy,
                                        float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float coreR = 92f * d * scale;
        float maxDist = Math.max(w, h) * 0.56f;

        drawSoftGlow(c, cx, cy, coreR * (1.90f + 0.06f * bioBreath(sec, 0f)), primaryColor, 0.46f * env);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            float t = (sec * (0.88f + pSpeed[i] * 0.78f) + pPhase[i]) % 1f;
            float inv = 1f - t;
            double ang = Math.toRadians(pAngle[i]);
            float rOuter = coreR * 0.9f + inv * inv * maxDist;
            float trailLen = (26f + inv * 78f) * d;
            float rInner = Math.max(coreR * 0.85f, rOuter - trailLen);

            float x1 = cx + (float) Math.cos(ang) * rOuter;
            float y1 = cy + (float) Math.sin(ang) * rOuter;
            float x2 = cx + (float) Math.cos(ang) * rInner;
            float y2 = cy + (float) Math.sin(ang) * rInner;

            float alpha = (float) Math.pow(Math.sin(t * Math.PI), 1.25) * 0.92f * env;
            int col = (i % 4 == 0) ? Color.WHITE : (i % 2 == 0 ? primaryColor : secondaryColor);
            paint.setStrokeWidth((1.1f + (1f - inv) * 2.2f) * d);
            paint.setShader(new LinearGradient(x1, y1, x2, y2,
                    Color.TRANSPARENT, withAlpha(col, alpha), Shader.TileMode.CLAMP));
            c.drawLine(x1, y1, x2, y2, paint);
        }
        paint.setShader(null);

        drawFrostedGlassDisc(c, cx, cy, coreR * 0.92f, d, env, 0.82f);
        drawBloomSweepRing(c, cx, cy, coreR, 5f * d, sec * 210f, env, primaryColor, hotColor);

        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private void drawWirelessSonarCoil(Canvas c, float cx, float cy, float d, float p, float sec, float env) {
        float scale = Math.max(0.1f, heroSpring.pos);
        float coreR = 88f * d * scale;

        drawSoftGlow(c, cx, cy, coreR * (1.85f + 0.06f * bioBreath(sec, 0f)), primaryColor, 0.44f * env);

        for (int k = 0; k < 5; k++) {
            float rp = (sec * 0.58f + k * 0.20f) % 1f;
            float rad = coreR * 0.88f + easeOutCubic(rp) * 158f * d;
            float alpha = smootherstep(0f, 0.12f, rp) * (1f - smootherstep(0.32f, 1f, rp)) * env;
            int col = (k % 2 == 0) ? primaryColor : secondaryColor;

            paint.setStyle(Paint.Style.STROKE);
            paint.setShader(null);
            paint.setStrokeWidth((10f * (1f - rp) + 2f) * d);
            paint.setColor(withAlpha(col, alpha * 0.24f));
            c.drawCircle(cx, cy, rad, paint);

            paint.setStrokeWidth((3.0f * (1f - rp) + 0.9f) * d);
            paint.setColor(withAlpha(blendColor(col, Color.WHITE, 0.35f), alpha * 0.92f));
            c.drawCircle(cx, cy, rad, paint);
        }

        drawDriftedParticles(c, 28, d, env, 0.76f);
        drawFrostedGlassDisc(c, cx, cy, coreR * 0.94f, d, env, 0.80f);
        drawBloomSweepRing(c, cx, cy, coreR, 4.2f * d, sec * 130f, env * 0.86f, primaryColor, secondaryColor);
        drawCenterReadout(c, cx, cy, d, env, 38f, 11.5f, true);
    }

    private static void buildPolygonPath(Path out, float cx, float cy, float r, int sides, float startDeg) {
        out.reset();
        for (int i = 0; i < sides; i++) {
            double a = Math.toRadians(startDeg + i * (360f / sides));
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) out.moveTo(x, y);
            else out.lineTo(x, y);
        }
        out.close();
    }
}
