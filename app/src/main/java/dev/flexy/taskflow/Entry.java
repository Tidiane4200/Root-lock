package dev.flexy.taskflow;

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
            TaskFlowHook.install(lpparam.classLoader);
            XposedBridge.log("TaskFlow: hooked com.sec.android.app.launcher");
        } catch (Throwable t) {
            XposedBridge.log("TaskFlow: install failed: " + t);
        }
    }
}
