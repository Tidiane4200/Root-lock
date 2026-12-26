package dev.flexy.powermenu;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class SoftRebootReceiver extends BroadcastReceiver {
    public static final String ACTION = "dev.flexy.fluidlock.ACTION_POWER_CMD";
    public static final String EXTRA_CMD = "cmd";
    public static final String CMD_SOFT_REBOOT = "soft_reboot";
    public static final String CMD_RESTART_LAUNCHER = "restart_launcher";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        final String cmd = intent.getStringExtra(EXTRA_CMD);
        if (cmd == null) return;

        new Thread(() -> {
            try {
                if (CMD_SOFT_REBOOT.equals(cmd)) {
                    Runtime.getRuntime().exec(new String[]{
                            "su", "-c", "setprop ctl.restart zygote || killall zygote"
                    }).waitFor();
                } else if (CMD_RESTART_LAUNCHER.equals(cmd)) {
                    Runtime.getRuntime().exec(new String[]{
                            "su", "-c", "am force-stop com.sec.android.app.launcher"
                    }).waitFor();
                }
            } catch (Throwable ignored) {
            }
        }).start();
    }
}
