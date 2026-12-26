package dev.flexy.soundfx;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SoundSynth {
    public static final int EVENT_LOCK = 0;
    public static final int EVENT_UNLOCK = 1;
    public static final int EVENT_CHARGE = 2;
    public static final int EVENT_SCREENSHOT = 3;

    private static final int SAMPLE_RATE = 44100;
    private static final double TWO_PI = 2.0 * Math.PI;
    private static final long DEBOUNCE_MS = 350L;

    private static final long[] LAST_PLAY_MS = new long[4];

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "SoundFX-Synth");
        t.setDaemon(true);
        return t;
    });

    private SoundSynth() {
    }

    public static void play(Context ctx, int pack, int event, int volumePercent, boolean respectSilent) {
        if (event < 0 || event > 3) return;
        final int safePack = Math.max(0, Math.min(Settings.PACK_NAMES.length - 1, pack));
        final int safeVol = Math.max(10, Math.min(100, volumePercent));

        if (respectSilent && ctx != null) {
            try {
                AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                    return;
                }
            } catch (Throwable ignored) {
            }
        }

        long now = SystemClock.uptimeMillis();
        synchronized (LAST_PLAY_MS) {
            if (now - LAST_PLAY_MS[event] < DEBOUNCE_MS) {
                return;
            }
            LAST_PLAY_MS[event] = now;
        }

        EXEC.execute(() -> {
            try {
                double[] wave = synthesize(safePack, event);
                short[] pcm = renderPcm(wave, safeVol);
                playPcm(pcm);
            } catch (Throwable ignored) {
            }
        });
    }

    private static void playPcm(short[] pcm) {
        if (pcm == null || pcm.length == 0) return;
        int minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minBytes < 2048) minBytes = 2048;

        int minSamples = (minBytes + 1) / 2;
        short[] playBuf = pcm;
        if (pcm.length < minSamples) {
            playBuf = new short[minSamples];
            System.arraycopy(pcm, 0, playBuf, 0, pcm.length);
        }

        int bufferBytes = playBuf.length * 2;
        AudioTrack track = null;
        try {
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            AudioFormat format = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();

            if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                return;
            }

            track.write(playBuf, 0, playBuf.length);
            track.play();

            long durationMs = (pcm.length * 1000L) / SAMPLE_RATE;
            Thread.sleep(durationMs + 70L);
        } catch (Throwable ignored) {
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (Throwable ignored) {
                }
                try {
                    track.release();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static short[] renderPcm(double[] buf, int volumePercent) {
        int n = buf.length;
        // Edge de-click fade (2 ms in, 6 ms out)
        int fadeIn = Math.min(n / 4, (int) (SAMPLE_RATE * 0.002));
        int fadeOut = Math.min(n / 3, (int) (SAMPLE_RATE * 0.006));
        for (int i = 0; i < fadeIn; i++) {
            double g = 0.5 - 0.5 * Math.cos(Math.PI * i / fadeIn);
            buf[i] *= g;
        }
        for (int i = 0; i < fadeOut; i++) {
            int idx = n - 1 - i;
            double g = 0.5 - 0.5 * Math.cos(Math.PI * i / fadeOut);
            buf[idx] *= g;
        }

        // Perceptual volume curve + soft clip via tanh
        double vol = Math.pow(volumePercent / 100.0, 1.45);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double s = Math.tanh(buf[i] * 1.15) * vol;
            int val = (int) Math.round(s * 30500.0);
            if (val > Short.MAX_VALUE) val = Short.MAX_VALUE;
            else if (val < Short.MIN_VALUE) val = Short.MIN_VALUE;
            out[i] = (short) val;
        }
        return out;
    }

    private static double[] synthesize(int pack, int event) {
        switch (pack) {
            case Settings.PACK_IOS:
                return synthIos(event);
            case Settings.PACK_NOTHING:
                return synthNothing(event);
            case Settings.PACK_PIXEL:
                return synthPixel(event);
            case Settings.PACK_CYBER:
                return synthCyber(event);
            case Settings.PACK_ZEN:
                return synthZen(event);
            default:
                return synthIos(event);
        }
    }

    // ==================== PACK 0: APPLE iOS ====================
    private static double[] synthIos(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Crisp warm glass lock click
                double[] b = allocMs(85);
                addTone(b, 0, 55, 1480, 0.52, 0.001, 0.012);
                addTone(b, 0, 40, 2960, 0.24, 0.001, 0.008);
                addTone(b, 2, 60, 640, 0.36, 0.001, 0.015);
                addFilteredNoise(b, 0, 14, 0.32, 0.35, 0.003, 101L);
                return b;
            }
            case EVENT_UNLOCK: {
                // Soft upward harmonic chord (C5 -> E5 -> G5)
                double[] b = allocMs(270);
                addBellTone(b, 0, 210, 523.25, 0.34, 0.006, 0.085);
                addBellTone(b, 28, 220, 659.25, 0.34, 0.006, 0.095);
                addBellTone(b, 56, 210, 783.99, 0.38, 0.006, 0.105);
                return b;
            }
            case EVENT_CHARGE: {
                // Classic warm 2-note charge chime (F5+C5 -> A5+F5)
                double[] b = allocMs(500);
                addWarmPiano(b, 0, 260, 523.25, 0.28, 0.005, 0.11);
                addWarmPiano(b, 0, 260, 698.46, 0.42, 0.005, 0.12);
                addWarmPiano(b, 118, 370, 698.46, 0.30, 0.005, 0.17);
                addWarmPiano(b, 118, 370, 880.00, 0.48, 0.005, 0.19);
                return b;
            }
            default: {
                // Crisp mechanical camera shutter (2-stage blade click)
                double[] b = allocMs(135);
                addFilteredNoise(b, 0, 22, 0.55, 0.55, 0.006, 202L);
                addSweep(b, 0, 20, 2100, 820, 0.36, 0.001, 0.007);
                addFilteredNoise(b, 48, 34, 0.48, 0.42, 0.009, 303L);
                addSweep(b, 48, 28, 1450, 520, 0.32, 0.001, 0.009);
                return b;
            }
        }
    }

    // ==================== PACK 1: NOTHING OS ====================
    private static double[] synthNothing(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Minimalist percussive dot-matrix click
                double[] b = allocMs(65);
                addSweep(b, 0, 24, 1650, 410, 0.58, 0.0008, 0.007);
                addFilteredNoise(b, 0, 8, 0.28, 0.72, 0.002, 404L);
                return b;
            }
            case EVENT_UNLOCK: {
                // Dry micro-synth 2-step blip
                double[] b = allocMs(175);
                addSoftSquare(b, 0, 48, 880.0, 0.36, 0.002, 0.018);
                addSoftSquare(b, 50, 85, 1318.5, 0.42, 0.002, 0.032);
                return b;
            }
            case EVENT_CHARGE: {
                // Resonant retro charge ping (3-step dot-matrix arpeggio)
                double[] b = allocMs(400);
                addFmTone(b, 0, 110, 659.25, 2.5, 1.4, 0.32, 0.002, 0.038);
                addFmTone(b, 58, 130, 987.77, 2.5, 1.2, 0.36, 0.002, 0.048);
                addFmTone(b, 116, 260, 1318.5, 2.5, 1.0, 0.44, 0.002, 0.110);
                return b;
            }
            default: {
                // Digital shutter
                double[] b = allocMs(115);
                addSweep(b, 0, 16, 2600, 1500, 0.42, 0.0008, 0.005);
                addFilteredNoise(b, 0, 12, 0.38, 0.78, 0.004, 505L);
                addSweep(b, 42, 22, 1950, 980, 0.38, 0.0008, 0.007);
                addFilteredNoise(b, 42, 16, 0.28, 0.70, 0.005, 606L);
                return b;
            }
        }
    }

    // ==================== PACK 2: GOOGLE PIXEL ====================
    private static double[] synthPixel(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Warm marimba/wood pluck
                double[] b = allocMs(105);
                addMarimba(b, 0, 95, 440.0, 0.56, 0.002, 0.024);
                addTone(b, 0, 30, 220.0, 0.25, 0.001, 0.010);
                return b;
            }
            case EVENT_UNLOCK: {
                // Airy 2-tone marimba rise (D5 -> A5)
                double[] b = allocMs(255);
                addMarimba(b, 0, 140, 587.33, 0.42, 0.003, 0.045);
                addMarimba(b, 65, 180, 880.00, 0.48, 0.003, 0.068);
                return b;
            }
            case EVENT_CHARGE: {
                // Soft harmonic charge bloom (G4 -> B4 -> D5 -> G5)
                double[] b = allocMs(520);
                addWarmPiano(b, 0, 320, 392.00, 0.28, 0.010, 0.14);
                addWarmPiano(b, 55, 340, 493.88, 0.30, 0.010, 0.15);
                addWarmPiano(b, 110, 360, 587.33, 0.34, 0.010, 0.16);
                addBellTone(b, 165, 345, 783.99, 0.38, 0.012, 0.17);
                return b;
            }
            default: {
                // Gentle tap shutter
                double[] b = allocMs(110);
                addMarimba(b, 0, 45, 740.0, 0.42, 0.001, 0.012);
                addFilteredNoise(b, 0, 14, 0.22, 0.32, 0.004, 707L);
                addMarimba(b, 38, 55, 587.33, 0.34, 0.001, 0.016);
                return b;
            }
        }
    }

    // ==================== PACK 3: CYBER SCI-FI ====================
    private static double[] synthCyber(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Crystalline FM chime
                double[] b = allocMs(140);
                addFmTone(b, 0, 130, 1174.66, 2.75, 2.2, 0.48, 0.002, 0.036);
                addSweep(b, 0, 55, 1800, 900, 0.18, 0.002, 0.020);
                return b;
            }
            case EVENT_UNLOCK: {
                // Shimmering harmonic sweep
                double[] b = allocMs(310);
                addSweep(b, 0, 190, 440.0, 1318.5, 0.32, 0.008, 0.090);
                addFmTone(b, 40, 250, 1318.5, 2.0, 1.5, 0.34, 0.008, 0.110);
                addTone(b, 75, 225, 1760.0, 0.24, 0.010, 0.105);
                return b;
            }
            case EVENT_CHARGE: {
                // Plasma power-up arpeggio (C5 -> G5 -> B5 -> E6 + rising sub hum)
                double[] b = allocMs(540);
                addSweep(b, 0, 340, 130.81, 261.63, 0.24, 0.020, 0.180);
                addFmTone(b, 0, 150, 523.25, 2.0, 1.8, 0.30, 0.004, 0.055);
                addFmTone(b, 58, 170, 783.99, 2.0, 1.6, 0.34, 0.004, 0.065);
                addFmTone(b, 116, 210, 987.77, 2.0, 1.4, 0.36, 0.004, 0.085);
                addFmTone(b, 174, 350, 1318.5, 2.5, 1.2, 0.42, 0.005, 0.155);
                return b;
            }
            default: {
                // Laser pulse shutter
                double[] b = allocMs(145);
                addSweep(b, 0, 50, 3200.0, 620.0, 0.44, 0.001, 0.016);
                addFilteredNoise(b, 0, 12, 0.24, 0.80, 0.003, 808L);
                addFmTone(b, 48, 90, 1864.66, 2.5, 1.6, 0.36, 0.002, 0.028);
                return b;
            }
        }
    }

    // ==================== PACK 4: ZEN BOIS & VERRE ====================
    private static double[] synthZen(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Organic wooden kalimba tap (G4)
                double[] b = allocMs(135);
                addKalimba(b, 0, 125, 392.00, 0.50, 0.003, 0.036);
                return b;
            }
            case EVENT_UNLOCK: {
                // Kalimba + delicate glass bell (G4 + D5 -> A5)
                double[] b = allocMs(340);
                addKalimba(b, 0, 210, 392.00, 0.34, 0.005, 0.085);
                addKalimba(b, 20, 220, 587.33, 0.36, 0.005, 0.095);
                addGlassBell(b, 85, 245, 880.00, 0.32, 0.008, 0.125);
                return b;
            }
            case EVENT_CHARGE: {
                // Serene kalimba + singing glass bell bloom (C5 -> D5 -> G5)
                double[] b = allocMs(580);
                addKalimba(b, 0, 360, 523.25, 0.32, 0.008, 0.16);
                addKalimba(b, 85, 380, 587.33, 0.32, 0.008, 0.17);
                addGlassBell(b, 170, 400, 783.99, 0.34, 0.014, 0.21);
                addTone(b, 170, 400, 787.50, 0.14, 0.020, 0.21); // gentle singing bowl shimmer
                return b;
            }
            default: {
                // Whisper-soft bamboo click + glass tick
                double[] b = allocMs(125);
                addTone(b, 0, 38, 640.0, 0.36, 0.001, 0.011);
                addTone(b, 0, 25, 1280.0, 0.20, 0.001, 0.007);
                addFilteredNoise(b, 0, 10, 0.16, 0.25, 0.003, 909L);
                addGlassBell(b, 46, 72, 1396.91, 0.26, 0.002, 0.022);
                return b;
            }
        }
    }

    // ==================== SYNTHESIS PRIMITIVES ====================

    private static double[] allocMs(int ms) {
        return new double[(int) ((SAMPLE_RATE * (long) ms) / 1000L)];
    }

    private static void addTone(double[] buf, int startMs, int durMs, double freq,
                                double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double env = expEnv(t, attackSec, decaySec);
            buf[i] += Math.sin(TWO_PI * freq * t) * amp * env;
        }
    }

    private static void addBellTone(double[] buf, int startMs, int durMs, double freq,
                                    double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double e1 = expEnv(t, attackSec, decaySec);
            double e2 = expEnv(t, attackSec, decaySec * 0.45);
            double s = Math.sin(TWO_PI * freq * t) * e1
                    + 0.22 * Math.sin(TWO_PI * (freq * 2.0) * t) * e2
                    + 0.08 * Math.sin(TWO_PI * (freq * 3.0) * t) * e2;
            buf[i] += s * amp;
        }
    }

    private static void addWarmPiano(double[] buf, int startMs, int durMs, double freq,
                                     double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double e1 = expEnv(t, attackSec, decaySec);
            double e2 = expEnv(t, attackSec, decaySec * 0.55);
            double e3 = expEnv(t, attackSec, decaySec * 0.25);
            double s = Math.sin(TWO_PI * freq * t) * e1
                    + 0.30 * Math.sin(TWO_PI * (freq * 2.0) * t) * e2
                    + 0.10 * Math.sin(TWO_PI * (freq * 3.0) * t) * e3;
            buf[i] += s * amp;
        }
    }

    private static void addMarimba(double[] buf, int startMs, int durMs, double freq,
                                   double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double e1 = expEnv(t, attackSec, decaySec);
            double e4 = expEnv(t, attackSec * 0.5, decaySec * 0.22);
            double s = Math.sin(TWO_PI * freq * t) * e1
                    + 0.26 * Math.sin(TWO_PI * (freq * 3.98) * t) * e4;
            buf[i] += s * amp;
        }
    }

    private static void addKalimba(double[] buf, int startMs, int durMs, double freq,
                                   double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double e1 = expEnv(t, attackSec, decaySec);
            double e2 = expEnv(t, attackSec, decaySec * 0.30);
            double s = Math.sin(TWO_PI * freq * t) * e1
                    + 0.20 * Math.sin(TWO_PI * (freq * 2.76) * t) * e2;
            buf[i] += s * amp;
        }
    }

    private static void addGlassBell(double[] buf, int startMs, int durMs, double freq,
                                     double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double e1 = expEnv(t, attackSec, decaySec);
            double e2 = expEnv(t, attackSec, decaySec * 0.50);
            double s = Math.sin(TWO_PI * freq * t) * e1
                    + 0.16 * Math.sin(TWO_PI * (freq * 2.41) * t) * e2;
            buf[i] += s * amp;
        }
    }

    private static void addSoftSquare(double[] buf, int startMs, int durMs, double freq,
                                      double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double env = expEnv(t, attackSec, decaySec);
            // Band-limited warm square (odd harmonics 1, 3, 5)
            double s = Math.sin(TWO_PI * freq * t)
                    + 0.28 * Math.sin(TWO_PI * freq * 3.0 * t)
                    + 0.10 * Math.sin(TWO_PI * freq * 5.0 * t);
            buf[i] += s * 0.85 * amp * env;
        }
    }

    private static void addFmTone(double[] buf, int startMs, int durMs, double carrierFreq,
                                  double modRatio, double modIndex, double amp,
                                  double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        double modFreq = carrierFreq * modRatio;
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double env = expEnv(t, attackSec, decaySec);
            double idx = modIndex * Math.exp(-t / Math.max(0.005, decaySec * 0.55));
            double s = Math.sin(TWO_PI * carrierFreq * t + idx * Math.sin(TWO_PI * modFreq * t));
            buf[i] += s * amp * env;
        }
    }

    private static void addSweep(double[] buf, int startMs, int durMs, double fStart, double fEnd,
                                 double amp, double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        double durSec = Math.max(0.001, durMs / 1000.0);
        double phase = 0.0;
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double u = Math.min(1.0, t / durSec);
            double freq = fStart * Math.pow(fEnd / fStart, u);
            phase += TWO_PI * freq / SAMPLE_RATE;
            double env = expEnv(t, attackSec, decaySec);
            buf[i] += Math.sin(phase) * amp * env;
        }
    }

    private static void addFilteredNoise(double[] buf, int startMs, int durMs, double amp,
                                         double brightness, double decaySec, long seed) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        long state = seed ^ 0x5DEECE66DL;
        double lp = 0.0;
        double prev = 0.0;
        double alpha = Math.max(0.08, Math.min(0.95, brightness));
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            state = state * 6364136223846793005L + 1442695040888963407L;
            double white = ((state >> 33) / (double) Integer.MAX_VALUE) * 2.0 - 1.0;
            lp = lp + alpha * (white - lp);
            double hp = lp - 0.72 * prev;
            prev = lp;
            double env = expEnv(t, 0.0007, decaySec);
            buf[i] += hp * amp * env;
        }
    }

    private static double expEnv(double t, double attackSec, double decaySec) {
        double att = attackSec <= 0.0 ? 1.0 : Math.min(1.0, t / attackSec);
        return att * Math.exp(-t / Math.max(0.001, decaySec));
    }
}
