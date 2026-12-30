package dev.flexy.clockflight;

import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.regex.Pattern;

public final class LauncherClockTracker {
    public static final String ACTION_CLOCK_FLIGHT_START = "dev.flexy.fluidlock.CLOCK_FLIGHT_START";
    public static final String EXTRA_DURATION_MS = "duration_ms";

    private static final String PKG_FLUIDLOCK = "dev.flexy.fluidlock";
    private static final String PKG_SAMSUNG_CLOCK = "com.sec.android.app.clockpackage";

    private static final int PRIORITY_FLUID_CLOCK = 100;
    private static final int PRIORITY_SAMSUNG_CLOCK = 50;
    private static final int PRIORITY_FALLBACK_CLOCK = 10;

    private static final Pattern TIME_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}$");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean installed = false;
    private static volatile boolean receiverRegistered = false;
    private static volatile WeakReference<View> trackedWidgetRef = null;
    private static volatile int trackedPriority = 0;
    private static volatile long lastInspectMs = 0L;
    private static volatile int hideGeneration = 0;

    private static final class MatchResult {
        final String pkg;
        final int priority;

        MatchResult(String pkg, int priority) {
            this.pkg = pkg;
            this.priority = priority;
        }
    }

    public static void install(ClassLoader cl) {
        if (installed) return;
        installed = true;

        XC_MethodHook layoutHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!(param.thisObject instanceof AppWidgetHostView)) return;
                AppWidgetHostView widget = (AppWidgetHostView) param.thisObject;
                onWidgetLayout(widget);
            }
        };

        try {
            XposedHelpers.findAndHookMethod(
                    AppWidgetHostView.class,
                    "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class,
                    layoutHook);
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: AppWidgetHostView.onLayout hook failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    View.class,
                    "onLayout",
                    boolean.class, int.class, int.class, int.class, int.class,
                    layoutHook);
        } catch (Throwable t) {
            XposedBridge.log("ClockFlight: View.onLayout hook failed: " + t);
        }
    }

    private static void onWidgetLayout(AppWidgetHostView widget) {
        try {
            if (!widget.isAttachedToWindow() || !widget.isShown()) return;
            Context ctx = widget.getContext();
            if (ctx == null) return;

            ensureReceiver(ctx);

            long now = SystemClock.uptimeMillis();
            if (now - lastInspectMs < 120L) return;

            int w = widget.getWidth();
            int h = widget.getHeight();
            if (w <= 80 || h <= 40) return;

            int[] loc = new int[2];
            widget.getLocationOnScreen(loc);
            DisplayMetrics dm = widget.getResources().getDisplayMetrics();
            int screenW = dm.widthPixels;
            int screenH = dm.heightPixels;

            int cx = loc[0] + (w / 2);
            if (cx < 0 || cx > screenW || loc[1] <= 0 || loc[1] >= screenH) {
                return;
            }

            MatchResult match = matchClockWidget(widget);
            if (match == null) return;

            // Check if a higher-priority widget (e.g. our FluidClock widget) is still active on screen
            WeakReference<View> curRef = trackedWidgetRef;
            View curView = curRef != null ? curRef.get() : null;
            boolean curAlive = curView != null && curView.isAttachedToWindow() && curView.isShown();
            if (!curAlive) {
                trackedPriority = 0;
            }
            if (curAlive && curView != widget && match.priority < trackedPriority) {
                return;
            }

            lastInspectMs = now;
            trackedWidgetRef = new WeakReference<View>(widget);
            trackedPriority = match.priority;
            RemoteSettings.reportTargetAsync(ctx, loc[0], loc[1], w, h, match.pkg);
        } catch (Throwable ignored) {
        }
    }

    private static MatchResult matchClockWidget(AppWidgetHostView widget) {
        String pkg = "";
        try {
            AppWidgetProviderInfo info = widget.getAppWidgetInfo();
            if (info != null && info.provider != null) {
                String rawPkg = info.provider.getPackageName();
                String rawCls = info.provider.getClassName();
                pkg = rawPkg != null ? rawPkg : "";
                String pkgLower = pkg.toLowerCase(Locale.ROOT);
                String clsLower = rawCls != null ? rawCls.toLowerCase(Locale.ROOT) : "";

                // 1. Highest priority: our own FluidClock widget (dev.flexy.fluidlock / FluidClockWidgetProvider)
                if (PKG_FLUIDLOCK.equals(pkg)
                        || clsLower.contains("fluidclockwidgetprovider")
                        || pkgLower.contains("fluidclock")) {
                    return new MatchResult("FluidClock (" + pkg + ")", PRIORITY_FLUID_CLOCK);
                }

                // Never match calendar, wellbeing, notes, or messaging widgets
                if (pkgLower.contains("calendar")
                        || pkgLower.contains("wellbeing")
                        || pkgLower.contains("reminder")
                        || pkgLower.contains("notes")
                        || pkgLower.contains("mail")
                        || pkgLower.contains("messaging")) {
                    return null;
                }

                // 2. Samsung Clock automatic fallback
                if (PKG_SAMSUNG_CLOCK.equals(pkg)) {
                    return new MatchResult(pkg, PRIORITY_SAMSUNG_CLOCK);
                }

                if (pkgLower.contains("clock")
                        || pkgLower.contains("daemonapp")
                        || pkgLower.contains("deskclock")
                        || pkgLower.contains("oneglass")) {
                    return new MatchResult(pkg, PRIORITY_FALLBACK_CLOCK);
                }
                if (clsLower.contains("clock")
                        || clsLower.contains("weatherclock")) {
                    return new MatchResult(pkg, PRIORITY_FALLBACK_CLOCK);
                }
            }
        } catch (Throwable ignored) {
        }

        // 3. Fallback: inspect visible TextView children for a clock time string (e.g. 13:06)
        int[] budget = new int[] { 60 };
        if (containsClockTextView(widget, budget)) {
            return new MatchResult(pkg.isEmpty() ? "widget.clock" : pkg, PRIORITY_FALLBACK_CLOCK);
        }
        return null;
    }

    private static boolean containsClockTextView(View v, int[] budget) {
        if (v == null || budget[0] <= 0 || !v.isShown()) return false;
        budget[0]--;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String txt = cs.toString().trim();
                if (txt.length() >= 4 && txt.length() <= 5 && TIME_PATTERN.matcher(txt).matches()) {
                    return true;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            int count = vg.getChildCount();
            for (int i = 0; i < count && budget[0] > 0; i++) {
                if (containsClockTextView(vg.getChildAt(i), budget)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void ensureReceiver(Context ctx) {
        if (receiverRegistered) return;
        synchronized (LauncherClockTracker.class) {
            if (receiverRegistered) return;
            try {
                final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
                RemoteSettings.warmUp(app);
                IntentFilter filter = new IntentFilter(ACTION_CLOCK_FLIGHT_START);
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context c, Intent intent) {
                        if (intent == null || !ACTION_CLOCK_FLIGHT_START.equals(intent.getAction())) return;
                        Settings cfg = RemoteSettings.get(app);
                        if (!cfg.enabled || !cfg.hideHomeWidget) return;
                        int durationMs = intent.getIntExtra(EXTRA_DURATION_MS, cfg.durationMs);
                        durationMs = Math.max(200, Math.min(1500, durationMs));
                        hideAndRevealHomeWidget(durationMs);
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    app.registerReceiver(receiver, filter);
                }
                receiverRegistered = true;
                XposedBridge.log("ClockFlight: launcher receiver registered");
            } catch (Throwable t) {
                XposedBridge.log("ClockFlight: launcher registerReceiver failed: " + t);
            }
        }
    }

    private static void hideAndRevealHomeWidget(final int durationMs) {
        MAIN.post(() -> {
            WeakReference<View> ref = trackedWidgetRef;
            final View widget = ref != null ? ref.get() : null;
            if (widget == null) return;

            final int gen = ++hideGeneration;
            try {
                widget.animate().cancel();
                widget.setAlpha(0f);
            } catch (Throwable ignored) {
            }

            // Smooth crossfade-in over 0.62..0.95 as overlay fades out over 0.68..1.00
            long fadeStartDelay = Math.round(durationMs * 0.62f);
            final long fadeDur = Math.max(100L, Math.round(durationMs * 0.33f));

            MAIN.postDelayed(() -> {
                if (hideGeneration != gen) return;
                try {
                    widget.animate()
                            .alpha(1f)
                            .setDuration(fadeDur)
                            .start();
                } catch (Throwable ignored) {
                    try {
                        widget.setAlpha(1f);
                    } catch (Throwable ignored2) {
                    }
                }
            }, fadeStartDelay);

            // Guaranteed safety restore
            MAIN.postDelayed(() -> {
                if (hideGeneration != gen) return;
                try {
                    widget.animate().cancel();
                    widget.setAlpha(1f);
                } catch (Throwable ignored) {
                }
            }, durationMs + 220L);
        });
    }
}
