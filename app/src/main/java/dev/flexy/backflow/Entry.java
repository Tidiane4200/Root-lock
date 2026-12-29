package dev.flexy.backflow;

import android.app.Application;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class Entry implements IXposedHookLoadPackage {
    private static final String SYSTEMUI = "com.android.systemui";
    private static volatile boolean hooked = false;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !SYSTEMUI.equals(lpparam.packageName)) return;
        if (lpparam.processName != null && !SYSTEMUI.equals(lpparam.processName)) return;

        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Application app = (Application) param.thisObject;
                        if (app == null || !SYSTEMUI.equals(app.getPackageName())) return;
                        RemoteSettings.get(app);
                        if (hooked) return;
                        synchronized (Entry.class) {
                            if (hooked) return;
                            hooked = true;
                            BackFlowHook.install(app.getClassLoader());
                            XposedBridge.log("BackFlow: hooked com.android.systemui");
                        }
                    } catch (Throwable t) {
                        XposedBridge.log("BackFlow: onCreate err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("BackFlow: hook Application.onCreate failed: " + t);
        }
    }
}
