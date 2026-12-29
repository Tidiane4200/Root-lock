package dev.flexy.hapticflow;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.SystemClock;
import android.view.KeyEvent;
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

    private static final String CLS_FAST_RV =
            "com.honeyspace.ui.common.FastRecyclerView";
    private static final String CLS_WORKSPACE_RV =
            "com.honeyspace.ui.honeypots.workspace.presentation.WorkspaceFastRecyclerView";
    private static final String CLS_APPLIST_RV =
            "com.honeyspace.ui.honeypots.applist.presentation.ApplistFastRecyclerView";
    private static final String CLS_SAMSUNG_VOLUME_DIALOG =
            "com.android.systemui.volume.SamsungVolumeDialogImpl";
    private static final String CLS_VOLUME_DIALOG =
            "com.android.systemui.volume.VolumeDialogImpl";
    private static final String CLS_VOLUME_PANEL_WINDOW =
            "com.android.systemui.volume.view.standard.VolumePanelWindow";

    private static volatile boolean launcherHooked = false;
    private static volatile boolean systemUiRegistered = false;
    private static volatile boolean volumePanelHooked = false;
    private static volatile Context systemUiCtx = null;
    private static final WeakHashMap<View, Long> lastFolderHapticMs = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> lastDrawerHapticMs = new WeakHashMap<>();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null) return;
        if (LAUNCHER.equals(lpparam.packageName)) {
            installLauncherHooks(lpparam.classLoader);
        } else if (SYSTEMUI.equals(lpparam.packageName)) {
            if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;
            installSystemUiHook(lpparam.classLoader);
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
                            if (v == null || v.getVisibility() != View.VISIBLE) return;
                            if (isOpenFolderView(v)) {
                                triggerFolderHaptic(v);
                            } else if (isAppDrawerView(v)) {
                                triggerAppDrawerHaptic(v);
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
                            if (newVis == View.VISIBLE && v.getVisibility() != View.VISIBLE) {
                                if (isOpenFolderView(v)) {
                                    param.setObjectExtra("hf_folder", Boolean.TRUE);
                                } else if (isAppDrawerView(v)) {
                                    param.setObjectExtra("hf_drawer", Boolean.TRUE);
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            View v = (View) param.thisObject;
                            if (v == null || v.getVisibility() != View.VISIBLE) return;
                            if (Boolean.TRUE.equals(param.getObjectExtra("hf_folder"))) {
                                triggerFolderHaptic(v);
                            } else if (Boolean.TRUE.equals(param.getObjectExtra("hf_drawer"))) {
                                triggerAppDrawerHaptic(v);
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

    private static boolean isAppDrawerView(View v) {
        String name = v.getClass().getName();
        return name.contains("ApplistContainer") || name.endsWith(".ApplistFastRecyclerView");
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

    private static void triggerAppDrawerHaptic(View v) {
        try {
            Settings cfg = RemoteSettings.get(v.getContext());
            if (!cfg.enabled || !cfg.onAppDrawer) return;

            long now = SystemClock.uptimeMillis();
            synchronized (lastDrawerHapticMs) {
                Long prev = lastDrawerHapticMs.get(v);
                if (prev != null && now - prev < 260L) return;
                lastDrawerHapticMs.put(v, now);
            }
            HapticUtil.pulse(v.getContext(), cfg.strength);
        } catch (Throwable ignored) {
        }
    }

    private static void installSystemUiHook(ClassLoader cl) {
        hookVolumePanelClasses(cl);
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                            systemUiCtx = app.getApplicationContext();
                            registerSystemReceivers(app);
                            hookVolumePanelClasses(app.getClassLoader());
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

    private static void triggerVolumeHaptic(Context ctx) {
        Context c = ctx != null ? ctx : systemUiCtx;
        if (c == null) return;
        try {
            Settings cfg = RemoteSettings.get(c);
            if (!cfg.enabled || !cfg.onVolumeStep) return;
            HapticUtil.pulse(c, cfg.strength);
        } catch (Throwable ignored) {
        }
    }

    private static synchronized void hookVolumePanelClasses(ClassLoader cl) {
        if (volumePanelHooked || cl == null) return;
        boolean hookedAny = false;
        try {
            Class<?> samVolCls = XposedHelpers.findClassIfExists(CLS_SAMSUNG_VOLUME_DIALOG, cl);
            if (samVolCls == null) {
                samVolCls = XposedHelpers.findClassIfExists(CLS_VOLUME_DIALOG, cl);
            }
            if (samVolCls != null) {
                XC_MethodHook showHook = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            triggerVolumeHaptic(systemUiCtx);
                        } catch (Throwable ignored) {
                        }
                    }
                };
                for (String m : new String[]{"show", "showH", "onShowRequested"}) {
                    try {
                        if (!XposedBridge.hookAllMethods(samVolCls, m, showHook).isEmpty()) {
                            hookedAny = true;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            Class<?> panelWinCls = XposedHelpers.findClassIfExists(CLS_VOLUME_PANEL_WINDOW, cl);
            if (panelWinCls != null) {
                XC_MethodHook keyHook = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            if (param.args != null && param.args.length > 0 && param.args[0] instanceof KeyEvent) {
                                KeyEvent ke = (KeyEvent) param.args[0];
                                if (ke.getAction() == KeyEvent.ACTION_DOWN) {
                                    int code = ke.getKeyCode();
                                    if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
                                        triggerVolumeHaptic(systemUiCtx);
                                    }
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                };
                try {
                    if (!XposedBridge.hookAllMethods(panelWinCls, "dispatchKeyEvent", keyHook).isEmpty()) {
                        hookedAny = true;
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }

        if (hookedAny) {
            volumePanelHooked = true;
            XposedBridge.log("HapticFlow: hooked Samsung volume dialog/panel");
        }
    }

    private static synchronized void registerSystemReceivers(final Context ctx) {
        if (systemUiRegistered || ctx == null) return;
        systemUiRegistered = true;
        systemUiCtx = ctx.getApplicationContext();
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
                            if (cfg.onVolumeStep) {
                                HapticUtil.pulse(c, cfg.strength);
                            }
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
