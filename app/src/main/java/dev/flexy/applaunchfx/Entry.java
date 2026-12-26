package dev.flexy.applaunchfx;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !"com.sec.android.app.launcher".equals(lpparam.packageName)) {
            return;
        }
        try {
            AppLaunchHook.install(lpparam.classLoader);
            XposedBridge.log("AppLaunchFX: hooked com.sec.android.app.launcher");
        } catch (Throwable t) {
            XposedBridge.log("AppLaunchFX: install failed: " + t);
        }
    }
}
