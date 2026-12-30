package dev.flexy.clockflight;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class SystemUiClockFlight {
    private static final String SYSTEMUI_PKG = "com.android.systemui";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_CANDIDATES = 16;

    private static volatile boolean installed = false;
    private static volatile Context appContext = null;
    private static volatile int clockContainerId = 0;
    private static volatile long lastFlightMs = 0L;
    private static volatile ClockFlightOverlayView activeOverlay = null;

    private static volatile WeakReference<View> exactClockContainerRef = null;
    private static final List<WeakReference<View>> clockCandidates = new CopyOnWriteArrayList<>();

    public static void install(Application app) {
        if (installed || app == null) return;
        installed = true;
        appContext = app.getApplicationContext() != null ? app.getApplicationContext() : app;
        RemoteSettings.warmUp(appContext);

        try {
            clockContainerId = appContext.getResources().getIdentifier(
                    "facewidget_clock_container", "id", SYSTEMUI_PKG);
            XposedBridge.log("ClockFlight: resolved facewidget_clock_container id=0x"
                    + Integer.toHexString(clockContainerId));
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: failed to resolve facewidget_clock_container: " + t);
        }

        ClassLoader cl = app.getClassLoader();
        hookClockDiscovery(cl);
        hookKeyguardUnlock(cl);
        registerUserPresentFallback(appContext);
        XposedBridge.log("ClockFlight: SystemUiClockFlight installed");
    }

    private static void captureExactClockContainer(View v, String source) {
        if (v == null) return;
        WeakReference<View> prevRef = exactClockContainerRef;
        View prev = prevRef != null ? prevRef.get() : null;
        exactClockContainerRef = new WeakReference<>(v);
        if (prev != v) {
            XposedBridge.log("ClockFlight: clock container captured (" + source + ") class="
                    + v.getClass().getSimpleName() + " size=" + v.getWidth() + "x" + v.getHeight());
        }
    }

    private static void tryFindClockInView(View root, String source) {
        if (root == null) return;
        int id = clockContainerId;
        if (id != 0) {
            if (root.getId() == id) {
                captureExactClockContainer(root, source);
                return;
            }
            try {
                View found = root.findViewById(id);
                if (found != null) {
                    captureExactClockContainer(found, source);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        scanHierarchyForClock(root, 40);
    }

    private static void hookClockDiscovery(ClassLoader cl) {
        // 1. O(1) integer ID check in View.onAttachedToWindow for exact One UI 9 facewidget_clock_container
        try {
            XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    View v = (View) param.thisObject;
                    if (v == null) return;
                    int id = clockContainerId;
                    if (id != 0 && v.getId() == id) {
                        captureExactClockContainer(v, "onAttachedToWindow");
                        return;
                    }
                    if (exactClockContainerRef == null || exactClockContainerRef.get() == null) {
                        if (isPotentialLockClockClass(v.getClass().getName())) {
                            trackCandidate(v);
                        }
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: View.onAttachedToWindow hook failed: " + t);
        }

        // 2. Hook NotificationShadeWindowView (direct findViewById(clockContainerId))
        String[] shadeViewClasses = new String[] {
                "com.android.systemui.shade.NotificationShadeWindowView",
                "com.android.systemui.statusbar.phone.NotificationShadeWindowView"
        };
        for (String clsName : shadeViewClasses) {
            try {
                Class<?> shadeCls = XposedHelpers.findClassIfExists(clsName, cl);
                if (shadeCls != null) {
                    XC_MethodHook shadeHook = new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.thisObject instanceof View) {
                                tryFindClockInView((View) param.thisObject, "NotificationShadeWindowView");
                            }
                        }
                    };
                    XposedBridge.hookAllMethods(shadeCls, "onFinishInflate", shadeHook);
                    XposedBridge.hookAllMethods(shadeCls, "onAttachedToWindow", shadeHook);
                }
            } catch (Throwable ignored) {
            }
        }

        // 3. Hook StatusBarKeyguardViewManager to walk its shade/root view for clockContainerId
        try {
            Class<?> sbkvmCls = XposedHelpers.findClassIfExists(
                    "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager", cl);
            if (sbkvmCls != null) {
                XC_MethodHook sbkvmHook = new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        tryCaptureFromKeyguardViewManager(param.thisObject);
                    }
                };
                XposedBridge.hookAllMethods(sbkvmCls, "show", sbkvmHook);
                XposedBridge.hookAllMethods(sbkvmCls, "reset", sbkvmHook);
                XposedBridge.hookAllMethods(sbkvmCls, "onStartedWakingUp", sbkvmHook);
            }
        } catch (Throwable ignored) {
        }

        // 4. Hook KeyguardStatusView as additional discovery path
        try {
            Class<?> ksvCls = XposedHelpers.findClassIfExists("com.android.keyguard.KeyguardStatusView", cl);
            if (ksvCls != null) {
                XC_MethodHook ksvHook = new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject instanceof View) {
                            tryFindClockInView((View) param.thisObject, "KeyguardStatusView");
                        }
                    }
                };
                XposedBridge.hookAllMethods(ksvCls, "onFinishInflate", ksvHook);
                XposedBridge.hookAllMethods(ksvCls, "onLayout", ksvHook);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tryCaptureFromKeyguardViewManager(Object kvm) {
        if (kvm == null) return;
        try {
            // Try direct NotificationShadeWindowView or NotificationShadeWindowController field
            String[] viewFields = new String[] {
                    "mNotificationShadeWindowView",
                    "mKeyguardRootView",
                    "mViewRootImpl"
            };
            for (String f : viewFields) {
                try {
                    Object obj = XposedHelpers.getObjectField(kvm, f);
                    if (obj instanceof View) {
                        tryFindClockInView((View) obj, "StatusBarKeyguardViewManager." + f);
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            try {
                Object ctrl = XposedHelpers.getObjectField(kvm, "mNotificationShadeWindowController");
                if (ctrl != null) {
                    Object v = XposedHelpers.callMethod(ctrl, "getWindowRootView");
                    if (v instanceof View) {
                        tryFindClockInView((View) v, "StatusBarKeyguardViewManager.shadeRoot");
                    }
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isPotentialLockClockClass(String clsName) {
        if (clsName == null) return false;
        boolean hasClockOrFace = clsName.contains("Clock") || clsName.contains("FaceWidget");
        if (!hasClockOrFace) return false;
        boolean inTargetPkg = clsName.startsWith("com.android.systemui.")
                || clsName.startsWith("com.android.keyguard.")
                || clsName.contains("facewidget")
                || clsName.contains("keyguard")
                || clsName.contains("samsung");
        if (!inTargetPkg) return false;
        if (clsName.contains("StatusBar") || clsName.contains("QS") || clsName.contains("Operator")) {
            return false;
        }
        return true;
    }

    private static void scanHierarchyForClock(View root, int budget) {
        if (root == null || budget <= 0) return;
        int[] rem = new int[] { budget };
        scanRecursive(root, rem);
    }

    private static void scanRecursive(View v, int[] rem) {
        if (v == null || rem[0] <= 0) return;
        rem[0]--;
        int id = clockContainerId;
        if (id != 0 && v.getId() == id) {
            captureExactClockContainer(v, "scanRecursive");
            rem[0] = 0;
            return;
        }
        if (isPotentialLockClockClass(v.getClass().getName())) {
            trackCandidate(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            int count = vg.getChildCount();
            for (int i = 0; i < count && rem[0] > 0; i++) {
                scanRecursive(vg.getChildAt(i), rem);
            }
        }
    }

    private static void trackCandidate(View v) {
        if (v == null) return;
        for (WeakReference<View> ref : clockCandidates) {
            View existing = ref.get();
            if (existing == v) return;
            if (existing == null) {
                clockCandidates.remove(ref);
            }
        }
        if (clockCandidates.size() >= MAX_CANDIDATES) {
            Iterator<WeakReference<View>> it = clockCandidates.iterator();
            if (it.hasNext()) {
                clockCandidates.remove(it.next());
            }
        }
        clockCandidates.add(new WeakReference<>(v));
    }

    private static void hookKeyguardUnlock(ClassLoader cl) {
        XC_MethodHook unlockHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Context ctx = appContext;
                if (ctx != null) {
                    String src = param.method.getDeclaringClass().getSimpleName() + "." + param.method.getName();
                    triggerClockFlight(ctx, src);
                }
            }
        };

        // 1. Primary One UI 9 trigger: KeyguardStateControllerImpl
        try {
            Class<?> kscCls = XposedHelpers.findClassIfExists(
                    "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl", cl);
            if (kscCls != null) {
                XposedBridge.hookAllMethods(kscCls, "notifyKeyguardGoingAway", unlockHook);
                XposedBridge.hookAllMethods(kscCls, "notifyKeyguardFadingAway", unlockHook);
                XposedBridge.log("ClockFlight: hooked KeyguardStateControllerImpl unlock methods");
            } else {
                XposedBridge.log("ClockFlight: KeyguardStateControllerImpl not found");
            }
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: KeyguardStateControllerImpl hook failed: " + t);
        }

        // 2. Primary One UI 9 trigger: KeyguardViewMediator
        try {
            Class<?> kvmCls = XposedHelpers.findClassIfExists(
                    "com.android.systemui.keyguard.KeyguardViewMediator", cl);
            if (kvmCls != null) {
                XposedBridge.hookAllMethods(kvmCls, "handleStartKeyguardExitAnimation", unlockHook);
                XposedBridge.hookAllMethods(kvmCls, "keyguardGoingAway", unlockHook);
                XposedBridge.log("ClockFlight: hooked KeyguardViewMediator unlock methods");
            } else {
                XposedBridge.log("ClockFlight: KeyguardViewMediator not found");
            }
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: KeyguardViewMediator hook failed: " + t);
        }
    }

    private static void registerUserPresentFallback(final Context ctx) {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_USER_PRESENT);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent != null && Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                        triggerClockFlight(ctx, "ACTION_USER_PRESENT");
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: ACTION_USER_PRESENT register failed: " + t);
        }
    }

    private static void triggerClockFlight(final Context ctx, final String source) {
        long now = SystemClock.uptimeMillis();
        if (now - lastFlightMs < 900L) return;

        final Settings cfg = RemoteSettings.get(ctx);
        if (!cfg.enabled || !cfg.hasValidTarget()) return;

        lastFlightMs = now;

        Runnable runOnMain = () -> executeClockFlight(ctx, cfg, source);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runOnMain.run();
        } else {
            MAIN.post(runOnMain);
        }
    }

    private static void executeClockFlight(final Context ctx, final Settings cfg, String source) {
        try {
            final View clockView = findBestLockClockView(ctx);
            if (clockView == null) {
                XposedBridge.log("ClockFlight: unlock (" + source + ") skipped — no lockscreen clock view found");
                return;
            }

            int w = clockView.getWidth();
            int h = clockView.getHeight();
            if (w <= 0 || h <= 0) {
                XposedBridge.log("ClockFlight: unlock (" + source + ") skipped — clock view size " + w + "x" + h);
                return;
            }

            int[] loc = new int[2];
            clockView.getLocationOnScreen(loc);
            RectF startRect = new RectF(loc[0], loc[1], loc[0] + w, loc[1] + h);
            RectF endRect = new RectF(
                    cfg.targetX,
                    cfg.targetY,
                    cfg.targetX + cfg.targetW,
                    cfg.targetY + cfg.targetH);

            Bitmap bmp = captureViewBitmap(clockView, w, h);
            if (bmp == null) return;

            XposedBridge.log("ClockFlight: flight started via " + source
                    + " [" + Math.round(startRect.left) + "," + Math.round(startRect.top)
                    + " " + w + "x" + h + "] -> ["
                    + cfg.targetX + "," + cfg.targetY + " " + cfg.targetW + "x" + cfg.targetH + "]");

            if (cfg.hideLockClock) {
                try {
                    clockView.setAlpha(0f);
                } catch (Throwable ignored) {
                }
                MAIN.postDelayed(() -> {
                    try {
                        clockView.setAlpha(1f);
                    } catch (Throwable ignored) {
                    }
                }, cfg.durationMs + 180L);
            }

            // Notify launcher to hide & crossfade Home clock widget
            try {
                Intent broadcast = new Intent(LauncherClockTracker.ACTION_CLOCK_FLIGHT_START);
                broadcast.setPackage("com.sec.android.app.launcher");
                broadcast.putExtra(LauncherClockTracker.EXTRA_DURATION_MS, cfg.durationMs);
                ctx.sendBroadcast(broadcast);
            } catch (Throwable ignored) {
            }

            showFlightOverlay(ctx, bmp, startRect, endRect, cfg);
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: executeClockFlight (" + source + ") failed: " + t);
        }
    }

    private static View findBestLockClockView(Context ctx) {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();

        // 1. Prefer the exact One UI 9 facewidget_clock_container
        WeakReference<View> exactRef = exactClockContainerRef;
        View exact = exactRef != null ? exactRef.get() : null;
        if (exact != null) {
            try {
                if (exact.isAttachedToWindow() && exact.getWidth() > 40 && exact.getHeight() > 30) {
                    return exact;
                }
            } catch (Throwable ignored) {
            }
        }

        // 2. Fallback to discovered clock candidates
        float density = dm.density;
        int minW = Math.round(140f * density);
        int minH = Math.round(70f * density);
        int maxTopY = Math.round(dm.heightPixels * 0.70f);

        View best = null;
        long bestArea = 0L;
        int[] loc = new int[2];

        for (WeakReference<View> ref : clockCandidates) {
            View v = ref.get();
            if (v == null) {
                clockCandidates.remove(ref);
                continue;
            }
            try {
                if (!v.isAttachedToWindow() || !v.isShown()) continue;
                int w = v.getWidth();
                int h = v.getHeight();
                if (w < minW || h < minH) continue;
                if (h > dm.heightPixels * 0.85f) continue;

                v.getLocationOnScreen(loc);
                if (loc[1] < -20 || loc[1] >= maxTopY) continue;
                if (loc[0] + w <= 0 || loc[0] >= dm.widthPixels) continue;

                long area = (long) w * (long) h;
                if (area > bestArea) {
                    bestArea = area;
                    best = v;
                }
            } catch (Throwable ignored) {
            }
        }
        return best;
    }

    private static Bitmap captureViewBitmap(View view, int w, int h) {
        try {
            int maxDim = Math.max(w, h);
            float scale = maxDim > 1080 ? (1080f / maxDim) : 1f;
            int bw = Math.max(1, Math.round(w * scale));
            int bh = Math.max(1, Math.round(h * scale));

            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            if (scale < 1f) {
                c.scale(scale, scale);
            }
            float prevAlpha = view.getAlpha();
            if (prevAlpha < 0.05f) {
                view.setAlpha(1f);
            }
            view.draw(c);
            if (prevAlpha < 0.05f) {
                view.setAlpha(prevAlpha);
            }
            return bmp;
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: captureViewBitmap failed: " + t);
            return null;
        }
    }

    private static void showFlightOverlay(final Context ctx, final Bitmap bmp,
                                          final RectF startRect, final RectF endRect,
                                          final Settings cfg) {
        try {
            final WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) {
                if (!bmp.isRecycled()) bmp.recycle();
                return;
            }

            if (activeOverlay != null) {
                try {
                    wm.removeViewImmediate(activeOverlay);
                } catch (Throwable ignored) {
                }
                activeOverlay = null;
            }

            final ClockFlightOverlayView[] holder = new ClockFlightOverlayView[1];
            ClockFlightOverlayView view = new ClockFlightOverlayView(
                    ctx, bmp, startRect, endRect, cfg, () -> MAIN.post(() -> {
                        ClockFlightOverlayView cur = holder[0];
                        if (cur != null) {
                            if (activeOverlay == cur) activeOverlay = null;
                            try {
                                wm.removeViewImmediate(cur);
                            } catch (Throwable ignored) {
                            }
                        }
                    }));
            holder[0] = view;

            int[] types = new int[] { 2036, 2024, 2017, 2038 };
            boolean added = false;
            for (int type : types) {
                try {
                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            type,
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                                    | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                            PixelFormat.TRANSLUCENT);
                    lp.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                    lp.setTitle("FluidLock ClockFlight");
                    try {
                        float maxHz = 60f;
                        for (float hz : wm.getDefaultDisplay().getSupportedRefreshRates()) {
                            maxHz = Math.max(maxHz, hz);
                        }
                        lp.preferredRefreshRate = maxHz;
                    } catch (Throwable ignored) {
                    }
                    wm.addView(view, lp);
                    added = true;
                    break;
                } catch (Throwable ignored) {
                }
            }

            if (added) {
                activeOverlay = view;
                view.start();
            } else if (!bmp.isRecycled()) {
                bmp.recycle();
            }
        } catch (Throwable t) {
            if (!bmp.isRecycled()) bmp.recycle();
            XposedBridge.log("ClockFlight: showFlightOverlay failed: " + t);
        }
    }
}
