package dev.flexy.fluidmotion;

import android.app.KeyguardManager;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RenderNode;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ShadeFlyIn implements Choreographer.FrameCallback {
    private static final String BINDER = "com.android.systemui.blur.ui.viewbinder.SecPanelWindowBlurBinder";
    private static final String COMPOSE = "androidx.compose.ui.platform.AndroidComposeView";
    private static final String DEPTH = "com.android.systemui.statusbar.NotificationShadeDepthController";
    private static final String SPLIT = "com.android.systemui.shade.SecPanelSplitHelper";
    private static final String PKG = "com.android.systemui";
    private static final long HOLD_NS = 1_500_000_000L;
    private static final long REVEAL_NS = 1_500_000_000L;
    private static final long WAIT_NS = 1_200_000_000L;
    private static final Set<String> ELEMENTS = Set.of(
            "OnClick", "OnLongClick", "SetProgress", "ToggleableState", "Selected", "Text"
    );
    private static final ShadeFlyIn INSTANCE = new ShadeFlyIn();

    private Class<?> composeClass;
    private boolean introDone;
    private float lastFraction;
    private long lastNs;
    private ViewTreeObserver observer;
    private boolean open;
    private boolean posted;
    private boolean qsRunning;
    private long qsSettledNs;
    private boolean qsSide;
    private boolean qsSideNext;
    private long qsStartNs;
    private float qsTarget;
    private View qsView;
    private long qsWaitUntil;
    private boolean qsWanted;
    private boolean rowsRunning;
    private long rowsSettledNs;
    private boolean rowsSide;
    private boolean rowsSideNext;
    private long rowsStartNs;
    private float rowsTarget;
    private float rowsTop;
    private long rowsWaitUntil;
    private boolean rowsWanted;
    private Object splitHelper;
    private ViewGroup stack;
    private View windowRoot;

    // Independent Shade Settings snapshot
    private boolean qsEnabled = Settings.DEF_SHADE_QS;
    private boolean notifEnabled = Settings.DEF_SHADE_NOTIF;
    private int model = Settings.DEF_SHADE_MODEL;
    private long durationNs = Settings.DEF_SHADE_DURATION * 1_000_000L;
    private int bounce = Settings.DEF_SHADE_BOUNCE;
    private float stiffness = Settings.DEF_SHADE_STIFFNESS;
    private float dampingCoeff = 2.0f * (Settings.DEF_SHADE_DAMPING / 100.0f) * (float) Math.sqrt(Settings.DEF_SHADE_STIFFNESS);
    private int origin = Settings.DEF_SHADE_ORIGIN;
    private int order = Settings.DEF_SHADE_ORDER;
    private long staggerNs = Settings.DEF_SHADE_STAGGER * 1_000_000L;
    private long maxDelayNs = 350_000_000L;
    private float startScale = Settings.DEF_SHADE_SCALE / 100.0f;
    private float txDp = Settings.DEF_SHADE_TX;
    private float tyDp = Settings.DEF_SHADE_TY;
    private float rotationDeg = Settings.DEF_SHADE_ROTATION;
    private float startAlpha = Settings.DEF_SHADE_START_ALPHA / 100.0f;
    private float fade = Settings.DEF_SHADE_FADE / 100.0f;
    private float spiralFactor = 0.0f;
    private float waveAmpDp = 0.0f;
    private float tilt3dDeg = 0.0f;

    private final List<Piece> pieces = new ArrayList<>();
    private final RenderNode content = new RenderNode("FluidMotionQs");
    private final RenderNode rest = new RenderNode("FluidMotionQsRest");
    private final List<Row> rows = new ArrayList<>();
    private final Matrix matrix = new Matrix();
    private final Matrix camMatrix = new Matrix();
    private final Camera camera = new Camera();
    private final Rect rect = new Rect();
    private final float[] xv = new float[2];
    private final float[] tmpOff = new float[2];

    private final ViewTreeObserver.OnPreDrawListener rowsPreDraw = () -> {
        try {
            ViewGroup g = this.stack;
            long now = System.nanoTime();
            if (!this.rowsRunning || g == null || this.rowsTarget != 1.0f) {
                return true;
            }
            if ((this.lastFraction < 0.999f || now - this.rowsStartNs < 350_000_000L)
                    && now - this.rowsStartNs < REVEAL_NS) {
                addNewRows(g, 0.0f, now - this.rowsStartNs);
            }
        } catch (Throwable t) {
            XLog.e("rows pre-draw", t);
        }
        return true;
    };

    private static final class Piece {
        final Rect r = new Rect();
        final RenderNode node = new RenderNode("FluidMotionPiece");
        long delayNs;
        float dx;
        float dy;
        float rotDeg;
        float wavePhase;
        float density;
        float x;
        float v;
    }

    private static final class Row {
        View view;
        boolean late;
        long delayNs;
        float dx;
        float dy;
        float rotDeg;
        float wavePhase;
        float density;
        float x;
        float v;
    }

    private ShadeFlyIn() {
    }

    static void install(ClassLoader cl) {
        try {
            INSTANCE.composeClass = Refl.findClass(COMPOSE, cl);
            int n = Refl.hookAll(cl, SPLIT, "onPanelExpansionChanged", SafeHook.before("shade expansion", p -> {
                INSTANCE.splitHelper = p.thisObject;
                if (p.args != null && p.args.length > 0) {
                    INSTANCE.onExpansion(p.args[0]);
                }
            }));
            if (n == 0) {
                n += Refl.hookAll(cl, DEPTH, "onPanelExpansionChanged", SafeHook.before("shade expansion depth", p -> {
                    if (p.args != null && p.args.length > 0) {
                        INSTANCE.onExpansion(p.args[0]);
                    }
                }));
            }
            n += Refl.hookConstructors(cl, BINDER, SafeHook.after("shade window", p -> {
                if (p.args != null && p.args.length > 0 && p.args[0] instanceof View) {
                    INSTANCE.windowRoot = (View) p.args[0];
                }
            }));
            if (INSTANCE.composeClass != null) {
                n += Refl.hookAll(INSTANCE.composeClass, "dispatchDraw", SafeHook.before("qs fly-in draw", p -> {
                    if (p.thisObject != INSTANCE.qsView || !INSTANCE.qsRunning) {
                        return;
                    }
                    if (p.args != null && p.args.length > 0 && p.args[0] instanceof Canvas) {
                        Canvas c = (Canvas) p.args[0];
                        if (c.isHardwareAccelerated() && INSTANCE.drawPieces((View) p.thisObject, c, p.method)) {
                            p.setResult(null);
                        }
                    }
                }));
            }
            XLog.i("shade fly-in hooks: " + n);
        } catch (Throwable t) {
            XLog.e("shade install failed", t);
        }
    }

    private void onExpansion(Object event) {
        Object f = Refl.get(event, "fraction");
        if (!(f instanceof Float)) {
            return;
        }
        float fraction = (Float) f;
        float last = this.lastFraction;
        this.lastFraction = fraction;
        if (fraction <= 0.0f) {
            if (last > 0.0f) {
                this.open = false;
                stopAll();
            }
            return;
        }
        if (last > 0.0f) {
            return;
        }
        RemoteSettings.watch();
        loadSettings();
        stopAll();
        this.open = true;
        this.introDone = false;
        this.qsWanted = false;
        this.rowsWanted = false;
        this.lastNs = System.nanoTime();
        post();
    }

    private void loadSettings() {
        try {
            Bundle s = RemoteSettings.get();
            this.qsEnabled = s.getBoolean(Settings.SHADE_QS, Settings.DEF_SHADE_QS);
            this.notifEnabled = s.getBoolean(Settings.SHADE_NOTIF, Settings.DEF_SHADE_NOTIF);
            this.model = s.getInt(Settings.SHADE_MODEL, Settings.DEF_SHADE_MODEL);
            int durMs = Math.max(80, s.getInt(Settings.SHADE_DURATION, Settings.DEF_SHADE_DURATION));
            this.durationNs = durMs * 1_000_000L;
            this.bounce = s.getInt(Settings.SHADE_BOUNCE, Settings.DEF_SHADE_BOUNCE);
            int kInt = s.getInt(Settings.SHADE_STIFFNESS, Settings.DEF_SHADE_STIFFNESS);
            int dInt = s.getInt(Settings.SHADE_DAMPING, Settings.DEF_SHADE_DAMPING);
            this.stiffness = Math.max(40.0f, (float) kInt);
            float zeta = MotionMath.clamp(dInt / 100.0f, 0.20f, 1.50f);
            this.dampingCoeff = 2.0f * zeta * (float) Math.sqrt(this.stiffness);
            this.origin = s.getInt(Settings.SHADE_ORIGIN, Settings.DEF_SHADE_ORIGIN);
            this.order = s.getInt(Settings.SHADE_ORDER, Settings.DEF_SHADE_ORDER);
            int stagger = Math.max(0, s.getInt(Settings.SHADE_STAGGER, Settings.DEF_SHADE_STAGGER));
            this.staggerNs = stagger * 1_000_000L;
            this.maxDelayNs = Math.max(this.staggerNs * 10L, 400_000_000L);
            this.startScale = s.getInt(Settings.SHADE_SCALE, Settings.DEF_SHADE_SCALE) / 100.0f;
            this.txDp = s.getInt(Settings.SHADE_TX, Settings.DEF_SHADE_TX);
            this.tyDp = Settings.getShadeTy(s);
            this.rotationDeg = s.getInt(Settings.SHADE_ROTATION, Settings.DEF_SHADE_ROTATION);
            this.startAlpha = MotionMath.clamp(s.getInt(Settings.SHADE_START_ALPHA, Settings.DEF_SHADE_START_ALPHA) / 100.0f, 0.0f, 1.0f);
            this.fade = Math.max(0.25f, s.getInt(Settings.SHADE_FADE, Settings.DEF_SHADE_FADE) / 100.0f);
            this.spiralFactor = MotionMath.clamp(s.getInt(Settings.SHADE_SPIRAL, Settings.DEF_SHADE_SPIRAL) / 100.0f, 0.0f, 1.0f);
            this.waveAmpDp = Math.max(0.0f, s.getInt(Settings.SHADE_WAVE, Settings.DEF_SHADE_WAVE)) * 0.40f;
            this.tilt3dDeg = MotionMath.clamp(s.getInt(Settings.SHADE_TILT3D, Settings.DEF_SHADE_TILT3D), 0.0f, 50.0f);
        } catch (Throwable t) {
            XLog.e("shade settings", t);
        }
    }

    private void post() {
        if (this.posted) {
            return;
        }
        this.posted = true;
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        this.posted = false;
        try {
            long now = System.nanoTime();
            float dt = Math.min(0.033333335f, Math.max(0.0f, (now - this.lastNs) / 1.0E9f));
            this.lastNs = now;
            if (this.open) {
                track(now);
            }
            if (this.qsRunning && !stepQs(now, dt)) {
                stopQs();
            }
            if (this.rowsRunning && !stepRows(now, dt)) {
                stopRows();
            }
            if (this.open || this.qsRunning || this.rowsRunning) {
                post();
            }
        } catch (Throwable t) {
            XLog.e("shade frame", t);
            stopAll();
        }
    }

    private void track(long now) {
        boolean qs;
        boolean shade;
        int state = Refl.getInt(this.splitHelper, "currentState", -1);
        boolean sliding = state == 2;
        if (state == 2) {
            int to = Refl.getInt(this.splitHelper, "stateToChange", -1);
            if (to == 0 || to == 1) {
                state = to;
            }
        }
        if (state >= 0) {
            qs = state == 0 || state == 3;
            shade = state == 1 || state == 3;
        } else {
            View v = qsComposeView();
            qs = v != null && visible(v);
            View s = byName("notification_stack_scroller");
            shade = s != null && s.isShown();
        }
        qs = qs && this.qsEnabled;
        shade = shade && this.notifEnabled;
        boolean horizontal = sliding && !slidingDown();
        boolean side = horizontal && !largeScreen();

        if (qs != this.qsWanted) {
            this.qsWanted = qs;
            if (!qs) {
                if (side) {
                    qsOut(now);
                } else {
                    this.qsWaitUntil = 0L;
                    if (this.qsRunning) {
                        stopQs();
                    }
                }
            } else if (side && this.introDone) {
                this.qsSideNext = true;
                if (this.qsRunning) {
                    qsBack(now);
                } else {
                    this.qsWaitUntil = now + WAIT_NS;
                }
            } else if (horizontal && this.introDone) {
                this.qsWaitUntil = 0L;
            } else if (!side) {
                if (this.qsRunning) {
                    stopQs();
                }
                this.qsSideNext = false;
                this.qsWaitUntil = now + WAIT_NS;
            } else {
                this.qsSideNext = false;
                this.qsWaitUntil = now + WAIT_NS;
            }
        }

        if (shade != this.rowsWanted) {
            this.rowsWanted = shade;
            if (!shade) {
                if (side) {
                    rowsOut(now);
                } else {
                    this.rowsWaitUntil = 0L;
                    if (this.rowsRunning) {
                        stopRows();
                    }
                }
            } else if (side && this.introDone) {
                this.rowsSideNext = true;
                if (this.rowsRunning) {
                    rowsBack(now);
                } else {
                    this.rowsWaitUntil = now + WAIT_NS;
                }
            } else if (horizontal && this.introDone) {
                this.rowsWaitUntil = 0L;
            } else if (!side) {
                if (this.rowsRunning) {
                    stopRows();
                }
                this.rowsSideNext = false;
                this.rowsWaitUntil = now + WAIT_NS;
            } else {
                this.rowsSideNext = false;
                this.rowsWaitUntil = now + WAIT_NS;
            }
        }

        if ((qs || shade) && this.qsWaitUntil == 0L && this.rowsWaitUntil == 0L) {
            this.introDone = true;
        }
        if (this.qsWanted && this.qsWaitUntil != 0L && (qsIn(now) || now > this.qsWaitUntil)) {
            this.qsWaitUntil = 0L;
        }
        if (this.rowsWanted && this.rowsWaitUntil != 0L) {
            if (rowsIn(now)) {
                this.rowsWaitUntil = 0L;
            } else if (now > this.rowsWaitUntil) {
                this.rowsWaitUntil = 0L;
                ViewGroup g = stackView();
                XLog.i("notification fly-in skipped: stack=" + (g != null)
                        + " shown=" + (g != null && g.isShown())
                        + " kids=" + (g != null ? g.getChildCount() : 0));
            }
        }
    }

    private float scaleAt(float x) {
        return Math.max(0.05f, this.startScale + ((1.0f - this.startScale) * x));
    }

    private boolean reversed() {
        Object r = Refl.call(this.splitHelper, "isReversed");
        return r instanceof Boolean && (Boolean) r;
    }

    private float sideAt(View v, float x, boolean qs) {
        float dir = (qs != reversed()) ? 1.0f : -1.0f;
        return v.getRootView().getWidth() * dir * (qs ? 0.35f : 1.0f) * (1.0f - x);
    }

    private float alphaAt(float x) {
        return MotionMath.computeAlpha(x, this.startAlpha, this.fade);
    }

    private View root() {
        if (this.windowRoot != null) {
            return this.windowRoot;
        }
        Object v = Refl.get(this.splitHelper, "shadeRootView");
        if (v instanceof View) {
            this.windowRoot = ((View) v).getRootView();
        }
        return this.windowRoot;
    }

    private boolean slidingDown() {
        Object handler = Refl.get(this.splitHelper, "panelSlideEventHandler");
        Object direction = Refl.get(handler, "direction");
        return direction != null && "DOWN".equals(direction.toString());
    }

    private boolean largeScreen() {
        View r = root();
        return r != null && r.getResources().getConfiguration().smallestScreenWidthDp >= 600;
    }

    private View byName(String name) {
        View r = root();
        if (r == null) return null;
        int id = r.getResources().getIdentifier(name, "id", PKG);
        return id != 0 ? r.findViewById(id) : null;
    }

    private boolean visible(View v) {
        if (v == null || !v.isShown() || v.getWidth() == 0 || v.getHeight() == 0 || !v.getGlobalVisibleRect(this.rect)) {
            return false;
        }
        float a = 1.0f;
        for (Object o = v; o instanceof View; o = ((View) o).getParent()) {
            View x = (View) o;
            a *= x.getAlpha() * x.getTransitionAlpha();
        }
        return a > 0.02f;
    }

    private View qsComposeView() {
        return findCompose(byName("sec_quick_panel_compose_root"));
    }

    private View findCompose(View v) {
        if (v == null || this.composeClass == null) {
            return null;
        }
        if (this.composeClass.isInstance(v)) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = findCompose(g.getChildAt(i));
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    // ==================== QUICK SETTINGS ====================

    private boolean qsIn(long now) {
        if (this.qsRunning && this.qsView != null) {
            this.qsTarget = 1.0f;
            this.qsStartNs = now;
            this.qsSettledNs = 0L;
            return true;
        }
        View v = qsComposeView();
        if (v == null || !v.isShown()) {
            return false;
        }
        List<Rect> found = readRects(v);
        if (found.isEmpty() || !onScreen(v, found)) {
            return false;
        }
        this.qsView = v;
        this.qsSide = this.qsSideNext;
        buildPieces(v, found, 0.0f);
        this.qsTarget = 1.0f;
        this.qsStartNs = now;
        this.qsSettledNs = 0L;
        this.qsRunning = true;
        v.invalidate();
        XLog.i("qs fly-in: " + this.pieces.size() + " pieces" + (this.qsSide ? " side" : ""));
        return true;
    }

    private void qsBack(long now) {
        this.qsTarget = 1.0f;
        this.qsStartNs = now;
        this.qsSettledNs = 0L;
        for (Piece p : this.pieces) {
            p.delayNs = 0L;
        }
    }

    private void qsOut(long now) {
        this.qsWaitUntil = 0L;
        this.qsSide = true;
        if (this.qsRunning && this.qsView != null) {
            this.qsTarget = 0.0f;
            this.qsStartNs = now;
            this.qsSettledNs = 0L;
            return;
        }
        View v = qsComposeView();
        if (v == null || !visible(v)) {
            return;
        }
        List<Rect> found = readRects(v);
        if (found.isEmpty() || !onScreen(v, found)) {
            return;
        }
        this.qsView = v;
        buildPieces(v, found, 1.0f);
        this.qsTarget = 0.0f;
        this.qsStartNs = now;
        this.qsSettledNs = 0L;
        this.qsRunning = true;
        v.invalidate();
        XLog.i("qs fly-out: " + this.pieces.size() + " pieces");
    }

    private List<Rect> readRects(View v) {
        List<Rect> out = new ArrayList<>();
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) {
            return out;
        }
        try {
            Object owner = Refl.get(v, "semanticsOwner");
            Object node = Refl.call(owner, "getUnmergedRootSemanticsNode");
            collect(node, out, w, h, 0);
        } catch (Throwable t) {
            XLog.e("qs semantics", t);
        }
        return out;
    }

    private boolean onScreen(View v, List<Rect> rects) {
        for (Rect r : rects) {
            if (r.intersects(0, 0, v.getWidth(), v.getHeight())) {
                return true;
            }
        }
        return false;
    }

    private void buildPieces(View v, List<Rect> found, float initialX) {
        List<Piece> old = new ArrayList<>(this.pieces);
        this.pieces.clear();
        float minLeft = Float.MAX_VALUE;
        float minTop = Float.MAX_VALUE;
        float maxRight = 0.0f;
        float maxBottom = 0.0f;
        for (Rect r : found) {
            minLeft = Math.min(minLeft, r.left);
            minTop = Math.min(minTop, r.top);
            maxRight = Math.max(maxRight, r.right);
            maxBottom = Math.max(maxBottom, r.bottom);
        }
        float bw = Math.max(1.0f, maxRight - minLeft);
        float bh = Math.max(1.0f, maxBottom - minTop);
        float density = v.getResources().getDisplayMetrics().density;
        float userTxPx = this.txDp * density;
        float userTyPx = this.tyDp * density;
        float rootCx = minLeft + (bw * 0.5f);

        for (int i = 0; i < found.size(); i++) {
            Piece p = i < old.size() ? old.get(i) : new Piece();
            p.r.set(found.get(i));
            if (i >= old.size()) {
                float cx = p.r.exactCenterX();
                float cy = p.r.exactCenterY();
                float rank = MotionMath.computeOrderRank(
                        this.order, this.origin, cx, cy, minLeft, minTop, bw, bh
                );
                p.delayNs = Math.min(this.maxDelayNs, (long) (this.staggerNs * rank));
                MotionMath.computeOriginOffset(
                        this.origin, cx, cy, minLeft, minTop, bw, bh,
                        userTxPx, userTyPx, density, this.tmpOff
                );
                p.dx = this.tmpOff[0];
                p.dy = this.tmpOff[1];
                p.rotDeg = this.rotationDeg * MotionMath.computeRotationSign(this.origin, cx, rootCx);
                p.wavePhase = ((cy - minTop) / bh) * 5.0f;
                p.density = density;
                p.x = initialX;
                p.v = 0.0f;
            }
            this.pieces.add(p);
        }
        for (int i = this.pieces.size(); i < old.size(); i++) {
            old.get(i).node.discardDisplayList();
        }
    }

    private void collect(Object node, List<Rect> out, int w, int h, int depth) throws Throwable {
        if (node == null || depth > 48) {
            return;
        }
        Object b = Refl.call(node, "getBoundsInRoot");
        Object l = Refl.get(b, "left");
        Object t = Refl.get(b, "top");
        Object r = Refl.get(b, "right");
        Object bt = Refl.get(b, "bottom");
        if (depth > 0 && l instanceof Float && t instanceof Float && r instanceof Float && bt instanceof Float && element(node)) {
            Rect rr = new Rect(
                    Math.round((Float) l),
                    Math.round((Float) t),
                    Math.round((Float) r),
                    Math.round((Float) bt)
            );
            if (rr.width() > 0 && rr.height() > 0 && (rr.width() * rr.height()) < (w * 0.4f * h)) {
                for (Rect o : out) {
                    if (Rect.intersects(o, rr)) {
                        return;
                    }
                }
                out.add(rr);
                return;
            }
        }
        Object kids = getSemanticsChildren(node);
        if (kids instanceof List) {
            for (Object k : (List<?>) kids) {
                collect(k, out, w, h, depth + 1);
            }
        }
    }

    private Object getSemanticsChildren(Object node) {
        try {
            Class<?> cls = node.getClass();
            Method m = Refl.methodSilent(cls, "getChildren$ui", 2);
            if (m != null) {
                return m.invoke(node, true, false);
            }
            m = Refl.methodSilent(cls, "getChildren$ui_release", 2);
            if (m != null) {
                return m.invoke(node, true, false);
            }
            m = Refl.methodSilent(cls, "getChildren", 0);
            if (m != null) {
                return m.invoke(node);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private boolean element(Object node) {
        Object config = Refl.call(node, "getConfig");
        if (!(config instanceof Iterable)) {
            return false;
        }
        for (Object e : (Iterable<?>) config) {
            if (e instanceof Map.Entry) {
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) e;
                Object name = Refl.get(entry.getKey(), "name");
                if (name instanceof String && ELEMENTS.contains(name)) {
                    return true;
                }
                if ("TestTag".equals(name) && String.valueOf(entry.getValue()).endsWith("tile_layout_background")) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean stepQs(long now, float dt) {
        View v = this.qsView;
        if (v == null || !v.isAttachedToWindow()) {
            return false;
        }
        if (this.qsTarget == 0.0f && !v.isShown()) {
            return false;
        }
        List<Rect> found = readRects(v);
        if (found.isEmpty()) {
            return false;
        }
        if (found.size() != this.pieces.size()) {
            buildPieces(v, found, this.qsTarget == 0.0f ? 1.0f : 0.0f);
        } else {
            for (int i = 0; i < found.size(); i++) {
                this.pieces.get(i).r.set(found.get(i));
            }
        }

        long elapsed = now - this.qsStartNs;
        boolean moving = false;
        for (Piece p : this.pieces) {
            this.xv[0] = p.x;
            this.xv[1] = p.v;
            if (MotionMath.step(
                    this.model, elapsed, p.delayNs, this.durationNs,
                    this.stiffness, this.dampingCoeff, this.bounce,
                    this.xv, this.qsTarget, dt
            )) {
                moving = true;
            }
            p.x = this.xv[0];
            p.v = this.xv[1];
        }
        v.invalidate();
        if (moving && elapsed < 2_500_000_000L) {
            return true;
        }
        if (this.qsTarget == 1.0f) {
            return false;
        }
        if (this.qsSettledNs == 0L) {
            this.qsSettledNs = now;
        }
        return now - this.qsSettledNs < HOLD_NS;
    }

    private boolean drawPieces(View v, Canvas canvas, Member original) throws Throwable {
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0 || this.pieces.isEmpty()) {
            return false;
        }
        this.content.setPosition(0, 0, w, h);
        RecordingCanvas rc = this.content.beginRecording(w, h);
        try {
            XposedBridge.invokeOriginalMethod(original, v, new Object[]{rc});
        } finally {
            this.content.endRecording();
        }

        this.rest.setPosition(0, 0, w, h);
        RecordingCanvas restCanvas = this.rest.beginRecording(w, h);
        try {
            for (Piece p : this.pieces) {
                restCanvas.clipOutRect(p.r);
            }
            restCanvas.drawRenderNode(this.content);
        } finally {
            this.rest.endRecording();
        }

        Piece refPiece = this.qsTarget != 1.0f
                ? this.pieces.get(this.pieces.size() - 1)
                : this.pieces.get(0);
        this.rest.setAlpha(alphaAt(refPiece.x));
        canvas.drawRenderNode(this.rest);

        for (Piece p : this.pieces) {
            if (!p.r.intersects(0, 0, w, h)) {
                continue;
            }
            RenderNode n = p.node;
            n.setPosition(p.r);
            RecordingCanvas pc = n.beginRecording(p.r.width(), p.r.height());
            try {
                pc.translate(-p.r.left, -p.r.top);
                pc.drawRenderNode(this.content);
            } finally {
                n.endRecording();
            }
            float inv = 1.0f - p.x;
            float s = scaleAt(p.x);
            n.setPivotX(p.r.width() * 0.5f);
            n.setPivotY(p.r.height() * 0.5f);
            n.setScaleX(s);
            n.setScaleY(s);
            if (this.qsSide) {
                n.setTranslationX(sideAt(v, p.x, true));
                n.setTranslationY(0.0f);
                n.setRotationZ(0.0f);
                n.setRotationX(0.0f);
            } else {
                float tx = p.dx * inv;
                if (this.waveAmpDp > 0.2f && Math.abs(inv) > 0.002f) {
                    tx += (float) Math.sin((p.x * Math.PI * 1.5d) + p.wavePhase) * this.waveAmpDp * p.density * inv;
                }
                n.setTranslationX(tx);
                n.setTranslationY(p.dy * inv);
                float rotZ = (p.rotDeg + (this.spiralFactor * 24.0f * (p.rotDeg < 0 ? -1f : 1f))) * inv;
                n.setRotationZ(rotZ);
                if (this.tilt3dDeg > 0.2f) {
                    n.setCameraDistance(8000.0f);
                    n.setRotationX(this.tilt3dDeg * inv);
                } else {
                    n.setRotationX(0.0f);
                }
            }
            n.setAlpha(alphaAt(p.x));
            canvas.drawRenderNode(n);
        }
        return true;
    }

    private void stopQs() {
        boolean was = this.qsRunning;
        this.qsRunning = false;
        for (Piece p : this.pieces) {
            try {
                p.node.discardDisplayList();
            } catch (Throwable ignored) {
            }
        }
        this.pieces.clear();
        try {
            this.content.discardDisplayList();
            this.rest.discardDisplayList();
        } catch (Throwable ignored) {
        }
        View v = this.qsView;
        this.qsView = null;
        if (was && v != null) {
            v.invalidate();
        }
    }

    // ==================== NOTIFICATIONS ====================

    private boolean keyguardLocked(View v) {
        try {
            KeyguardManager km = v.getContext().getSystemService(KeyguardManager.class);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private ViewGroup stackView() {
        View s = byName("notification_stack_scroller");
        return s instanceof ViewGroup ? (ViewGroup) s : null;
    }

    private boolean rowsIn(long now) {
        if (this.rowsRunning) {
            this.rowsTarget = 1.0f;
            this.rowsStartNs = now;
            this.rowsSettledNs = 0L;
            return true;
        }
        ViewGroup g = stackView();
        if (g == null || !g.isShown() || g.getChildCount() == 0) {
            return false;
        }
        if (keyguardLocked(g)) {
            XLog.i("notification fly-in skipped: keyguard");
            return true;
        }
        this.rowsSide = this.rowsSideNext;
        if (!collectRows(g, 0.0f)) {
            return false;
        }
        this.rowsTarget = 1.0f;
        this.rowsStartNs = now;
        this.rowsSettledNs = 0L;
        this.rowsRunning = true;
        watchStack(g);
        XLog.i("notification fly-in: " + this.rows.size() + " rows" + (this.rowsSide ? " side" : ""));
        return true;
    }

    private void rowsBack(long now) {
        this.rowsTarget = 1.0f;
        this.rowsStartNs = now;
        this.rowsSettledNs = 0L;
        for (Row r : this.rows) {
            r.delayNs = 0L;
        }
    }

    private void rowsOut(long now) {
        this.rowsWaitUntil = 0L;
        this.rowsSide = true;
        if (this.rowsRunning) {
            this.rowsTarget = 0.0f;
            this.rowsStartNs = now;
            this.rowsSettledNs = 0L;
            return;
        }
        ViewGroup g = stackView();
        if (g == null || !visible(g) || keyguardLocked(g) || !collectRows(g, 1.0f)) {
            return;
        }
        this.rowsTarget = 0.0f;
        this.rowsStartNs = now;
        this.rowsSettledNs = 0L;
        this.rowsRunning = true;
        XLog.i("notification fly-out: " + this.rows.size() + " rows");
    }

    private boolean collectRows(ViewGroup g, float initialX) {
        this.rows.clear();
        this.stack = g;
        this.rowsTop = Float.MAX_VALUE;
        int[] loc = new int[2];
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            if (rowReady(g, c, loc) && (this.rowsSide || !fixedOnOpen(c))) {
                this.rowsTop = Math.min(this.rowsTop, loc[1]);
            }
        }
        if (this.rowsTop == Float.MAX_VALUE) {
            return false;
        }
        addNewRows(g, initialX, 0L);
        return !this.rows.isEmpty();
    }

    private boolean rowReady(ViewGroup g, View c, int[] loc) {
        if (c == null || c.getVisibility() != View.VISIBLE || c.getWidth() == 0 || c.getHeight() == 0) {
            return false;
        }
        c.getLocationOnScreen(loc);
        return loc[1] <= g.getRootView().getHeight();
    }

    private void addNewRows(ViewGroup g, float initialX, long baseElapsedNs) {
        int[] loc = new int[2];
        View rv = g.getRootView();
        float screenW = Math.max(1.0f, rv.getWidth());
        float screenH = Math.max(1.0f, rv.getHeight());
        float density = g.getResources().getDisplayMetrics().density;
        float userTxPx = this.txDp * density;
        float userTyPx = this.tyDp * density;
        int lateIndex = 0;

        for (int i = 0; i < g.getChildCount(); i++) {
            View child = g.getChildAt(i);
            boolean exists = false;
            for (Row existing : this.rows) {
                if (existing.view == child) {
                    exists = true;
                    break;
                }
            }
            if (exists || !rowReady(g, child, loc) || (!this.rowsSide && fixedOnOpen(child))) {
                continue;
            }
            Row row = new Row();
            row.view = child;
            row.late = baseElapsedNs > 0L;
            float cx = loc[0] + (child.getWidth() * 0.5f);
            float cy = loc[1] + (child.getHeight() * 0.5f);
            if (row.late) {
                row.delayNs = baseElapsedNs + Math.min(this.maxDelayNs / 2L, lateIndex * this.staggerNs);
                lateIndex++;
            } else {
                float rank = MotionMath.computeOrderRank(
                        this.order, this.origin, cx, cy, 0.0f, this.rowsTop, screenW, Math.max(1.0f, screenH - this.rowsTop)
                );
                row.delayNs = Math.min(this.maxDelayNs, (long) (this.staggerNs * rank));
            }
            MotionMath.computeOriginOffset(
                    this.origin, cx, cy, 0.0f, this.rowsTop, screenW, Math.max(1.0f, screenH - this.rowsTop),
                    userTxPx, userTyPx, density, this.tmpOff
            );
            row.dx = this.tmpOff[0];
            row.dy = this.tmpOff[1];
            row.rotDeg = this.rotationDeg * MotionMath.computeRotationSign(this.origin, cx, screenW * 0.5f);
            row.wavePhase = ((cy - this.rowsTop) / Math.max(1.0f, screenH - this.rowsTop)) * 5.0f;
            row.density = density;
            row.x = initialX;
            row.v = 0.0f;
            this.rows.add(row);
            applyRow(row);
        }
    }

    private boolean stepRows(long now, float dt) {
        if (this.rowsTarget == 0.0f && (this.stack == null || !this.stack.isShown())) {
            return false;
        }
        long elapsed = now - this.rowsStartNs;
        boolean moving = false;
        for (Row r : this.rows) {
            this.xv[0] = r.x;
            this.xv[1] = r.v;
            if (MotionMath.step(
                    this.model, elapsed, r.delayNs, this.durationNs,
                    this.stiffness, this.dampingCoeff, this.bounce,
                    this.xv, this.rowsTarget, dt
            )) {
                moving = true;
            }
            r.x = this.xv[0];
            r.v = this.xv[1];
            applyRow(r);
        }
        if (moving && elapsed < 2_500_000_000L) {
            return true;
        }
        if (this.rowsTarget == 1.0f) {
            return (this.lastFraction < 0.999f || elapsed < 350_000_000L) && elapsed < REVEAL_NS;
        }
        if (this.rowsSettledNs == 0L) {
            this.rowsSettledNs = now;
        }
        return now - this.rowsSettledNs < HOLD_NS;
    }

    private float visibleCenterY(View v) {
        int actual = Refl.getInt(v, "mActualHeight", -1);
        if (actual <= 0) {
            return v.getHeight() * 0.5f;
        }
        int clipTop = Math.max(0, Refl.getInt(v, "mClipTopAmount", 0));
        return (clipTop + actual) * 0.5f;
    }

    private boolean fixedOnOpen(View c) {
        String n = c.getClass().getSimpleName();
        return n.contains("Footer") || n.contains("Shelf") || n.contains("EmptyShade");
    }

    private void applyRow(Row r) {
        View v = r.view;
        if (v == null) return;
        float inv = 1.0f - r.x;
        float pivX = v.getWidth() * 0.5f;
        float pivY = visibleCenterY(v);
        this.matrix.reset();
        if (this.rowsSide) {
            float s = scaleAt(r.x);
            this.matrix.setScale(s, s, pivX, pivY);
            this.matrix.postTranslate(sideAt(v, r.x, false), 0.0f);
            v.setAnimationMatrix(this.matrix);
            return;
        }
        float s = scaleAt(r.x);
        this.matrix.setScale(s, s, pivX, pivY);
        float rotZ = r.rotDeg + (this.spiralFactor * 16.0f * (r.rotDeg < 0 ? -1f : 1f));
        if (Math.abs(rotZ) > 0.05f) {
            this.matrix.postRotate(rotZ * inv, pivX, pivY);
        }
        if (this.tilt3dDeg > 0.2f && Math.abs(inv) > 0.002f) {
            this.camera.save();
            this.camera.setLocation(0.0f, 0.0f, -14.0f);
            this.camera.rotateX(this.tilt3dDeg * inv);
            this.camera.getMatrix(this.camMatrix);
            this.camera.restore();
            this.camMatrix.preTranslate(-pivX, -pivY);
            this.camMatrix.postTranslate(pivX, pivY);
            this.matrix.postConcat(this.camMatrix);
        }
        float tx = r.dx * inv;
        float ty = r.dy * inv;
        if (this.waveAmpDp > 0.2f && Math.abs(inv) > 0.002f) {
            tx += (float) Math.sin((r.x * Math.PI * 1.5d) + r.wavePhase) * this.waveAmpDp * r.density * inv;
        }
        if (Math.abs(tx) > 0.1f || Math.abs(ty) > 0.1f) {
            this.matrix.postTranslate(tx, ty);
        }
        v.setAnimationMatrix(this.matrix);
        v.setTransitionAlpha(alphaAt(r.x));
    }

    private void watchStack(ViewGroup g) {
        unwatchStack();
        this.observer = g.getViewTreeObserver();
        this.observer.addOnPreDrawListener(this.rowsPreDraw);
    }

    private void unwatchStack() {
        if (this.observer != null && this.observer.isAlive()) {
            this.observer.removeOnPreDrawListener(this.rowsPreDraw);
        }
        this.observer = null;
    }

    private void stopRows() {
        unwatchStack();
        this.rowsRunning = false;
        for (Row r : this.rows) {
            try {
                if (r.view != null) {
                    r.view.setAnimationMatrix(null);
                    r.view.setTransitionAlpha(1.0f);
                }
            } catch (Throwable ignored) {
            }
        }
        this.rows.clear();
        this.stack = null;
    }

    private void stopAll() {
        this.qsWaitUntil = 0L;
        this.rowsWaitUntil = 0L;
        stopQs();
        stopRows();
    }
}
