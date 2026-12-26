package dev.flexy.powermenu;

import android.app.Application;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static volatile boolean installed;
    private static volatile boolean hookedLate;

    private static boolean canSeeGlobalActions(ClassLoader cl) {
        if (cl == null) return false;
        return XposedHelpers.findClassIfExists(
                "com.samsung.android.globalactions.presentation.SamsungGlobalActionsPresenter", cl) != null;
    }

    private static void installNow(ClassLoader cl) {
        if (installed || cl == null) return;
        installed = true;
        try {
            PowerMenuHook.install(cl);
            XposedBridge.log("PowerMenu: hooked com.android.systemui");
        } catch (Throwable t) {
            XposedBridge.log("PowerMenu: install failed: " + t);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !SYSTEMUI.equals(lpparam.packageName)) {
            return;
        }
        if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) {
            return;
        }
        if (canSeeGlobalActions(lpparam.classLoader)) {
            installNow(lpparam.classLoader);
        } else if (!hookedLate) {
            hookedLate = true;
            try {
                XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Application app = (Application) param.thisObject;
                            if (app != null && SYSTEMUI.equals(app.getPackageName())) {
                                installNow(app.getClassLoader());
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }
}
