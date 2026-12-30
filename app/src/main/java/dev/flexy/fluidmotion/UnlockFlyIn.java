package dev.flexy.fluidmotion;

import android.graphics.Camera;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

final class UnlockFlyIn implements Choreographer.FrameCallback {
    private static final String CELL_LAYOUT = "com.honeyspace.ui.common.CellLayout";
    private static final String STUB = "com.android.systemui.shared.system.smartspace.ILauncherUnlockAnimationController$Stub";
    private static final String JANK_MONITOR = "com.android.systemui.shared.system.InteractionJankMonitorWrapper";
    private static final UnlockFlyIn INSTANCE = new UnlockFlyIn();
    private static volatile boolean hooked;

    private Class<?> cellLayout;
    private long lastNs;
    private boolean running;
    private long startNs;

    // Settings snapshot
    private boolean enabled = Settings.DEF_UNLOCK_ENABLED;
    private int model = Settings.DEF_UNLOCK_MODEL;
    private long durationNs = Settings.DEF_UNLOCK_DURATION * 1_000_000L;
    private int bounce = Settings.DEF_UNLOCK_BOUNCE;
    private float stiffness = Settings.DEF_UNLOCK_STIFFNESS;
    private float dampingCoeff = 2.0f * (Settings.DEF_UNLOCK_DAMPING / 100.0f) * (float) Math.sqrt(Settings.DEF_UNLOCK_STIFFNESS);
    private int origin = Settings.DEF_UNLOCK_ORIGIN;
    private int order = Settings.DEF_UNLOCK_ORDER;
    private long staggerNs = Settings.DEF_UNLOCK_STAGGER * 1_000_000L;
    private long maxDelayNs = (Settings.DEF_UNLOCK_STAGGER * 1_000_000L * 28L) / 3L;
    private float startScale = Settings.DEF_UNLOCK_SCALE / 100.0f;
    private float anchorY = Settings.DEF_UNLOCK_ANCHOR / 100.0f;
    private float depthFactor = 0.0f;
    private float txDp = 0.0f;
    private float tyDp = 0.0f;
    private float rotationDeg = 0.0f;
    private float startAlpha = 0.0f;
    private float fade = Settings.DEF_UNLOCK_FADE / 100.0f;
    private float spiralFactor = 0.0f;
    private float waveAmpPx = 0.0f;
    private float tilt3dDeg = 0.0f;

    private final List<Item> items = new ArrayList<>();
    private final Matrix matrix = new Matrix();
    private final Matrix camMatrix = new Matrix();
    private final Camera camera = new Camera();
    private final float[] xv = new float[2];

    private static final class Item {
        View view;
        float ax;
        float ay;
        float dx;
        float dy;
        float rotDeg;
        float itemStartScale;
        float wavePhase;
        float density;
        long delayNs;
        float x;
        float v;
    }

    private UnlockFlyIn() {
    }

    static boolean install(ClassLoader cl) {
        try {
            Class<?> cell = Refl.findClass(CELL_LAYOUT, cl);
            INSTANCE.cellLayout = cell;

            // 1. Direct hook of One UI 9 unlock controller (immune to ART AOT constructor inlining!)
            Class<?> directCtrl = Refl.findClass("v5.t", cl);
            if (directCtrl != null) {
                hookController(directCtrl);
            }

            // 2. Binder onTransact fallback (never AOT-inlined; future-proof if class name changes)
            int tx = Refl.hookAll(cl, STUB, "onTransact", SafeHook.before("unlock onTransact", param -> {
                if (!hooked && param.thisObject != null) {
                    hookController(param.thisObject.getClass());
                }
            }));

            // 3. Constructor hook fallback
            int n = Refl.hookConstructors(cl, STUB, SafeHook.after("unlock controller", param -> {
                if (param.thisObject != null) {
                    hookController(param.thisObject.getClass());
                }
            }));
            Refl.hookAll(cl, JANK_MONITOR, "begin", SafeHook.before("jank begin", param -> {
                if (param.args != null && param.args.length > 0 && param.args[0] instanceof View) {
                    if (!((View) param.args[0]).isAttachedToWindow()) {
                        param.setResult(null);
                    }
                }
            }));
            XLog.i("unlock hooks: direct=" + hooked + " onTransact=" + tx + " stub ctors=" + n + " cellLayout=" + (cell != null));
            return hooked || tx > 0 || n > 0;
        } catch (Throwable t) {
            XLog.e("unlock install failed", t);
            return false;
        }
    }

