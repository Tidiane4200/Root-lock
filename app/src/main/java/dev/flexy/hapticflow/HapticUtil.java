package dev.flexy.hapticflow;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.SystemClock;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

public final class HapticUtil {
    private static final long DEBOUNCE_MS = 35L;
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

            if (Build.VERSION.SDK_INT >= 26) {
                VibrationEffect effect;
                if (s == Settings.STRENGTH_LIGHT) {
                    effect = VibrationEffect.createOneShot(14L, 130);
                } else if (s == Settings.STRENGTH_HEAVY) {
                    effect = VibrationEffect.createWaveform(
                            new long[]{0L, 22L, 10L, 10L},
                            new int[]{0, 255, 0, 150},
                            -1
                    );
                } else {
                    effect = VibrationEffect.createWaveform(
                            new long[]{0L, 16L, 12L, 8L},
                            new int[]{0, 215, 0, 115},
                            -1
                    );
                }

                if (Build.VERSION.SDK_INT >= 33) {
                    try {
                        VibrationAttributes attrs = new VibrationAttributes.Builder()
                                .setUsage(VibrationAttributes.USAGE_TOUCH)
                                .build();
                        vibrator.vibrate(effect, attrs);
                        return;
                    } catch (Throwable ignored) {
                    }
                }

                try {
                    AudioAttributes audioAttrs = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();
                    vibrator.vibrate(effect, audioAttrs);
                    return;
                } catch (Throwable ignored) {
                }

                vibrator.vibrate(effect);
                return;
            }

            long durationMs = (s == Settings.STRENGTH_LIGHT) ? 14L : (s == Settings.STRENGTH_HEAVY ? 26L : 18L);
            vibrator.vibrate(durationMs);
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
