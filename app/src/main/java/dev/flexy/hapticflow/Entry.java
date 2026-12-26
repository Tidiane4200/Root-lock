package dev.flexy.hapticflow;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import java.util.WeakHashMap;

public final class Entry implements IXposedHookLoadPackage {
    private static final String LAUNCHER = "com.sec.android.app.launcher";
    private static final String SYSTEMUI = "com.android.systemui";
    private static final String ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION";
    private static final String EXTRA_VOLUME_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE";
    private static final String EXTRA_PREV_VOLUME_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";

    private static final String CLS_FAST_RV =
            "com.honeyspace.ui.common.FastRecyclerView";
    private static final String CLS_WORKSPACE_RV =
            "com.honeyspace.ui.honeypots.workspace.presentation.WorkspaceFastRecyclerView";
    private static final String CLS_APPLIST_RV =
            "com.honeyspace.ui.honeypots.applist.presentation.ApplistFastRecyclerView";

    private static volatile boolean launcherHooked = false;
    private static volatile boolean systemUiRegistered = false;
    private static final WeakHashMap<View, Long> lastFolderHapticMs = new WeakHashMap<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null) return;
        if (LAUNCHER.equals(lpparam.packageName)) {
            installLauncherHooks(lpparam.classLoader);
        } else if (SYSTEMUI.equals(lpparam.packageName)) {
            if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;
            installSystemUiHook();
        }
    }

    private static void installLauncherHooks(ClassLoader cl) {
        if (launcherHooked || cl == null) return;
        synchronized (Entry.class) {
            if (launcherHooked) return;
            launcherHooked = true;
            try {
                Class<?> fastRvCls = XposedHelpers.findClassIfExists(CLS_FAST_RV, cl);
                final Class<?> workspaceCls = XposedHelpers.findClassIfExists(CLS_WORKSPACE_RV, cl);
                final Class<?> applistCls = XposedHelpers.findClassIfExists(CLS_APPLIST_RV, cl);

                if (fastRvCls != null) {
                    XposedBridge.hookAllMethods(fastRvCls, "snapToPageWithVelocity", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                Object self = param.thisObject;
                                if (!(self instanceof View)) return;
                                boolean isHome = workspaceCls != null && workspaceCls.isInstance(self);
                                boolean isDrawer = applistCls != null && applistCls.isInstance(self);
                                if (!isHome && !isDrawer) return;
                                if (param.args == null || param.args.length < 1 || !(param.args[0] instanceof Integer)) {
                                    return;
                                }

                                int targetPage = (Integer) param.args[0];
                                int currentPage = readCurrentPage(self);
                                if (currentPage != Integer.MIN_VALUE && targetPage == currentPage) {
                                    return;
                                }

                                View v = (View) self;
                                Settings cfg = RemoteSettings.get(v.getContext());
                                if (!cfg.enabled) return;
                                if ((isHome && cfg.onPageChange) || (isDrawer && cfg.onAppDrawer)) {
                                    HapticUtil.pulse(v.getContext(), cfg.strength);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                    XposedBridge.log("HapticFlow: hooked FastRecyclerView.snapToPageWithVelocity");
                }
            } catch (Throwable t) {
                XposedBridge.log("HapticFlow: snapToPageWithVelocity hook failed: " + t);
            }

            try {
                XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.thisObject;
                            if (v != null && v.getVisibility() == View.VISIBLE && isOpenFolderView(v)) {
                                triggerFolderHaptic(v);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });

                XposedHelpers.findAndHookMethod(View.class, "setVisibility", int.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.thisObject;
                            if (v == null) return;
                            int newVis = (Integer) param.args[0];
                            if (newVis == View.VISIBLE && v.getVisibility() != View.VISIBLE && isOpenFolderView(v)) {
                                param.setObjectExtra("hf_folder", Boolean.TRUE);
                            }
                        } catch (Throwable ignored) {
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            if (!Boolean.TRUE.equals(param.getObjectExtra("hf_folder"))) return;
                            View v = (View) param.thisObject;
                            if (v != null && v.getVisibility() == View.VISIBLE) {
                                triggerFolderHaptic(v);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
                XposedBridge.log("HapticFlow: hooked launcher folder haptics");
            } catch (Throwable t) {
                XposedBridge.log("HapticFlow: folder hook failed: " + t);
            }
        }
    }

    private static int readCurrentPage(Object rv) {
        try {
            Object res = XposedHelpers.callMethod(rv, "getCurrentPage");
            if (res instanceof Integer) return (Integer) res;
        } catch (Throwable ignored) {
        }
        String[] fields = new String[] {"currentPage", "mCurrentPage"};
        for (String f : fields) {
            try {
                return XposedHelpers.getIntField(rv, f);
            } catch (Throwable ignored) {
            }
        }
        return Integer.MIN_VALUE;
    }

    private static boolean isOpenFolderView(View v) {
        String name = v.getClass().getName();
        return name.contains("OpenFolder") || name.contains("FolderContainer");
    }

    private static void triggerFolderHaptic(View v) {
        try {
            Settings cfg = RemoteSettings.get(v.getContext());
            if (!cfg.enabled || !cfg.onFolderOpen) return;

            long now = SystemClock.uptimeMillis();
            synchronized (lastFolderHapticMs) {
                Long prev = lastFolderHapticMs.get(v);
                if (prev != null && now - prev < 260L) return;
                lastFolderHapticMs.put(v, now);
            }
            HapticUtil.pulse(v.getContext(), cfg.strength);
        } catch (Throwable ignored) {
        }
    }

    private static void installSystemUiHook() {
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                            registerSystemReceivers(app);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("HapticFlow: SystemUI onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("HapticFlow: hook Application.onCreate failed: " + t);
        }
    }

    private static synchronized void registerSystemReceivers(final Context ctx) {
        if (systemUiRegistered || ctx == null) return;
        systemUiRegistered = true;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(ACTION_VOLUME_CHANGED);
            filter.addAction(Intent.ACTION_USER_PRESENT);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (intent == null) return;
                    try {
                        String action = intent.getAction();
                        if (action == null) return;
                        Settings cfg = RemoteSettings.get(c);
                        if (!cfg.enabled) return;

                        if (ACTION_VOLUME_CHANGED.equals(action)) {
                            if (!cfg.onVolumeStep) return;
                            int cur = intent.getIntExtra(EXTRA_VOLUME_VALUE, -1);
                            int prev = intent.getIntExtra(EXTRA_PREV_VOLUME_VALUE, -2);
                            if (cur >= 0 && cur == prev) return;
                            HapticUtil.pulse(c, cfg.strength);
                        } else if (Intent.ACTION_USER_PRESENT.equals(action)) {
                            if (cfg.onUnlock) {
                                HapticUtil.pulse(c, cfg.strength);
                            }
                        } else if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                            if (cfg.onCharge) {
                                HapticUtil.pulse(c, cfg.strength);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };

            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            XposedBridge.log("HapticFlow: SystemUI receivers registered");
        } catch (Throwable t) {
            systemUiRegistered = false;
            XposedBridge.log("HapticFlow: registerReceiver failed: " + t);
        }
    }
}