    private static synchronized void hookController(Class<?> cls) {
        if (hooked || cls == null) {
            return;
        }
        try {
            for (Class<?> c = cls; c != null && c != Object.class && !hooked; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    Class<?>[] t = m.getParameterTypes();
                    if (t.length == 3 && t[0] == View.class && t[1] == Long.TYPE && t[2] == Long.TYPE) {
                        XposedBridge.hookMethod(m, SafeHook.before("unlock animation", param -> {
                            RemoteSettings.watch();
                            INSTANCE.loadSettings();
                            if (INSTANCE.enabled && param.args[0] instanceof View) {
                                View root = (View) param.args[0];
                                param.args[0] = new View(root.getContext());
                                long delay = param.args[2] instanceof Long ? (Long) param.args[2] : 0L;
                                INSTANCE.start(root, delay);
                            }
                        }));
                        hooked = true;
                        XLog.i("unlock animation hooked: " + c.getName() + "." + m.getName());
                        RemoteSettings.watch();
                        break;
                    }
                }
            }
            if (!hooked) {
                XLog.i("unlock animation method not found in " + cls.getName());
            }
        } catch (Throwable t) {
            XLog.e("unlock hookController failed", t);
        }
    }

    private void loadSettings() {
        try {
            Bundle s = RemoteSettings.get();
            this.enabled = s.getBoolean(Settings.UNLOCK_ENABLED, Settings.DEF_UNLOCK_ENABLED);
            this.model = s.getInt(Settings.UNLOCK_MODEL, Settings.DEF_UNLOCK_MODEL);
            int durMs = Math.max(80, s.getInt(Settings.UNLOCK_DURATION, Settings.DEF_UNLOCK_DURATION));
            this.durationNs = durMs * 1_000_000L;
            this.bounce = s.getInt(Settings.UNLOCK_BOUNCE, Settings.DEF_UNLOCK_BOUNCE);
            int kInt = s.getInt(Settings.UNLOCK_STIFFNESS, Settings.DEF_UNLOCK_STIFFNESS);
            int dInt = s.getInt(Settings.UNLOCK_DAMPING, Settings.DEF_UNLOCK_DAMPING);
            this.stiffness = Math.max(40.0f, (float) kInt);
            float zeta = MotionMath.clamp(dInt / 100.0f, 0.20f, 1.50f);
            this.dampingCoeff = 2.0f * zeta * (float) Math.sqrt(this.stiffness);
            this.origin = s.getInt(Settings.UNLOCK_ORIGIN, Settings.DEF_UNLOCK_ORIGIN);
            this.order = s.getInt(Settings.UNLOCK_ORDER, Settings.DEF_UNLOCK_ORDER);
            int stagger = Math.max(0, s.getInt(Settings.UNLOCK_STAGGER, Settings.DEF_UNLOCK_STAGGER));
            this.staggerNs = stagger * 1_000_000L;
            this.maxDelayNs = Math.max(this.staggerNs * 10L, 400_000_000L);
            this.startScale = s.getInt(Settings.UNLOCK_SCALE, Settings.DEF_UNLOCK_SCALE) / 100.0f;
            this.anchorY = s.getInt(Settings.UNLOCK_ANCHOR, Settings.DEF_UNLOCK_ANCHOR) / 100.0f;
            this.depthFactor = MotionMath.clamp(s.getInt(Settings.UNLOCK_DEPTH, Settings.DEF_UNLOCK_DEPTH) / 100.0f, 0.0f, 1.0f);
            this.txDp = s.getInt(Settings.UNLOCK_TX, Settings.DEF_UNLOCK_TX);
            this.tyDp = s.getInt(Settings.UNLOCK_TY, Settings.DEF_UNLOCK_TY);
            this.rotationDeg = s.getInt(Settings.UNLOCK_ROTATION, Settings.DEF_UNLOCK_ROTATION);
            this.startAlpha = MotionMath.clamp(s.getInt(Settings.UNLOCK_START_ALPHA, Settings.DEF_UNLOCK_START_ALPHA) / 100.0f, 0.0f, 1.0f);
            this.fade = Math.max(0.25f, s.getInt(Settings.UNLOCK_FADE, Settings.DEF_UNLOCK_FADE) / 100.0f);
            this.spiralFactor = MotionMath.clamp(s.getInt(Settings.UNLOCK_SPIRAL, Settings.DEF_UNLOCK_SPIRAL) / 100.0f, 0.0f, 1.0f);
            this.waveAmpPx = Math.max(0.0f, s.getInt(Settings.UNLOCK_WAVE, Settings.DEF_UNLOCK_WAVE)) * 0.45f;
            this.tilt3dDeg = MotionMath.clamp(s.getInt(Settings.UNLOCK_TILT3D, Settings.DEF_UNLOCK_TILT3D), 0.0f, 65.0f);
        } catch (Throwable t) {
            XLog.e("unlock settings", t);
        }
    }

    private void start(View root, long delayMs) {
        try {
            finish();
            root.setAlpha(1.0f);
            root.setScaleX(1.0f);
            root.setScaleY(1.0f);
            collect(root);
            if (this.items.isEmpty()) {
                XLog.i("unlock: nothing to animate");
                return;
            }
            int w = Math.max(1, root.getWidth());
            int h = Math.max(1, root.getHeight());
            float density = root.getResources().getDisplayMetrics().density;
            int[] loc = new int[2];
            int[] rloc = new int[2];
            root.getLocationOnScreen(rloc);

            float rootCx = rloc[0] + (w * 0.5f);
            float ax = rootCx;
            float ay;
            if (this.origin == Settings.ORIGIN_RADIAL_FINGERPRINT) {
                ay = rloc[1] + (h * 0.88f);
            } else if (this.origin == Settings.ORIGIN_RADIAL_CENTER || this.origin == Settings.ORIGIN_EDGES) {
                ay = rloc[1] + (h * this.anchorY);
            } else {
                ay = rloc[1] + (h * this.anchorY);
            }

            float userTxPx = this.txDp * density;
            float userTyPx = this.tyDp * density;
            float[] offset = new float[2];
            float maxRadial = (float) Math.hypot(w * 0.5f, h * 0.5f);

            for (Item it : this.items) {
                it.view.getLocationOnScreen(loc);
                float cx = loc[0] + (it.view.getWidth() * 0.5f);
                float cy = loc[1] + (it.view.getHeight() * 0.5f);

                // Pivot: global zoom point for anchor/scale-driven origins, or local center for directional slides
                if (this.origin == Settings.ORIGIN_TOP && Math.abs(this.txDp) < 1f && Math.abs(this.tyDp) < 1f && this.startScale > 1.05f) {
                    // Preserve exact ColorOS global-anchor zoom feel
                    it.ax = ax - loc[0];
                    it.ay = ay - loc[1];
                } else if (this.origin == Settings.ORIGIN_RADIAL_CENTER || this.origin == Settings.ORIGIN_RADIAL_FINGERPRINT || this.origin == Settings.ORIGIN_EDGES) {
                    it.ax = ax - loc[0];
                    it.ay = ay - loc[1];
                } else {
                    it.ax = it.view.getWidth() * 0.5f;
                    it.ay = it.view.getHeight() * 0.5f;
                }

                // Compute start offset from origin + user tx/ty
                if (this.origin == Settings.ORIGIN_TOP && Math.abs(this.txDp) < 1f && Math.abs(this.tyDp) < 1f && this.startScale > 1.3f) {
                    // Pure anchor zoom (ColorOS default) without extra top drift
                    it.dx = userTxPx;
                    it.dy = userTyPx;
                } else {
                    MotionMath.computeOriginOffset(
                            this.origin, cx, cy, rloc[0], rloc[1], w, h,
                            userTxPx, userTyPx, density, offset
                    );
                    it.dx = offset[0];
                    it.dy = offset[1];
                }

                // Depth warp: amplify scale difference between center and edges
                float distNorm = MotionMath.clamp((float) Math.hypot(cx - rootCx, cy - (rloc[1] + h * 0.5f)) / Math.max(1f, maxRadial), 0f, 1f);
                float scaleDelta = this.startScale - 1.0f;
                float depthMult = 1.0f + (this.depthFactor * ((distNorm - 0.35f) * 1.15f));
                it.itemStartScale = MotionMath.clamp(1.0f + (scaleDelta * depthMult), 0.25f, 3.2f);

                // Subtle initial rotation & wave phase
                float rotSign = MotionMath.computeRotationSign(this.origin, cx, rootCx);
                it.rotDeg = this.rotationDeg * rotSign;
                it.wavePhase = ((cy - rloc[1]) / Math.max(1.0f, (float) h)) * 5.0f;
                it.density = density;

                // Stagger delay based on selected appearance order
                float rank = MotionMath.computeOrderRank(
                        this.order, this.origin, cx, cy, rloc[0], rloc[1], w, h
                );
                it.delayNs = Math.min(this.maxDelayNs, (long) (this.staggerNs * rank));
                it.x = 0.0f;
                it.v = 0.0f;
                apply(it);
            }

            this.startNs = System.nanoTime() + (Math.max(0L, delayMs) * 1_000_000L);
            this.lastNs = System.nanoTime();
            this.running = true;
            Choreographer.getInstance().postFrameCallback(this);
            XLog.i("unlock fly-in: " + this.items.size() + " elements model=" + this.model + " origin=" + this.origin + " order=" + this.order);
        } catch (Throwable t) {
            XLog.e("unlock start failed", t);
            finish();
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!this.running) {
            return;
        }
        try {
            long now = System.nanoTime();
            float dt = Math.min(0.033333335f, Math.max(0.0f, (now - this.lastNs) / 1.0E9f));
            this.lastNs = now;
            long elapsed = now - this.startNs;
            // Safety hard timeout (2.5s) so nothing can ever stay stuck
            if (elapsed > 2_500_000_000L) {
                finish();
                return;
            }
            boolean moving = false;
            for (Item it : this.items) {
                this.xv[0] = it.x;
                this.xv[1] = it.v;
                if (MotionMath.step(
                        this.model, elapsed, it.delayNs, this.durationNs,
                        this.stiffness, this.dampingCoeff, this.bounce,
                        this.xv, 1.0f, dt
                )) {
                    moving = true;
                }
                it.x = this.xv[0];
                it.v = this.xv[1];
                apply(it);
            }
            if (moving) {
                Choreographer.getInstance().postFrameCallback(this);
            } else {
                finish();
            }
        } catch (Throwable t) {
            XLog.e("unlock frame", t);
            finish();
        }
    }

    private void apply(Item it) {
        View v = it.view;
        if (v == null) return;
        float p = it.x;
        float inv = 1.0f - p;
        float vw = v.getWidth();
        float vh = v.getHeight();
        float s = Math.max(0.05f, 1.0f + ((it.itemStartScale - 1.0f) * inv));
        this.matrix.reset();
        this.matrix.setScale(s, s, it.ax, it.ay);
        // Vortex spiral orbital rotation around anchor
        if (this.spiralFactor > 0.01f) {
            float swirlDeg = this.spiralFactor * 52.0f * inv;
            this.matrix.postRotate(swirlDeg, it.ax, it.ay);
        }
        // Local icon rotation
        if (Math.abs(it.rotDeg) > 0.05f) {
            this.matrix.postRotate(it.rotDeg * inv, vw * 0.5f, vh * 0.5f);
        }
        // 3D Perspective Camera Tilt
        if (this.tilt3dDeg > 0.2f && Math.abs(inv) > 0.002f) {
            this.camera.save();
            this.camera.setLocation(0.0f, 0.0f, -14.0f);
            this.camera.rotateX(this.tilt3dDeg * inv);
            this.camera.getMatrix(this.camMatrix);
            this.camera.restore();
            this.camMatrix.preTranslate(-vw * 0.5f, -vh * 0.5f);
            this.camMatrix.postTranslate(vw * 0.5f, vh * 0.5f);
            this.matrix.postConcat(this.camMatrix);
        }
        float tx = it.dx * inv;
        float ty = it.dy * inv;
        // Sinusoidal wave ribbon
        if (this.waveAmpPx > 0.2f && Math.abs(inv) > 0.002f) {
            tx += (float) Math.sin((p * Math.PI * 1.5d) + it.wavePhase) * this.waveAmpPx * it.density * inv;
        }
        if (Math.abs(tx) > 0.1f || Math.abs(ty) > 0.1f) {
            this.matrix.postTranslate(tx, ty);
        }
        v.setAnimationMatrix(this.matrix);
        v.setTransitionAlpha(MotionMath.computeAlpha(p, this.startAlpha, this.fade));
    }

    private void finish() {
        this.running = false;
        try {
            for (Item it : this.items) {
                if (it.view != null) {
                    it.view.setAnimationMatrix(null);
                    it.view.setTransitionAlpha(1.0f);
                }
            }
        } catch (Throwable t) {
            XLog.e("unlock finish", t);
        }
        this.items.clear();
    }

    private void collect(View root) {
        this.items.clear();
        List<ViewGroup> cells = new ArrayList<>();
        List<View> extras = new ArrayList<>();
        findCells(root, cells, extras);
        Rect r = new Rect();
        for (View e : extras) {
            if (e.isShown() && e.getWidth() != 0 && e.getGlobalVisibleRect(r)) {
                Item it = new Item();
                it.view = e;
                this.items.add(it);
            }
        }
        for (ViewGroup cell : cells) {
            if (cell.isShown() && cell.getGlobalVisibleRect(r)) {
                for (int i = 0; i < cell.getChildCount(); i++) {
                    View c = cell.getChildAt(i);
                    if (c.getVisibility() == View.VISIBLE && c.getWidth() != 0 && c.getGlobalVisibleRect(r)) {
                        Item it = new Item();
                        it.view = c;
                        this.items.add(it);
                    }
                }
            }
        }
    }

    private void findCells(View v, List<ViewGroup> out, List<View> extras) {
        if (v == null || v.getVisibility() != View.VISIBLE) {
            return;
        }
        if (this.cellLayout != null && this.cellLayout.isInstance(v) && v instanceof ViewGroup) {
            out.add((ViewGroup) v);
            return;
        }
        String name = v.getClass().getName();
        if (this.cellLayout == null && name.endsWith(".CellLayout") && v instanceof ViewGroup) {
            out.add((ViewGroup) v);
            return;
        }
        if (name.endsWith(".QSBContainer") || name.endsWith(".PageIndicatorView")) {
            extras.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findCells(g.getChildAt(i), out, extras);
            }
        }
    }
}
