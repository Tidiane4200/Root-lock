package dev.flexy.fluidmotion;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String LAUNCHER = "com.sec.android.app.launcher";
    private static final String SYSTEMUI = "com.android.systemui";
    private static volatile boolean launcherInstalled;
    private static volatile boolean systemUiInstalled;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null || lpparam.classLoader == null) {
            return;
        }
        try {
            if (SYSTEMUI.equals(lpparam.packageName)
                    && SYSTEMUI.equals(lpparam.processName)
                    && !systemUiInstalled) {
                systemUiInstalled = true;
                try {
                    AppUnlock.install(lpparam.classLoader);
                } catch (Throwable t) {
                    XLog.e("systemui app-unlock install failed", t);
                }
                try {
                    ShadeFlyIn.install(lpparam.classLoader);
                } catch (Throwable t) {
                    XLog.e("systemui shade install failed", t);
                }
            }
            if (LAUNCHER.equals(lpparam.packageName)
                    && LAUNCHER.equals(lpparam.processName)
                    && !launcherInstalled) {
                launcherInstalled = true;
                try {
                    UnlockFlyIn.install(lpparam.classLoader);
                } catch (Throwable t) {
                    XLog.e("launcher unlock install failed", t);
                }
            }
        } catch (Throwable t) {
            XLog.e("entry handleLoadPackage failed", t);
        }
    }
}
