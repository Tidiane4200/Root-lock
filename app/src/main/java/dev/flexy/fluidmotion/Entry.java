package dev.flexy.fluidmotion;

import android.app.Application;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String LAUNCHER = "com.sec.android.app.launcher";
    private static final String SYSTEMUI = "com.android.systemui";
    private static volatile boolean launcherInstalled;
    private static volatile boolean launcherHookedLate;
    private static volatile boolean systemUiInstalled;
    private static volatile boolean systemUiHookedLate;

    private static boolean canSeeLauncher(ClassLoader cl) {
        if (cl == null) return false;
        try {
            Class.forName("com.android.systemui.shared.system.smartspace.ILauncherUnlockAnimationController$Stub", false, cl);
            return true;
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("com.honeyspace.ui.common.CellLayout", false, cl);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static synchronized void installLauncher(ClassLoader cl) {
        if (launcherInstalled || cl == null) return;
        try {
            if (UnlockFlyIn.install(cl)) {
                launcherInstalled = true;
            }
        } catch (Throwable t) {
            XLog.e("launcher unlock install failed", t);
        }
    }

    private static boolean canSeeSystemUi(ClassLoader cl) {
        if (cl == null) return false;
        try {
            Class.forName("com.android.systemui.statusbar.NotificationListener", false, cl);
            return true;
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("com.android.systemui.SystemUIApplication", false, cl);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static synchronized void installSystemUi(ClassLoader cl) {
        if (systemUiInstalled || cl == null) return;
        systemUiInstalled = true;
        try {
            AppUnlock.install(cl);
        } catch (Throwable t) {
            XLog.e("systemui app-unlock install failed", t);
        }
        try {
            ShadeFlyIn.install(cl);
        } catch (Throwable t) {
            XLog.e("systemui shade install failed", t);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null || lpparam.classLoader == null) {
            return;
        }
        try {
            if (SYSTEMUI.equals(lpparam.packageName)
                    && (lpparam.processName == null || SYSTEMUI.equals(lpparam.processName))) {
                if (canSeeSystemUi(lpparam.classLoader)) {
                    installSystemUi(lpparam.classLoader);
                }
                if (!systemUiInstalled && !systemUiHookedLate) {
                    systemUiHookedLate = true;
                    XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Application app = (Application) param.thisObject;
                                if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                                    installSystemUi(app.getClassLoader());
                                }
                            } catch (Throwable t) {
                                XLog.e("systemui late install failed", t);
                            }
                        }
                    });
                }
            }
            if (LAUNCHER.equals(lpparam.packageName)
                    && (lpparam.processName == null || LAUNCHER.equals(lpparam.processName))) {
                if (canSeeLauncher(lpparam.classLoader)) {
                    installLauncher(lpparam.classLoader);
                }
                if (!launcherInstalled && !launcherHookedLate) {
                    launcherHookedLate = true;
                    XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Application app = (Application) param.thisObject;
                                if (app != null && LAUNCHER.equals(app.getPackageName())) {
                                    installLauncher(app.getClassLoader());
                                }
                            } catch (Throwable t) {
                                XLog.e("launcher late install failed", t);
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            XLog.e("entry handleLoadPackage failed", t);
        }
    }
}
