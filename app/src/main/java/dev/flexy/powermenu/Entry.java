package dev.flexy.powermenu;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !"com.android.systemui".equals(lpparam.packageName)) {
            return;
        }
        try {
            PowerMenuHook.install(lpparam.classLoader);
            XposedBridge.log("PowerMenu: hooked com.android.systemui");
        } catch (Throwable t) {
            XposedBridge.log("PowerMenu: install failed: " + t);
        }
    }
}
