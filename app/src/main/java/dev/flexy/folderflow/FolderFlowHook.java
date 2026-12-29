package dev.flexy.folderflow;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

public final class FolderFlowHook {
    private static final String[] TARGET_CONTAINERS = new String[] {
            "com.honeyspace.ui.honeypots.folder.presentation.open.OpenFullFolderContainer",
            "com.honeyspace.ui.honeypots.folder.presentation.open.OpenPopupFolderContainer"
    };

    private static volatile boolean installed = false;
    private static final WeakHashMap<View, Long> lastAnimMs = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> listenerAttached = new WeakHashMap<>();
    private static final WeakHashMap<View, ViewOutlineProvider> originalOutlineProviders = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> originalClipToOutline = new WeakHashMap<>();
    private static final WeakHashMap<View, Float> originalElevation = new WeakHashMap<>();
    private static final WeakHashMap<View, ShapeOverlayDrawable> activeOverlays = new WeakHashMap<>();
    private static final WeakHashMap<View, View.OnLayoutChangeListener> overlayLayoutListeners = new WeakHashMap<>();

    public static void install(ClassLoader cl) {
        if (installed || cl == null) return;
        synchronized (FolderFlowHook.class) {
            if (installed) return;
            installed = true;

            Set<Method> hookedMethods = new HashSet<>();
            int hookedTargets = 0;

            for (String className : TARGET_CONTAINERS) {
                Class<?> cls = XposedHelpers.findClassIfExists(className, cl);
                if (cls == null) {
                    continue;
                }
                hookedTargets++;

                // 1. Hook constructors of the exact target container to attach a zero-overhead attach listener
                try {
                    XposedBridge.hookAllConstructors(cls, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (param.thisObject instanceof View) {
                                    ensureAttachListener((View) param.thisObject);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                } catch (Throwable t) {
                    XposedBridge.log("FolderFlow: hook constructors failed for " + className + ": " + t);
                }

                // 2. Directly hook onAttachedToWindow if declared on cls or a com.honeyspace.* superclass
                Method attachMethod = findHoneySpaceDeclaredMethod(cls, "onAttachedToWindow");
                if (attachMethod != null && hookedMethods.add(attachMethod)) {
                    try {
                        XposedBridge.hookMethod(attachMethod, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    if (!(param.thisObject instanceof View)) return;
                                    View v = (View) param.thisObject;
                                    if (!isExactTargetContainer(v)) return;
                                    if (v.getVisibility() == View.VISIBLE) {
                                        triggerFolderOpen(v);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable t) {
                        XposedBridge.log("FolderFlow: hook onAttachedToWindow failed for " + className + ": " + t);
                    }
                }

                // 3. Directly hook setVisibility if declared on cls or a com.honeyspace.* superclass
                Method visMethod = findHoneySpaceDeclaredMethod(cls, "setVisibility", int.class);
                if (visMethod != null && hookedMethods.add(visMethod)) {
                    try {
                        XposedBridge.hookMethod(visMethod, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                try {
                                    if (!(param.thisObject instanceof View)) return;
                                    View v = (View) param.thisObject;
                                    if (!isExactTargetContainer(v)) return;
                                    int newVis = (Integer) param.args[0];
                                    if (newVis == View.VISIBLE && v.getVisibility() != View.VISIBLE) {
                                        param.setObjectExtra("ff_trigger", Boolean.TRUE);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }

                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    if (!Boolean.TRUE.equals(param.getObjectExtra("ff_trigger"))) return;
                                    View v = (View) param.thisObject;
                                    if (v != null && v.getVisibility() == View.VISIBLE && isExactTargetContainer(v)) {
                                        triggerFolderOpen(v);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable t) {
                        XposedBridge.log("FolderFlow: hook setVisibility failed for " + className + ": " + t);
                    }
                }

                // 4. Directly hook onVisibilityChanged if declared on cls or a com.honeyspace.* superclass
                Method onVisMethod = findHoneySpaceDeclaredMethod(cls, "onVisibilityChanged", View.class, int.class);
                if (onVisMethod != null && hookedMethods.add(onVisMethod)) {
                    try {
                        XposedBridge.hookMethod(onVisMethod, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    if (!(param.thisObject instanceof View)) return;
                                    View v = (View) param.thisObject;
                                    if (!isExactTargetContainer(v)) return;
                                    int vis = (Integer) param.args[1];
                                    if (vis == View.VISIBLE && v.isAttachedToWindow()) {
                                        triggerFolderOpen(v);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
                    } catch (Throwable t) {
                        XposedBridge.log("FolderFlow: hook onVisibilityChanged failed for " + className + ": " + t);
                    }
                }
            }

            XposedBridge.log("FolderFlow: targeted " + hookedTargets + " HoneySpace open folder container(s)");
        }
    }

    private static Method findHoneySpaceDeclaredMethod(Class<?> start, String name, Class<?>... params) {
        Class<?> cur = start;
        while (cur != null && cur.getName().startsWith("com.honeyspace.")) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ignored) {
                break;
            }
            cur = cur.getSuperclass();
        }
        return null;
    }

    private static boolean isExactTargetContainer(View v) {
        if (v == null) return false;
        String name = v.getClass().getName();
        for (String target : TARGET_CONTAINERS) {
            if (target.equals(name)) return true;
        }
        return false;
    }

    private static void ensureAttachListener(final View v) {
        if (v == null || !isExactTargetContainer(v)) return;
        synchronized (listenerAttached) {
            if (Boolean.TRUE.equals(listenerAttached.get(v))) return;
            listenerAttached.put(v, Boolean.TRUE);
        }
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                if (view.getVisibility() == View.VISIBLE) {
                    triggerFolderOpen(view);
                }
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                // Clean up pending animations so recycled views start fresh
                try {
                    view.animate().cancel();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void triggerFolderOpen(final View v) {
        try {
            Settings cfg = RemoteSettings.get(v.getContext());
            if (!cfg.enabled) {
                restoreDefaultShape(v);
                return;
            }

            long now = SystemClock.uptimeMillis();
            synchronized (lastAnimMs) {
                Long prev = lastAnimMs.get(v);
                if (prev != null && now - prev < 260L) return;
                lastAnimMs.put(v, now);
            }

            v.post(() -> {
                try {
                    if (v.getVisibility() == View.VISIBLE && v.isAttachedToWindow()) {
                        applyFolderShape(v, cfg);
                        animateFolderOpen(v, cfg);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    // -------------------------------------------------------------------------
    // Custom Folder Shapes (0..5)
    // -------------------------------------------------------------------------

    public static void applyFolderShape(final View target, final Settings cfg) {
        if (target == null || cfg == null) return;
        try {
            if (!cfg.enabled || cfg.shape == Settings.SHAPE_DEFAULT) {
                restoreDefaultShape(target);
                return;
            }

            // Capture original outline/clip/elevation once
            synchronized (originalOutlineProviders) {
                if (!originalOutlineProviders.containsKey(target)) {
                    originalOutlineProviders.put(target, target.getOutlineProvider());
                    originalClipToOutline.put(target, target.getClipToOutline());
                    originalElevation.put(target, target.getElevation());
                }
            }

            final int shape = cfg.shape;
            final float density = target.getResources().getDisplayMetrics().density;

            target.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w <= 0 || h <= 0) return;

                    switch (shape) {
                        case Settings.SHAPE_SQUIRCLE_GLASS: {
                            Path p = buildSquirclePath(0f, 0f, w, h, 4.2f);
                            outline.setPath(p);
                            break;
                        }
                        case Settings.SHAPE_PILL_FLOAT: {
                            int inset = Math.round(4f * density);
                            int iw = Math.max(2, w - inset * 2);
                            int ih = Math.max(2, h - inset * 2);
                            float r = Math.min(iw, ih) * 0.42f;
                            outline.setRoundRect(inset, inset, w - inset, h - inset, r);
                            break;
                        }
                        case Settings.SHAPE_ORGANIC_DROP: {
                            Path p = buildOrganicDropPath(0f, 0f, w, h);
                            outline.setPath(p);
                            break;
                        }
                        case Settings.SHAPE_DIAMOND_OCTAGON: {
                            Path p = buildOctagonPath(0f, 0f, w, h);
                            outline.setPath(p);
                            break;
                        }
                        case Settings.SHAPE_CINEMA_CARD: {
                            float r = 18f * density;
                            outline.setRoundRect(0, 0, w, h, r);
                            break;
                        }
                        default: {
                            outline.setRect(0, 0, w, h);
                            break;
                        }
                    }
                }
            });
            target.setClipToOutline(true);

            // Elevation enhancement for floating/cinema shapes
            float baseElev = 0f;
            synchronized (originalOutlineProviders) {
                Float orig = originalElevation.get(target);
                if (orig != null) baseElev = orig;
            }
            if (shape == Settings.SHAPE_CINEMA_CARD) {
                target.setElevation(Math.max(baseElev, 14f * density));
            } else if (shape == Settings.SHAPE_PILL_FLOAT || shape == Settings.SHAPE_SQUIRCLE_GLASS) {
                target.setElevation(Math.max(baseElev, 8f * density));
            } else {
                target.setElevation(baseElev);
            }

            // Specular / geometric border overlay (via ViewOverlay, never overwrites background)
            attachShapeOverlay(target, shape, density);
            target.invalidateOutline();
        } catch (Throwable ignored) {
        }
    }

    public static void restoreDefaultShape(View target) {
        if (target == null) return;
        try {
            removeShapeOverlay(target);
            synchronized (originalOutlineProviders) {
                if (originalOutlineProviders.containsKey(target)) {
                    ViewOutlineProvider origProvider = originalOutlineProviders.get(target);
                    Boolean origClip = originalClipToOutline.get(target);
                    Float origElev = originalElevation.get(target);
                    target.setOutlineProvider(origProvider != null ? origProvider : ViewOutlineProvider.BACKGROUND);
                    target.setClipToOutline(origClip != null && origClip);
                    if (origElev != null) {
                        target.setElevation(origElev);
                    }
                }
            }
            target.invalidateOutline();
        } catch (Throwable ignored) {
        }
    }

    private static void attachShapeOverlay(final View target, int shape, float density) {
        removeShapeOverlay(target);
        final ShapeOverlayDrawable overlay = new ShapeOverlayDrawable(shape, density);
        int w = target.getWidth();
        int h = target.getHeight();
        if (w > 0 && h > 0) {
            overlay.setBounds(0, 0, w, h);
        }
        target.getOverlay().add(overlay);

        View.OnLayoutChangeListener lcl = (v, left, top, right, bottom, ol, ot, or, ob) -> {
            int nw = right - left;
            int nh = bottom - top;
            if (nw > 0 && nh > 0) {
                overlay.setBounds(0, 0, nw, nh);
                v.invalidateOutline();
            }
        };
        target.addOnLayoutChangeListener(lcl);

        synchronized (activeOverlays) {
            activeOverlays.put(target, overlay);
            overlayLayoutListeners.put(target, lcl);
        }
    }

    private static void removeShapeOverlay(View target) {
        if (target == null) return;
        ShapeOverlayDrawable prev;
        View.OnLayoutChangeListener prevLcl;
        synchronized (activeOverlays) {
            prev = activeOverlays.remove(target);
            prevLcl = overlayLayoutListeners.remove(target);
        }
        if (prev != null) {
            try {
                target.getOverlay().remove(prev);
            } catch (Throwable ignored) {
            }
        }
        if (prevLcl != null) {
            try {
                target.removeOnLayoutChangeListener(prevLcl);
            } catch (Throwable ignored) {
            }
        }
    }

    // Mathematical super-ellipse (Lamé curve) squircle path
    private static Path buildSquirclePath(float left, float top, float right, float bottom, float exponent) {
        Path path = new Path();
        float cx = (left + right) * 0.5f;
        float cy = (top + bottom) * 0.5f;
        float rx = (right - left) * 0.5f;
        float ry = (bottom - top) * 0.5f;
        if (rx <= 0f || ry <= 0f) return path;

        int steps = 72;
        double invN = 2.0 / exponent;
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            double cosT = Math.cos(theta);
            double sinT = Math.sin(theta);
            float x = cx + (float) (Math.signum(cosT) * Math.pow(Math.abs(cosT), invN) * rx);
            float y = cy + (float) (Math.signum(sinT) * Math.pow(Math.abs(sinT), invN) * ry);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    // Sculpted asymmetric organic drop contour
    private static Path buildOrganicDropPath(float left, float top, float right, float bottom) {
        Path path = new Path();
        float w = right - left;
        float h = bottom - top;
        float minD = Math.min(w, h);
        float rLarge = minD * 0.36f;
        float rSmall = minD * 0.14f;
        float[] radii = new float[] {
                rLarge, rLarge,   // top-left: generous curve
                rSmall, rSmall,   // top-right: sculpted corner
                rLarge, rLarge,   // bottom-right: generous curve
                rSmall, rSmall    // bottom-left: sculpted corner
        };
        path.addRoundRect(new RectF(left, top, right, bottom), radii, Path.Direction.CW);
        return path;
    }

    // Futuristic 8-sided chamfered diamond octagon
    private static Path buildOctagonPath(float left, float top, float right, float bottom) {
        Path path = new Path();
        float w = right - left;
        float h = bottom - top;
        float c = Math.min(w, h) * 0.16f;
        path.moveTo(left + c, top);
        path.lineTo(right - c, top);
        path.lineTo(right, top + c);
        path.lineTo(right, bottom - c);
        path.lineTo(right - c, bottom);
        path.lineTo(left + c, bottom);
        path.lineTo(left, bottom - c);
        path.lineTo(left, top + c);
        path.close();
        return path;
    }

    private static final class ShapeOverlayDrawable extends Drawable {
        private final int shape;
        private final float density;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path cachedPath = new Path();
        private final RectF tempRect = new RectF();
        private int lastW = -1;
        private int lastH = -1;

        ShapeOverlayDrawable(int shape, float density) {
            this.shape = shape;
            this.density = density;
            strokePaint.setStyle(Paint.Style.STROKE);
            accentPaint.setStyle(Paint.Style.FILL);
        }

        private void rebuildGeometry(int w, int h) {
            lastW = w;
            lastH = h;
            cachedPath.reset();
            float strokeW = (shape == Settings.SHAPE_DIAMOND_OCTAGON ? 1.8f : 1.5f) * density;
            float half = strokeW * 0.5f;
            strokePaint.setStrokeWidth(strokeW);

            switch (shape) {
                case Settings.SHAPE_SQUIRCLE_GLASS: {
                    cachedPath.set(buildSquirclePath(half, half, w - half, h - half, 4.2f));
                    strokePaint.setShader(new LinearGradient(
                            0f, 0f, w, h,
                            new int[] {
                                    Color.argb(195, 255, 255, 255),
                                    Color.argb(65, 224, 242, 254),
                                    Color.argb(30, 255, 255, 255),
                                    Color.argb(120, 167, 243, 208)
                            },
                            new float[] { 0f, 0.35f, 0.72f, 1f },
                            Shader.TileMode.CLAMP));
                    break;
                }
                case Settings.SHAPE_PILL_FLOAT: {
                    float inset = 4f * density + half;
                    float iw = Math.max(2f, w - inset * 2f);
                    float ih = Math.max(2f, h - inset * 2f);
                    float r = Math.min(iw, ih) * 0.42f;
                    tempRect.set(inset, inset, w - inset, h - inset);
                    cachedPath.addRoundRect(tempRect, r, r, Path.Direction.CW);
                    strokePaint.setShader(new LinearGradient(
                            0f, inset, 0f, h - inset,
                            Color.argb(165, 255, 255, 255),
                            Color.argb(55, 148, 163, 184),
                            Shader.TileMode.CLAMP));
                    break;
                }
                case Settings.SHAPE_ORGANIC_DROP: {
                    cachedPath.set(buildOrganicDropPath(half, half, w - half, h - half));
                    strokePaint.setShader(new LinearGradient(
                            0f, 0f, w, h,
                            new int[] {
                                    Color.argb(185, 167, 243, 208),
                                    Color.argb(110, 125, 211, 252),
                                    Color.argb(165, 196, 181, 253)
                            },
                            null,
                            Shader.TileMode.CLAMP));
                    break;
                }
                case Settings.SHAPE_DIAMOND_OCTAGON: {
                    cachedPath.set(buildOctagonPath(half, half, w - half, h - half));
                    strokePaint.setShader(new LinearGradient(
                            0f, 0f, w, h,
                            new int[] {
                                    Color.argb(215, 255, 255, 255),
                                    Color.argb(135, 56, 189, 248),
                                    Color.argb(190, 255, 255, 255)
                            },
                            null,
                            Shader.TileMode.CLAMP));
                    break;
                }
                case Settings.SHAPE_CINEMA_CARD: {
                    float r = 18f * density;
                    tempRect.set(half, half, w - half, h - half);
                    cachedPath.addRoundRect(tempRect, r, r, Path.Direction.CW);
                    strokePaint.setShader(new LinearGradient(
                            0f, 0f, 0f, h,
                            Color.argb(170, 255, 255, 255),
                            Color.argb(70, 255, 255, 255),
                            Shader.TileMode.CLAMP));
                    break;
                }
                default:
                    break;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 2 || h <= 2) return;
            if (w != lastW || h != lastH) {
                rebuildGeometry(w, h);
            }
            if (!cachedPath.isEmpty()) {
                canvas.drawPath(cachedPath, strokePaint);
            }
            // Subtle specular top glint on Cinema Card
            if (shape == Settings.SHAPE_CINEMA_CARD) {
                float barW = w * 0.28f;
                float barH = 2.5f * density;
                float bx = (w - barW) * 0.5f;
                float by = 5f * density;
                accentPaint.setColor(Color.argb(140, 255, 255, 255));
                tempRect.set(bx, by, bx + barW, by + barH);
                canvas.drawRoundRect(tempRect, barH, barH, accentPaint);
            }
        }

        @Override public void setAlpha(int alpha) { strokePaint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { strokePaint.setColorFilter(colorFilter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // -------------------------------------------------------------------------
    // Spectacular Organic Folder Animations (0..5)
    // -------------------------------------------------------------------------

    public static void animateFolderOpen(final View target, final Settings cfg) {
        if (target == null || cfg == null) return;
        try {
            target.animate().cancel();
            final float origRootAlpha = target.getAlpha() > 0.05f ? target.getAlpha() : 1f;
            resetTransforms(target, origRootAlpha);

            float density = target.getResources().getDisplayMetrics().density;
            float bounceFactor = cfg.bounce / 100f; // 0..1
            long dur = Math.max(150L, Math.min(700L, cfg.durationMs));

            TimeInterpolator springInterp = bounceFactor > 0.06f
                    ? new OvershootInterpolator(0.55f + bounceFactor * 1.45f)
                    : new PathInterpolator(0.20f, 0.96f, 0.28f, 1.0f);
            TimeInterpolator smoothInterp = new PathInterpolator(0.18f, 0.94f, 0.26f, 1.0f);

            final AnimatorListenerAdapter cleanRootReset = new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    resetTransforms(target, origRootAlpha);
                }

                @Override
                public void onAnimationCancel(Animator animation) {
                    resetTransforms(target, origRootAlpha);
                }
            };

            switch (cfg.style) {
                case Settings.STYLE_SPRING_BLOOM_3D: {
                    target.setCameraDistance(12000f * density);
                    target.setRotationX(16f);
                    target.setRotationY(-10f);
                    target.setScaleX(0.74f);
                    target.setScaleY(0.74f);
                    target.setAlpha(0f);
                    target.animate()
                            .rotationX(0f)
                            .rotationY(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(origRootAlpha)
                            .setDuration(dur)
                            .setInterpolator(springInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsRadialBloom(target, dur, springInterp);
                    break;
                }
                case Settings.STYLE_ORIGAMI_UNFOLD: {
                    target.setCameraDistance(9000f * density);
                    if (target.getHeight() > 0) {
                        target.setPivotX(target.getWidth() * 0.5f);
                        target.setPivotY(target.getHeight() * 0.28f);
                    }
                    target.setRotationX(-40f);
                    target.setRotationY(22f);
                    target.setScaleX(0.78f);
                    target.setScaleY(0.68f);
                    target.setAlpha(0.10f);
                    target.animate()
                            .rotationX(0f)
                            .rotationY(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(origRootAlpha)
                            .setDuration(Math.round(dur * 1.08f))
                            .setInterpolator(springInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsOrigami(target, dur, springInterp, density);
                    break;
                }
                case Settings.STYLE_VORTEX_ORBITAL: {
                    target.setRotation(-12f);
                    target.setScaleX(0.76f);
                    target.setScaleY(0.76f);
                    target.setAlpha(0f);
                    target.animate()
                            .rotation(0f)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(origRootAlpha)
                            .setDuration(dur)
                            .setInterpolator(springInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsVortexOrbital(target, dur, springInterp, density);
                    break;
                }
                case Settings.STYLE_CASCADE_WAVE: {
                    target.setScaleX(0.88f);
                    target.setScaleY(0.88f);
                    target.setAlpha(0.18f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(origRootAlpha)
                            .setDuration(Math.round(dur * 0.84f))
                            .setInterpolator(smoothInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsCascadeWave(target, dur, springInterp, density);
                    break;
                }
                case Settings.STYLE_DEPTH_WARP_LENS: {
                    target.setCameraDistance(7500f * density);
                    target.setScaleX(0.56f);
                    target.setScaleY(0.56f);
                    target.setTranslationY(42f * density);
                    target.setRotationX(24f);
                    target.setAlpha(0f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .translationY(0f)
                            .rotationX(0f)
                            .alpha(origRootAlpha)
                            .setDuration(Math.round(dur * 1.05f))
                            .setInterpolator(bounceFactor > 0.25f ? springInterp : smoothInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsDepthParallax(target, dur, smoothInterp);
                    break;
                }
                case Settings.STYLE_LIQUID_POP:
                default: {
                    TimeInterpolator popInterp = bounceFactor > 0.04f
                            ? new OvershootInterpolator(0.85f + bounceFactor * 1.55f)
                            : new DecelerateInterpolator(2.1f);
                    target.setScaleX(0.68f);
                    target.setScaleY(0.74f);
                    target.setAlpha(0f);
                    target.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(origRootAlpha)
                            .setDuration(Math.round(dur * 0.92f))
                            .setInterpolator(popInterp)
                            .setListener(cleanRootReset)
                            .start();
                    animateIconsLiquidPop(target, dur, popInterp);
                    break;
                }
            }
        } catch (Throwable ignored) {
            resetTransforms(target, 1f);
        }
    }

    // -------------------------------------------------------------------------
    // Icon Grid Stagger Helpers (NEVER clobber intentional child alpha!)
    // -------------------------------------------------------------------------

    private static List<View> collectIconChildren(View root) {
        List<View> out = new ArrayList<>();
        if (!(root instanceof ViewGroup)) return out;
        collectIconTargets((ViewGroup) root, out, 0);
        return out;
    }

    private static void collectIconTargets(ViewGroup group, List<View> out, int depth) {
        if (depth > 4 || out.size() >= 20) return;
        int count = group.getChildCount();
        for (int i = 0; i < count && out.size() < 20; i++) {
            View c = group.getChildAt(i);
            if (c == null || c.getVisibility() != View.VISIBLE) continue;
            if (c instanceof EditText) continue; // never animate folder title input
            String clsName = c.getClass().getName();
            if (clsName.contains("Title") || clsName.contains("Header") || clsName.contains("Indicator")) {
                continue;
            }
            boolean looksLikeIcon = clsName.contains("IconView")
                    || clsName.contains("AppIcon")
                    || clsName.contains("Shortcut")
                    || clsName.contains("BubbleTextView");
            if (looksLikeIcon) {
                out.add(c);
            } else if (c instanceof ViewGroup && ((ViewGroup) c).getChildCount() > 0 && depth < 3) {
                collectIconTargets((ViewGroup) c, out, depth + 1);
            } else if (!(c instanceof ViewGroup) && depth >= 1 && c.getWidth() > 0 && c.getHeight() > 0) {
                // Preview mockup icons (leaf views inside rows)
                out.add(c);
            }
        }
    }

    private static float[] centerRelativeTo(View child, View root) {
        float x = child.getLeft() + child.getWidth() * 0.5f;
        float y = child.getTop() + child.getHeight() * 0.5f;
        View cur = child;
        int guard = 0;
        while (cur.getParent() instanceof View && cur.getParent() != root && guard++ < 6) {
            cur = (View) cur.getParent();
            x += cur.getLeft();
            y += cur.getTop();
        }
        return new float[] { x, y };
    }

    private static void animateIconsRadialBloom(View root, long dur, TimeInterpolator interp) {
        List<View> items = collectIconChildren(root);
        if (items.isEmpty()) return;
        float cx = root.getWidth() * 0.5f;
        float cy = root.getHeight() * 0.5f;
        float maxDist = Math.max(1f, (float) Math.hypot(cx, cy));

        for (final View child : items) {
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;
            float[] pos = centerRelativeTo(child, root);
            float distNorm = Math.min(1f, (float) Math.hypot(pos[0] - cx, pos[1] - cy) / maxDist);
            long delay = Math.round(distNorm * 95f);

            child.animate().cancel();
            child.setScaleX(0.58f);
            child.setScaleY(0.58f);
            child.setAlpha(0f);
            child.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(origAlpha)
                    .setStartDelay(delay)
                    .setDuration(Math.max(140L, Math.round(dur * 0.82f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static void animateIconsOrigami(View root, long dur, TimeInterpolator interp, float density) {
        List<View> items = collectIconChildren(root);
        for (int i = 0; i < items.size(); i++) {
            final View child = items.get(i);
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;

            child.animate().cancel();
            child.setCameraDistance(6000f * density);
            child.setRotationX(-28f);
            child.setScaleX(0.76f);
            child.setScaleY(0.76f);
            child.setAlpha(origAlpha * 0.15f);
            child.animate()
                    .rotationX(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(origAlpha)
                    .setStartDelay(i * 14L)
                    .setDuration(Math.max(150L, Math.round(dur * 0.85f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static void animateIconsVortexOrbital(View root, long dur, TimeInterpolator interp, float density) {
        List<View> items = collectIconChildren(root);
        if (items.isEmpty()) return;
        float cx = root.getWidth() * 0.5f;
        float cy = root.getHeight() * 0.5f;

        for (int i = 0; i < items.size(); i++) {
            final View child = items.get(i);
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;

            float[] pos = centerRelativeTo(child, root);
            float dx = pos[0] - cx;
            float dy = pos[1] - cy;
            // Gentle tangential + inward spiral offset
            float tx = (-dy * 0.22f) - (dx * 0.14f);
            float ty = (dx * 0.22f) - (dy * 0.14f);
            float maxOffset = 28f * density;
            tx = Math.max(-maxOffset, Math.min(maxOffset, tx));
            ty = Math.max(-maxOffset, Math.min(maxOffset, ty));

            child.animate().cancel();
            child.setTranslationX(tx);
            child.setTranslationY(ty);
            child.setRotation(-24f);
            child.setScaleX(0.62f);
            child.setScaleY(0.62f);
            child.setAlpha(0f);
            child.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .rotation(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(origAlpha)
                    .setStartDelay(i * 16L)
                    .setDuration(Math.max(160L, Math.round(dur * 0.90f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static void animateIconsCascadeWave(final View root, long dur, TimeInterpolator interp, float density) {
        List<View> items = collectIconChildren(root);
        if (items.isEmpty()) return;

        // Sort diagonally by (x + y) so wave sweeps top-left -> bottom-right
        Collections.sort(items, new Comparator<View>() {
            @Override
            public int compare(View a, View b) {
                float[] pa = centerRelativeTo(a, root);
                float[] pb = centerRelativeTo(b, root);
                return Float.compare(pa[0] + pa[1], pb[0] + pb[1]);
            }
        });

        for (int i = 0; i < items.size(); i++) {
            final View child = items.get(i);
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;

            child.animate().cancel();
            child.setScaleX(0.54f);
            child.setScaleY(0.54f);
            child.setTranslationY(18f * density);
            child.setAlpha(0f);
            child.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .alpha(origAlpha)
                    .setStartDelay(i * 22L)
                    .setDuration(Math.max(150L, Math.round(dur * 0.82f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static void animateIconsDepthParallax(View root, long dur, TimeInterpolator interp) {
        List<View> items = collectIconChildren(root);
        for (int i = 0; i < items.size(); i++) {
            final View child = items.get(i);
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;

            child.animate().cancel();
            child.setScaleX(0.76f);
            child.setScaleY(0.76f);
            child.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(i * 10L)
                    .setDuration(Math.max(140L, Math.round(dur * 0.78f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static void animateIconsLiquidPop(View root, long dur, TimeInterpolator interp) {
        List<View> items = collectIconChildren(root);
        for (int i = 0; i < items.size(); i++) {
            final View child = items.get(i);
            final float origAlpha = child.getAlpha();
            if (origAlpha <= 0.02f) continue;

            child.animate().cancel();
            child.setScaleX(0.80f);
            child.setScaleY(0.80f);
            child.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(i * 9L)
                    .setDuration(Math.max(130L, Math.round(dur * 0.76f)))
                    .setInterpolator(interp)
                    .setListener(makeChildResetListener(child, origAlpha))
                    .start();
        }
    }

    private static AnimatorListenerAdapter makeChildResetListener(final View child, final float origAlpha) {
        return new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                resetTransforms(child, origAlpha);
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                resetTransforms(child, origAlpha);
            }
        };
    }

    private static void resetTransforms(View v, float targetAlpha) {
        if (v == null) return;
        try {
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.setTranslationX(0f);
            v.setTranslationY(0f);
            v.setRotation(0f);
            v.setRotationX(0f);
            v.setRotationY(0f);
            v.setAlpha(targetAlpha);
            if (v.getWidth() > 0 && v.getHeight() > 0) {
                v.setPivotX(v.getWidth() * 0.5f);
                v.setPivotY(v.getHeight() * 0.5f);
            }
        } catch (Throwable ignored) {
        }
    }
}
