package dev.flexy.todayflow;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String LAUNCHER_PKG = "com.sec.android.app.launcher";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !LAUNCHER_PKG.equals(lpparam.packageName)) return;
        try {
            TodayFlowHook.install(lpparam.classLoader);
            XposedBridge.log("TodayFlow: hooked " + LAUNCHER_PKG);
        } catch (Throwable t) {
            XposedBridge.log("TodayFlow: init failed: " + t);
        }
    }
}
