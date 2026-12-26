package dev.flexy.hapticflow;

import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

public final class HapticUtil {
    private static final long DEBOUNCE_MS = 45L;
    private static volatile long lastPulseMs = 0L;

    public static void pulse(Context ctx, int strength) {
        if (ctx == null) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastPulseMs < DEBOUNCE_MS) return;
        lastPulseMs = now;
        vibrateNow(ctx, strength);
    }

    @SuppressWarnings("deprecation")
    private static void vibrateNow(Context ctx, int strength) {
        try {
            Vibrator vibrator = getVibrator(ctx);
            if (vibrator == null || !vibrator.hasVibrator()) return;

            int s = Math.max(Settings.STRENGTH_LIGHT, Math.min(Settings.STRENGTH_HEAVY, strength));

            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    int effectId;
                    if (s == Settings.STRENGTH_LIGHT) {
                        effectId = VibrationEffect.EFFECT_TICK;
                    } else if (s == Settings.STRENGTH_HEAVY) {
                        effectId = VibrationEffect.EFFECT_HEAVY_CLICK;
                    } else {
                        effectId = VibrationEffect.EFFECT_CLICK;
                    }
                    vibrator.vibrate(VibrationEffect.createPredefined(effectId));
                    return;
                } catch (Throwable ignored) {
                }
            }

            long durationMs = (s == Settings.STRENGTH_LIGHT) ? 8L : (s == Settings.STRENGTH_HEAVY ? 22L : 14L);
            int amp = (s == Settings.STRENGTH_LIGHT) ? 90 : (s == Settings.STRENGTH_HEAVY ? 235 : 165);

            if (Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amp));
            } else {
                vibrator.vibrate(durationMs);
            }
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private static Vibrator getVibrator(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                VibratorManager vm = (VibratorManager) ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    Vibrator v = vm.getDefaultVibrator();
                    if (v != null) return v;
                }
            }
            return (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
