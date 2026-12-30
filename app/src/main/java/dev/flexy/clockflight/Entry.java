package dev.flexy.clockflight;

import android.app.Application;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String LAUNCHER_PKG = "com.sec.android.app.launcher";
    private static final String SYSTEMUI_PKG = "com.android.systemui";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null) return;

        if (LAUNCHER_PKG.equals(lpparam.packageName)) {
            try {
                LauncherClockTracker.install(lpparam.classLoader);
                XposedBridge.log("ClockFlight: hooked " + LAUNCHER_PKG);
            } catch (Throwable t) {
                XposedBridge.log("ClockFlight: launcher install failed: " + t);
            }
            return;
        }

        if (SYSTEMUI_PKG.equals(lpparam.packageName)) {
            if (lpparam.processName != null && !SYSTEMUI_PKG.equals(lpparam.processName)) {
                return;
            }
            try {
                XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            Application app = (Application) param.thisObject;
                            if (app != null && SYSTEMUI_PKG.equals(app.getPackageName())) {
                                SystemUiClockFlight.install(app);
                            }
                        } catch (Throwable t) {
                            XposedBridge.log("ClockFlight: SystemUI onCreate failed: " + t);
                        }
                    }
                });
                XposedBridge.log("ClockFlight: armed Application.onCreate in " + SYSTEMUI_PKG);
            } catch (Throwable t) {
                XposedBridge.log("ClockFlight: hook Application.onCreate failed: " + t);
            }
        }
    }
}
