package dev.flexy.folderflow;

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
            FolderFlowHook.install(lpparam.classLoader);
            XposedBridge.log("FolderFlow: hooked com.sec.android.app.launcher");
        } catch (Throwable t) {
            XposedBridge.log("FolderFlow: install failed: " + t);
        }
    }
}
