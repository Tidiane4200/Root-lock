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

    private static final Pattern TIME_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}$");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean installed = false;
    private static volatile boolean receiverRegistered = false;
    private static volatile WeakReference<View> trackedWidgetRef = null;
    private static volatile long lastInspectMs = 0L;
    private static volatile int hideGeneration = 0;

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

            String matchedPkg = matchClockWidget(widget);
            if (matchedPkg == null) return;

            lastInspectMs = now;
            trackedWidgetRef = new WeakReference<View>(widget);
            RemoteSettings.reportTargetAsync(ctx, loc[0], loc[1], w, h, matchedPkg);
        } catch (Throwable ignored) {
        }
    }

    private static String matchClockWidget(AppWidgetHostView widget) {
        String pkg = "";
        try {
            AppWidgetProviderInfo info = widget.getAppWidgetInfo();
            if (info != null && info.provider != null) {
                String rawPkg = info.provider.getPackageName();
                String rawCls = info.provider.getClassName();
                pkg = rawPkg != null ? rawPkg : "";
                String pkgLower = pkg.toLowerCase(Locale.ROOT);
                String clsLower = rawCls != null ? rawCls.toLowerCase(Locale.ROOT) : "";

                // Never match calendar, wellbeing, notes, or messaging widgets
                if (pkgLower.contains("calendar")
                        || pkgLower.contains("wellbeing")
                        || pkgLower.contains("reminder")
                        || pkgLower.contains("notes")
                        || pkgLower.contains("mail")
                        || pkgLower.contains("messaging")) {
                    return null;
                }

                if (pkgLower.contains("clock")
                        || pkgLower.contains("daemonapp")
                        || pkgLower.contains("deskclock")
                        || pkgLower.contains("fluidclock")
                        || pkgLower.contains("oneglass")) {
                    return pkg;
                }
                if (clsLower.contains("clock")
                        || clsLower.contains("weatherclock")) {
                    return pkg;
                }
            }
        } catch (Throwable ignored) {
        }

        // Fallback: inspect visible TextView children for a large clock time string (e.g. 13:06)
        int[] budget = new int[] { 60 };
        if (containsClockTextView(widget, budget)) {
            return pkg.isEmpty() ? "widget.clock" : pkg;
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

            long fadeStartDelay = Math.round(durationMs * 0.65f);
            final long fadeDur = Math.max(120L, Math.round(durationMs * 0.35f));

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
            }, durationMs + 250L);
        });
    }
}
