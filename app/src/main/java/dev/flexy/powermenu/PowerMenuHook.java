package dev.flexy.powermenu;

import android.app.AndroidAppHelper;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

public final class PowerMenuHook {
    private static final String CLS_PRESENTER =
            "com.samsung.android.globalactions.presentation.SamsungGlobalActionsPresenter";
    private static final String CLS_ACTION_VM =
            "com.samsung.android.globalactions.presentation.viewmodel.ActionViewModel";
    private static final String CLS_ACTION_INFO =
            "com.samsung.android.globalactions.presentation.viewmodel.ActionInfo";
    private static final String CLS_VIEW_TYPE =
            "com.samsung.android.globalactions.presentation.viewmodel.ViewType";

    private static final String ACTION_SOFT_REBOOT = "fluidlock_soft_reboot";
    private static final String ACTION_RESTART_LAUNCHER = "fluidlock_restart_launcher";

    public static void install(final ClassLoader cl) {
        final Class<?> presenterCls = XposedHelpers.findClassIfExists(CLS_PRESENTER, cl);
        final Class<?> actionVmCls = XposedHelpers.findClassIfExists(CLS_ACTION_VM, cl);
        final Class<?> actionInfoCls = XposedHelpers.findClassIfExists(CLS_ACTION_INFO, cl);
        if (presenterCls == null || actionVmCls == null || actionInfoCls == null) {
            XposedBridge.log("PowerMenu: SamsungGlobalActions classes not found");
            return;
        }

        try {
            XposedHelpers.findAndHookMethod(presenterCls, "createDefaultActions", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Context ctx = AndroidAppHelper.currentApplication();
                        Settings cfg = RemoteSettings.get(ctx);
                        if (!cfg.enabled || (!cfg.showSoftReboot && !cfg.showRestartLauncher)) {
                            return;
                        }
                        injectActions(param.thisObject, cl, actionVmCls, actionInfoCls, ctx, cfg);
                    } catch (Throwable t) {
                        XposedBridge.log("PowerMenu: createDefaultActions err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log("PowerMenu: hook createDefaultActions failed: " + t);
        }
    }

    @SuppressWarnings("unchecked")
    private static void injectActions(
            final Object presenter,
            ClassLoader cl,
            Class<?> actionVmCls,
            Class<?> actionInfoCls,
            final Context ctx,
            final Settings cfg) {
        int restartIcon = 0;
        Object restartViewType = null;
        boolean alreadyHasSoftReboot = false;
        boolean alreadyHasLauncher = false;

        try {
            List<Object> actions = (List<Object>) XposedHelpers.getObjectField(presenter, "mActions");
            if (actions != null) {
                for (Object a : actions) {
                    if (a == null) continue;
                    Object info = XposedHelpers.callMethod(a, "getActionInfo");
                    if (info == null) continue;
                    String name = (String) XposedHelpers.callMethod(info, "getName");
                    if ("restart".equals(name)) {
                        restartIcon = (Integer) XposedHelpers.callMethod(info, "getIcon");
                        restartViewType = XposedHelpers.callMethod(info, "getViewType");
                    } else if (ACTION_SOFT_REBOOT.equals(name)
                            || (name != null && name.toLowerCase().contains("soft"))) {
                        alreadyHasSoftReboot = true;
                    } else if (ACTION_RESTART_LAUNCHER.equals(name)) {
                        alreadyHasLauncher = true;
                    }
                    String lbl = null;
                    try {
                        lbl = (String) XposedHelpers.callMethod(info, "getLabel");
                    } catch (Throwable ignored2) {
                    }
                    if (lbl != null) {
                        String low = lbl.toLowerCase();
                        if (low.contains("soft reboot") || low.contains("redémarrage logiciel")) {
                            alreadyHasSoftReboot = true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // Remove overlapping "force_restart_message" text when adding extra grid buttons
        if ((cfg.showSoftReboot && !alreadyHasSoftReboot) || (cfg.showRestartLauncher && !alreadyHasLauncher)) {
            try {
                List<Object> actions = (List<Object>) XposedHelpers.getObjectField(presenter, "mActions");
                if (actions != null) {
                    for (int i = actions.size() - 1; i >= 0; i--) {
                        Object a = actions.get(i);
                        if (a == null) continue;
                        Object info = XposedHelpers.callMethod(a, "getActionInfo");
                        if (info == null) continue;
                        String n = (String) XposedHelpers.callMethod(info, "getName");
                        if ("force_restart_message".equals(n)) {
                            actions.remove(i);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (restartViewType == null) {
            try {
                Class<?> vtCls = XposedHelpers.findClassIfExists(CLS_VIEW_TYPE, cl);
                if (vtCls != null) {
                    restartViewType = Enum.valueOf((Class<Enum>) vtCls, "CENTER_ICON_2P_VIEW");
                }
            } catch (Throwable ignored) {
            }
        }

        if (cfg.showSoftReboot && !alreadyHasSoftReboot) {
            Object vm = buildActionProxy(
                    cl, actionVmCls, actionInfoCls, presenter, ctx,
                    ACTION_SOFT_REBOOT,
                    "Soft Reboot",
                    "Redémarrer l'interface (garde le temp-root)",
                    restartIcon,
                    restartViewType,
                    cfg.requireConfirm,
                    SoftRebootReceiver.CMD_SOFT_REBOOT);
            XposedHelpers.callMethod(presenter, "addAction", vm);
        }

        if (cfg.showRestartLauncher && !alreadyHasLauncher) {
            Object vm = buildActionProxy(
                    cl, actionVmCls, actionInfoCls, presenter, ctx,
                    ACTION_RESTART_LAUNCHER,
                    "One UI Home",
                    "Relancer l'écran d'accueil",
                    restartIcon,
                    restartViewType,
                    false,
                    SoftRebootReceiver.CMD_RESTART_LAUNCHER);
            XposedHelpers.callMethod(presenter, "addAction", vm);
        }
    }

    private static Object buildActionProxy(
            ClassLoader cl,
            Class<?> actionVmCls,
            Class<?> actionInfoCls,
            final Object presenter,
            final Context ctx,
            String name,
            String label,
            String desc,
            int iconRes,
            Object viewType,
            final boolean requireConfirm,
            final String cmd) {
        final Object[] infoHolder = new Object[1];
        try {
            Object info = XposedHelpers.newInstance(actionInfoCls);
            XposedHelpers.callMethod(info, "setName", name);
            XposedHelpers.callMethod(info, "setLabel", label);
            XposedHelpers.callMethod(info, "setDescription", desc);
            if (iconRes != 0) {
                XposedHelpers.callMethod(info, "setIcon", iconRes);
            }
            if (viewType != null) {
                XposedHelpers.callMethod(info, "setViewType", viewType);
            }
            infoHolder[0] = info;
        } catch (Throwable t) {
            XposedBridge.log("PowerMenu: ActionInfo build err: " + t);
        }

        final Object[] selfRef = new Object[1];
        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String m = method.getName();
                if ("getActionInfo".equals(m)) {
                    return infoHolder[0];
                }
                if ("setActionInfo".equals(m) && args != null && args.length == 1) {
                    infoHolder[0] = args[0];
                    return null;
                }
                if ("onPress".equals(m)) {
                    handlePress(presenter, selfRef[0], ctx, requireConfirm, cmd);
                    return null;
                }
                if ("showBeforeProvisioning".equals(m) || "isAvailableShow".equals(m)) {
                    return Boolean.TRUE;
                }
                if ("equals".equals(m)) {
                    return args != null && args.length == 1 && proxy == args[0];
                }
                if ("hashCode".equals(m)) {
                    return System.identityHashCode(proxy);
                }
                if ("toString".equals(m)) {
                    return "FluidLockPowerAction(" + cmd + ")";
                }
                Class<?> rt = method.getReturnType();
                if (rt == boolean.class) return Boolean.FALSE;
                if (rt == int.class) return 0;
                if (rt == long.class) return 0L;
                if (rt == float.class) return 0f;
                return null;
            }
        };

        Object proxy = Proxy.newProxyInstance(cl, new Class<?>[]{actionVmCls}, handler);
        selfRef[0] = proxy;
        return proxy;
    }

    private static void handlePress(
            Object presenter, Object actionVm, Context ctx, boolean requireConfirm, String cmd) {
        try {
            if (requireConfirm) {
                boolean confirming = false;
                try {
                    confirming = (Boolean) XposedHelpers.callMethod(presenter, "isActionConfirming");
                } catch (Throwable ignored) {
                }
                if (!confirming) {
                    XposedHelpers.callMethod(presenter, "confirmAction", actionVm);
                    return;
                }
            }
            try {
                XposedHelpers.callMethod(presenter, "onDismiss");
            } catch (Throwable ignored) {
            }
            triggerCommand(ctx, cmd);
        } catch (Throwable t) {
            XposedBridge.log("PowerMenu: handlePress err: " + t);
        }
    }

    private static void triggerCommand(final Context ctx, final String cmd) {
        // 1. Send explicit broadcast to Fluid Lock (uses Fluid Lock's own KernelSU Next root grant!)
        if (ctx != null) {
            try {
                Intent i = new Intent(SoftRebootReceiver.ACTION);
                i.setComponent(new ComponentName("dev.flexy.fluidlock", "dev.flexy.powermenu.SoftRebootReceiver"));
                i.putExtra(SoftRebootReceiver.EXTRA_CMD, cmd);
                i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND);
                ctx.sendBroadcast(i);
            } catch (Throwable t) {
                XposedBridge.log("PowerMenu: broadcast to FluidLock failed: " + t);
            }
        }
        // 2. Fallback direct su in case SystemUI itself has root
        new Thread(() -> {
            try {
                Thread.sleep(250);
                if (SoftRebootReceiver.CMD_SOFT_REBOOT.equals(cmd)) {
                    Runtime.getRuntime().exec(new String[]{"su", "-c", "setprop ctl.restart zygote"});
                } else if (SoftRebootReceiver.CMD_RESTART_LAUNCHER.equals(cmd)) {
                    Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.sec.android.app.launcher"});
                }
            } catch (Throwable ignored) {
            }
        }).start();
    }
}
