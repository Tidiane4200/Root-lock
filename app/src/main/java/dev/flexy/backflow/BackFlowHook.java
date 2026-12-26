package dev.flexy.backflow;

import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.View;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;

public final class BackFlowHook {
    private static final String[] KNOWN_CLASSES = new String[] {
            "com.android.systemui.navigationbar.gestural.NavigationBarEdgePanel",
            "com.android.systemui.navigationbar.gestural.SamsungBackPanel",
            "com.android.systemui.navigationbar.gestural.BackPanel"
    };

    private static final Set<Class<?>> directlyHooked = Collections.synchronizedSet(new HashSet<>());
    private static final WeakHashMap<View, Boolean> lastTriggeredMap = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> lastHapticMsMap = new WeakHashMap<>();
    private static volatile boolean viewHookInstalled = false;

    public static void install(ClassLoader cl) {
        if (cl == null) return;
        for (String clsName : KNOWN_CLASSES) {
            try {
                Class<?> cls = XposedHelpers.findClassIfExists(clsName, cl);
                if (cls != null && directlyHooked.add(cls)) {
                    XposedHelpers.findAndHookMethod(cls, "onDraw", Canvas.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            handleOnDraw(param, true);
                        }
                    });
                    XposedBridge.log("BackFlow: hooked " + clsName);
                }
            } catch (Throwable t) {
                XposedBridge.log("BackFlow: hook " + clsName + " failed: " + t);
            }
        }

        if (!viewHookInstalled) {
            synchronized (BackFlowHook.class) {
                if (!viewHookInstalled) {
                    try {
                        XposedHelpers.findAndHookMethod(View.class, "onDraw", Canvas.class, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                handleOnDraw(param, false);
                            }
                        });
                        viewHookInstalled = true;
                        XposedBridge.log("BackFlow: installed View.onDraw fallback hook");
                    } catch (Throwable t) {
                        XposedBridge.log("BackFlow: View.onDraw hook failed: " + t);
                    }
                }
            }
        }
    }

    private static void handleOnDraw(XC_MethodHook.MethodHookParam param, boolean direct) {
        try {
            Object self = param.thisObject;
            if (!(self instanceof View)) return;
            View view = (View) self;
            if (!direct) {
                if (directlyHooked.contains(view.getClass())) return;
                String clsName = view.getClass().getName();
                if (!clsName.contains("BackPanel") && !clsName.contains("EdgePanel")) {
                    return;
                }
            }

            if (param.args == null || param.args.length < 1 || !(param.args[0] instanceof Canvas)) return;
            Canvas canvas = (Canvas) param.args[0];

            Settings cfg = RemoteSettings.get(view.getContext());
            if (!cfg.enabled) return;

            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) return;

            boolean isLeft = readBooleanField(view, new String[] {"mIsLeftPanel", "isLeftPanel", "mLeftPanel"}, true);
            boolean triggered = readBooleanField(view, new String[] {"mTriggerBack", "triggerBack", "mTriggered"}, false);
            float progress = readProgress(view, w, triggered);

            if (progress <= 0.01f) {
                synchronized (lastTriggeredMap) {
                    lastTriggeredMap.put(view, Boolean.FALSE);
                }
                param.setResult(null);
                return;
            }

            if (cfg.hapticOnTrigger) {
                maybeTriggerHaptic(view, triggered);
            }

            float density = view.getResources().getDisplayMetrics().density;
            drawBackIndicator(canvas, w, h, isLeft, progress, triggered, cfg, density);
            param.setResult(null);
        } catch (Throwable ignored) {
        }
    }

    private static void maybeTriggerHaptic(View view, boolean triggered) {
        try {
            boolean prev;
            synchronized (lastTriggeredMap) {
                Boolean b = lastTriggeredMap.get(view);
                prev = b != null && b;
                lastTriggeredMap.put(view, triggered);
            }
            if (triggered && !prev) {
                long now = SystemClock.uptimeMillis();
                synchronized (lastHapticMsMap) {
                    Long last = lastHapticMsMap.get(view);
                    if (last != null && now - last < 120L) return;
                    lastHapticMsMap.put(view, now);
                }
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean readBooleanField(Object obj, String[] names, boolean def) {
        for (String name : names) {
            try {
                return XposedHelpers.getBooleanField(obj, name);
            } catch (Throwable ignored) {
            }
        }
        return def;
    }

    private static float readFloatField(Object obj, String[] names, float def) {
        for (String name : names) {
            try {
                return XposedHelpers.getFloatField(obj, name);
            } catch (Throwable ignored) {
            }
        }
        return def;
    }

    private static float readProgress(View view, int width, boolean triggered) {
        float cur = readFloatField(view, new String[] {"mCurrentTranslation", "currentTranslation", "mDesiredTranslation"}, -1f);
        float max = readFloatField(view, new String[] {"mMaxTranslation", "maxTranslation", "mTriggerThreshold"}, -1f);
        if (cur >= 0f && max > 1f) {
            return clamp(cur / max, 0f, 1f);
        }
        float directProgress = readFloatField(view, new String[] {"mProgress", "progress", "mArrowAlpha", "mCurrentAlpha"}, -1f);
        if (directProgress >= 0f) {
            return clamp(directProgress, 0f, 1f);
        }
        float alpha = view.getAlpha();
        if (alpha <= 0.02f) return 0f;
        return triggered ? 1f : clamp(alpha, 0.25f, 0.9f);
    }

    public static void drawBackIndicator(Canvas canvas, int w, int h, boolean isLeft,
                                         float progress, boolean triggered, Settings cfg, float density) {
        float p = clamp(progress, 0f, 1f);
        if (p <= 0.005f) return;

        float scale = (cfg.sizeScale / 100f) * (triggered ? 1.08f : (0.78f + 0.22f * p));
        int accent = cfg.resolveAccentColor();
        int alpha = Math.round(255f * clamp(p * 1.25f, 0f, 1f));

        float cy = h * 0.5f;
        float edgeMargin = 14f * density * (cfg.sizeScale / 100f);
        float travel = Math.min(w * 0.42f, 44f * density) * p;
        float cx = isLeft ? (edgeMargin + travel) : (w - edgeMargin - travel);

        canvas.save();
        switch (cfg.style) {
            case Settings.STYLE_LIQUID_GLASS:
                drawLiquidGlass(canvas, cx, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
            case Settings.STYLE_PIXEL_EXPRESSIVE:
                drawPixelExpressive(canvas, w, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
            case Settings.STYLE_IOS_CHEVRON:
                drawIosChevron(canvas, cx, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
            case Settings.STYLE_NEON_GLOW:
                drawNeonGlow(canvas, cx, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
            case Settings.STYLE_POINT_MINIMAL:
                drawPointMinimal(canvas, cx, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
            case Settings.STYLE_ARC_AURORE:
            default:
                drawArcAurore(canvas, w, cy, isLeft, p, triggered, accent, alpha, scale, density);
                break;
        }
        canvas.restore();
    }

    private static void drawLiquidGlass(Canvas c, float cx, float cy, boolean isLeft, float p,
                                        boolean triggered, int accent, int alpha, float scale, float dp) {
        float rw = 21f * dp * scale;
        float rh = 24f * dp * scale;
        RectF rect = new RectF(cx - rw, cy - rh, cx + rw, cy + rh);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        int topCol = triggered ? withAlpha(accent, Math.round(alpha * 0.72f)) : withAlpha(Color.WHITE, Math.round(alpha * 0.28f));
        int botCol = triggered ? withAlpha(darken(accent, 0.7f), Math.round(alpha * 0.85f)) : withAlpha(accent, Math.round(alpha * 0.35f));
        fill.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, topCol, botCol, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, rw, rw, fill);

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1.4f * dp);
        border.setColor(withAlpha(Color.WHITE, Math.round(alpha * 0.72f)));
        c.drawRoundRect(rect, rw, rw, border);

        int chevronCol = (accent == Color.WHITE && triggered) ? Color.parseColor("#111318") : Color.WHITE;
        drawChevron(c, cx, cy, isLeft, 7.5f * dp * scale, 2.4f * dp * scale, withAlpha(chevronCol, alpha));
    }

    private static void drawPixelExpressive(Canvas c, int w, float cy, boolean isLeft, float p,
                                            boolean triggered, int accent, int alpha, float scale, float dp) {
        float reach = (18f + 34f * p) * dp * scale;
        float halfH = (36f + 10f * p) * dp * scale;
        float edgeX = isLeft ? 0f : w;
        float tipX = isLeft ? reach : (w - reach);

        Path blob = new Path();
        blob.moveTo(edgeX, cy - halfH);
        blob.cubicTo(edgeX, cy - halfH * 0.48f, tipX, cy - halfH * 0.42f, tipX, cy);
        blob.cubicTo(tipX, cy + halfH * 0.42f, edgeX, cy + halfH * 0.48f, edgeX, cy + halfH);
        blob.close();

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(withAlpha(triggered ? accent : blend(accent, Color.parseColor("#1C1E26"), 0.55f), Math.round(alpha * 0.92f)));
        c.drawPath(blob, fill);

        float arrowX = isLeft ? (reach * 0.52f) : (w - reach * 0.52f);
        int chevronCol = (accent == Color.WHITE && triggered) ? Color.parseColor("#111318") : Color.WHITE;
        drawChevron(c, arrowX, cy, isLeft, 7f * dp * scale, 2.5f * dp * scale, withAlpha(chevronCol, alpha));
    }

    private static void drawIosChevron(Canvas c, float cx, float cy, boolean isLeft, float p,
                                       boolean triggered, int accent, int alpha, float scale, float dp) {
        float r = 18f * dp * scale;
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(withAlpha(Color.parseColor("#14161D"), Math.round(alpha * (triggered ? 0.80f : 0.55f))));
        c.drawCircle(cx, cy, r, bg);

        int col = triggered ? accent : Color.WHITE;
        drawChevron(c, cx, cy, isLeft, 8.2f * dp * scale, 2.7f * dp * scale, withAlpha(col, alpha));
    }

    private static void drawNeonGlow(Canvas c, float cx, float cy, boolean isLeft, float p,
                                     boolean triggered, int accent, int alpha, float scale, float dp) {
        float r = 19f * dp * scale;

        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setColor(withAlpha(accent, Math.round(alpha * (triggered ? 0.65f : 0.42f))));
        try {
            glow.setMaskFilter(new BlurMaskFilter(10f * dp * scale, BlurMaskFilter.Blur.NORMAL));
        } catch (Throwable ignored) {
        }
        c.drawCircle(cx, cy, r * 1.15f, glow);

        Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
        core.setColor(withAlpha(Color.parseColor("#0D0F18"), Math.round(alpha * 0.82f)));
        c.drawCircle(cx, cy, r, core);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth((triggered ? 2.4f : 1.7f) * dp);
        ring.setColor(withAlpha(accent, alpha));
        c.drawCircle(cx, cy, r, ring);

        drawChevron(c, cx, cy, isLeft, 7.5f * dp * scale, 2.4f * dp * scale, withAlpha(Color.WHITE, alpha));
    }

    private static void drawPointMinimal(Canvas c, float cx, float cy, boolean isLeft, float p,
                                         boolean triggered, int accent, int alpha, float scale, float dp) {
        float dotR = (triggered ? 5.5f : 4.2f) * dp * scale;
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(withAlpha(accent, alpha));
        c.drawCircle(cx, cy, dotR, dot);

        float ringR = (12f + 4f * p) * dp * scale;
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.6f * dp);
        ring.setColor(withAlpha(accent, Math.round(alpha * (triggered ? 0.9f : 0.45f))));
        c.drawCircle(cx, cy, ringR, ring);

        float offset = (isLeft ? 10f : -10f) * dp * scale;
        drawChevron(c, cx + offset, cy, isLeft, 5.5f * dp * scale, 2.0f * dp * scale, withAlpha(Color.WHITE, alpha));
    }

    private static void drawArcAurore(Canvas c, int w, float cy, boolean isLeft, float p,
                                      boolean triggered, int accent, int alpha, float scale, float dp) {
        float arcR = (30f + 12f * p) * dp * scale;
        float edgeX = isLeft ? -arcR * 0.45f : (w + arcR * 0.45f);
        RectF oval = new RectF(edgeX - arcR, cy - arcR, edgeX + arcR, cy + arcR);

        Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth((triggered ? 5.2f : 3.6f) * dp * scale);
        arcPaint.setColor(withAlpha(accent, alpha));
        float startAngle = isLeft ? -62f : 118f;
        c.drawArc(oval, startAngle, 124f, false, arcPaint);

        float arrowX = isLeft ? (18f + 12f * p) * dp * scale : (w - (18f + 12f * p) * dp * scale);
        drawChevron(c, arrowX, cy, isLeft, 6.8f * dp * scale, 2.3f * dp * scale, withAlpha(Color.WHITE, alpha));
    }

    private static void drawChevron(Canvas c, float cx, float cy, boolean isLeft,
                                    float size, float stroke, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(stroke);
        p.setColor(color);

        Path path = new Path();
        if (isLeft) {
            // Arrow pointing right (pulling from left edge -> go back)
            path.moveTo(cx - size * 0.35f, cy - size * 0.72f);
            path.lineTo(cx + size * 0.42f, cy);
            path.lineTo(cx - size * 0.35f, cy + size * 0.72f);
        } else {
            // Arrow pointing left (pulling from right edge -> go back)
            path.moveTo(cx + size * 0.35f, cy - size * 0.72f);
            path.lineTo(cx - size * 0.42f, cy);
            path.lineTo(cx + size * 0.35f, cy + size * 0.72f);
        }
        c.drawPath(path, p);
    }

    private static int withAlpha(int color, int a) {
        return Color.argb(Math.max(0, Math.min(255, a)), Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int darken(int color, float factor) {
        return Color.argb(Color.alpha(color),
                Math.round(Color.red(color) * factor),
                Math.round(Color.green(color) * factor),
                Math.round(Color.blue(color) * factor));
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        return Color.argb(255,
                Math.round(Color.red(c1) * inv + Color.red(c2) * ratio),
                Math.round(Color.green(c1) * inv + Color.green(c2) * ratio),
                Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
