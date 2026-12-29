package dev.flexy.soundfx;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Process;
import android.os.SystemClock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class SoundSynth {
    public static final int EVENT_LOCK = 0;
    public static final int EVENT_UNLOCK = 1;
    public static final int EVENT_CHARGE = 2;
    public static final int EVENT_SCREENSHOT = 3;

    private static final int SAMPLE_RATE = 44100;
    private static final double TWO_PI = 2.0 * Math.PI;
    private static final double HALF_PI = 0.5 * Math.PI;
    private static final long DEBOUNCE_MS = 320L;

    private static final long[] LAST_PLAY_MS = new long[4];

    // Lightweight bounded PCM cache: 5 packs x 4 events (avoids re-synthesis latency)
    private static final short[][][] PCM_CACHE = new short[Settings.PACK_NAMES.length][4][];
    private static final int[][] VOL_CACHE = new int[Settings.PACK_NAMES.length][4];

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(() -> {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
            } catch (Throwable ignored) {
            }
            r.run();
        }, "SoundFX-Synth");
        t.setDaemon(true);
        return t;
    });

    private static final ScheduledExecutorService RELEASE_EXEC = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "SoundFX-Release");
        t.setDaemon(true);
        return t;
    });

    private SoundSynth() {
    }

    public static void play(Context ctx, int pack, int event, int volumePercent, boolean respectSilent) {
        if (event < 0 || event > 3) return;
        final int safePack = Math.max(0, Math.min(Settings.PACK_NAMES.length - 1, pack));
        final int safeVol = Math.max(10, Math.min(100, volumePercent));

        long now = SystemClock.uptimeMillis();
        synchronized (LAST_PLAY_MS) {
            if (now - LAST_PLAY_MS[event] < DEBOUNCE_MS) {
                return;
            }
            LAST_PLAY_MS[event] = now;
        }

        final Context appCtx = (ctx != null && ctx.getApplicationContext() != null)
                ? ctx.getApplicationContext() : ctx;

        EXEC.execute(() -> {
            try {
                if (respectSilent && appCtx != null) {
                    try {
                        AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
                        if (am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                            return;
                        }
                    } catch (Throwable ignored) {
                    }
                }

                short[] pcm = getOrRenderPcm(safePack, event, safeVol);
                playPcmAsync(pcm);
            } catch (Throwable ignored) {
            }
        });
    }

    private static short[] getOrRenderPcm(int pack, int event, int volumePercent) {
        synchronized (PCM_CACHE) {
            short[] cached = PCM_CACHE[pack][event];
            if (cached != null && VOL_CACHE[pack][event] == volumePercent) {
                return cached;
            }
        }
        double[] wave = synthesize(pack, event);
        short[] pcm = renderPcm(wave, volumePercent);
        synchronized (PCM_CACHE) {
            PCM_CACHE[pack][event] = pcm;
            VOL_CACHE[pack][event] = volumePercent;
        }
        return pcm;
    }

    private static void playPcmAsync(short[] pcm) {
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
                    .setUsage(AudioAttributes.USAGE_MEDIA)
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
                releaseQuietly(track);
                return;
            }

            track.write(playBuf, 0, playBuf.length);
            track.play();

            final AudioTrack toRelease = track;
            long durationMs = (pcm.length * 1000L) / SAMPLE_RATE;
            RELEASE_EXEC.schedule(() -> releaseQuietly(toRelease), durationMs + 85L, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            releaseQuietly(track);
        }
    }

    private static void releaseQuietly(AudioTrack track) {
        if (track == null) return;
        try {
            track.stop();
        } catch (Throwable ignored) {
        }
        try {
            track.release();
        } catch (Throwable ignored) {
        }
    }

    private static short[] renderPcm(double[] buf, int volumePercent) {
        int n = buf.length;
        // Gentle DC blocker (1-pole high-pass ~18 Hz) to eliminate any sub-sonic offset pop
        double prevIn = 0.0;
        double prevOut = 0.0;
        double rDc = 0.9974;
        for (int i = 0; i < n; i++) {
            double x = buf[i];
            double y = x - prevIn + rDc * prevOut;
            prevIn = x;
            prevOut = y;
            buf[i] = y;
        }

        // Cosine-squared edge de-click fade (2.5 ms in, 12 ms out)
        int fadeIn = Math.min(n / 4, (int) (SAMPLE_RATE * 0.0025));
        int fadeOut = Math.min(n / 3, (int) (SAMPLE_RATE * 0.012));
        for (int i = 0; i < fadeIn; i++) {
            double s = Math.sin(HALF_PI * i / fadeIn);
            buf[i] *= s * s;
        }
        for (int i = 0; i < fadeOut; i++) {
            int idx = n - 1 - i;
            double s = Math.sin(HALF_PI * i / fadeOut);
            buf[idx] *= s * s;
        }

        // Clean audible gain with 0.85 headroom and gentle tanh soft limiter
        double peak = 0.0;
        for (int i = 0; i < n; i++) {
            double a = Math.abs(buf[i]);
            if (a > peak) peak = a;
        }
        double normGain = (peak > 0.001) ? Math.min(2.2, 0.92 / peak) : 1.0;
        double vol = (volumePercent / 100.0) * 0.85;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double s = Math.tanh(buf[i] * normGain * 1.15) * vol;
            int val = (int) Math.round(s * 32767.0);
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

    // =========================================================================
    // PACK 0: APPLE iOS — Sculpted studio glass, warm Rhodes body & precision SLR shutter
    // =========================================================================
    private static double[] synthIos(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Warm studio glass-and-chassis lock click (tactile, refined, zero harshness)
                double[] b = allocMs(110);
                // Warm damped low-end body thump
                addBodyResonance(b, 0, 52, 540.0, 290.0, 0.34, 0.0012, 0.014);
                // 5-partial damped crystal glass modal click
                addModalResonator(b, 0, 82, 1460.0,
                        new double[] { 1.0, 1.98, 2.86, 4.12, 5.48 },
                        new double[] { 0.44, 0.24, 0.14, 0.07, 0.03 },
                        new double[] { 0.016, 0.011, 0.007, 0.005, 0.003 },
                        0.0010, 0.0015);
                // Delicate air/felt transient kiss
                addBandpassTransient(b, 0, 16, 3200.0, 2.2, 0.24, 0.0008, 0.004, 101L);
                applyMicroRoom(b, 0.10);
                return b;
            }
            case EVENT_UNLOCK: {
                // Silky upward studio glass-harp triad (C5 -> E5 -> G5 + airy octave shimmer)
                double[] b = allocMs(360);
                double[] ratios = new double[] { 1.0, 2.002, 3.008, 4.02, 5.85 };
                double[] amps   = new double[] { 0.34, 0.15, 0.075, 0.035, 0.018 };
                double[] decs   = new double[] { 0.115, 0.070, 0.042, 0.025, 0.014 };
                addModalResonator(b, 0, 260, 523.25, ratios, amps, decs, 0.006, 0.0025);
                addModalResonator(b, 30, 270, 659.25, ratios, amps, decs, 0.006, 0.0025);
                addModalResonator(b, 62, 285, 783.99, ratios, amps, decs, 0.007, 0.0030);
                // Warm sub-body + breathy air shimmer
                addBodyResonance(b, 0, 160, 261.63, 261.63, 0.14, 0.010, 0.075);
                addBandpassTransient(b, 0, 45, 4200.0, 1.8, 0.07, 0.008, 0.016, 111L);
                applyMicroRoom(b, 0.18);
                return b;
            }
            case EVENT_CHARGE: {
                // Iconic warm Rhodes / acoustic bell 2-stage bloom (F5+C5 -> A5+F5+C6)
                double[] b = allocMs(620);
                double[] ratios = new double[] { 1.0, 2.001, 3.004, 4.015, 5.03, 0.50 };
                double[] amps1  = new double[] { 0.34, 0.16, 0.07, 0.035, 0.016, 0.09 };
                double[] decs1  = new double[] { 0.14, 0.085, 0.048, 0.028, 0.016, 0.11 };
                double[] amps2  = new double[] { 0.38, 0.18, 0.085, 0.042, 0.020, 0.10 };
                double[] decs2  = new double[] { 0.22, 0.135, 0.075, 0.042, 0.024, 0.16 };

                addModalResonator(b, 0, 310, 523.25, ratios, amps1, decs1, 0.005, 0.0020);
                addModalResonator(b, 4, 320, 698.46, ratios, amps1, decs1, 0.005, 0.0022);
                addBandpassTransient(b, 0, 22, 2400.0, 1.6, 0.10, 0.002, 0.007, 121L);

                addModalResonator(b, 120, 470, 698.46, ratios, amps2, decs2, 0.006, 0.0022);
                addModalResonator(b, 124, 480, 880.00, ratios, amps2, decs2, 0.006, 0.0028);
                // Delicate crystalline harmonic tail
                addHarmonicTail(b, 130, 460, 1396.91, 0.065, 0.022, 0.19);
                addBandpassTransient(b, 120, 26, 2800.0, 1.8, 0.11, 0.002, 0.008, 122L);
                applyMicroRoom(b, 0.22);
                return b;
            }
            default: {
                // Studio dual-curtain mechanical SLR camera shutter
                double[] b = allocMs(160);
                // First curtain release: metallic leaf + damped mirror body
                addBandpassTransient(b, 0, 24, 3600.0, 1.5, 0.44, 0.0007, 0.006, 202L);
                addBandpassTransient(b, 2, 18, 1450.0, 2.4, 0.28, 0.0008, 0.005, 203L);
                addBodyResonance(b, 0, 28, 920.0, 320.0, 0.30, 0.0009, 0.007);
                addModalResonator(b, 0, 34, 2150.0,
                        new double[] { 1.0, 1.63, 2.41, 3.35 },
                        new double[] { 0.16, 0.10, 0.07, 0.04 },
                        new double[] { 0.007, 0.005, 0.004, 0.003 },
                        0.0006, 0.0);
                // Second curtain close (48ms later): softer, deeper settle
                addBandpassTransient(b, 48, 36, 2700.0, 1.4, 0.38, 0.0008, 0.009, 303L);
                addBodyResonance(b, 48, 42, 680.0, 210.0, 0.28, 0.0010, 0.011);
                addModalResonator(b, 48, 46, 1520.0,
                        new double[] { 1.0, 1.72, 2.58, 3.74 },
                        new double[] { 0.14, 0.08, 0.05, 0.03 },
                        new double[] { 0.009, 0.006, 0.004, 0.003 },
                        0.0007, 0.0);
                applyMicroRoom(b, 0.08);
                return b;
            }
        }
    }

    // =========================================================================
    // PACK 1: NOTHING OS — Tactile ceramic/dot-matrix micro-percussion & clean FM
    // =========================================================================
    private static double[] synthNothing(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Crisp tactile ceramic dot-matrix click
                double[] b = allocMs(85);
                addBodyResonance(b, 0, 28, 1380.0, 340.0, 0.44, 0.0007, 0.0075);
                addModalResonator(b, 0, 48, 2240.0,
                        new double[] { 1.0, 1.58, 2.42, 3.61 },
                        new double[] { 0.24, 0.16, 0.09, 0.04 },
                        new double[] { 0.009, 0.006, 0.004, 0.0025 },
                        0.0006, 0.0);
                addBandpassTransient(b, 0, 10, 5200.0, 2.6, 0.26, 0.0005, 0.0025, 404L);
                return b;
            }
            case EVENT_UNLOCK: {
                // Minimalist 2-step ceramic-wood micro-blip (A5 -> E6)
                double[] b = allocMs(215);
                double[] ratios = new double[] { 1.0, 2.0, 2.98, 4.15 };
                double[] amps   = new double[] { 0.36, 0.14, 0.08, 0.03 };
                double[] decs   = new double[] { 0.024, 0.015, 0.009, 0.005 };
                addModalResonator(b, 0, 68, 880.0, ratios, amps, decs, 0.0012, 0.0);
                addBandpassTransient(b, 0, 10, 4400.0, 2.8, 0.15, 0.0006, 0.003, 414L);

                double[] decs2  = new double[] { 0.042, 0.024, 0.014, 0.008 };
                addModalResonator(b, 52, 130, 1318.51, ratios, amps, decs2, 0.0012, 0.001);
                addBandpassTransient(b, 52, 12, 5000.0, 2.8, 0.16, 0.0006, 0.003, 415L);
                applyMicroRoom(b, 0.08);
                return b;
            }
            case EVENT_CHARGE: {
                // Sculpted 3-step dot-matrix metallic ping arpeggio (E5 -> B5 -> E6)
                double[] b = allocMs(480);
                addBodyResonance(b, 0, 180, 329.63, 329.63, 0.14, 0.004, 0.055);
                addOrganicFmBell(b, 0, 130, 659.25, 2.0, 1.35, 0.30, 0.0018, 0.042);
                addBandpassTransient(b, 0, 10, 4600.0, 2.5, 0.14, 0.0006, 0.003, 421L);

                addOrganicFmBell(b, 62, 160, 987.77, 2.0, 1.15, 0.34, 0.0018, 0.056);
                addBandpassTransient(b, 62, 10, 5100.0, 2.5, 0.14, 0.0006, 0.003, 422L);

                addOrganicFmBell(b, 124, 320, 1318.51, 2.0, 0.95, 0.40, 0.0020, 0.125);
                addHarmonicTail(b, 130, 310, 1975.53, 0.07, 0.015, 0.120);
                addBandpassTransient(b, 124, 12, 5400.0, 2.5, 0.15, 0.0006, 0.003, 423L);
                applyMicroRoom(b, 0.14);
                return b;
            }
            default: {
                // Precision mechanical-digital dot shutter
                double[] b = allocMs(135);
                addBodyResonance(b, 0, 20, 2400.0, 1180.0, 0.34, 0.0007, 0.0055);
                addBandpassTransient(b, 0, 14, 5800.0, 2.4, 0.32, 0.0006, 0.004, 505L);

                addBodyResonance(b, 42, 28, 1780.0, 760.0, 0.32, 0.0007, 0.0075);
                addModalResonator(b, 42, 50, 2640.0,
                        new double[] { 1.0, 1.76, 2.84, 4.12 },
                        new double[] { 0.18, 0.10, 0.06, 0.03 },
                        new double[] { 0.010, 0.007, 0.004, 0.003 },
                        0.0006, 0.0);
                addBandpassTransient(b, 42, 16, 4600.0, 2.2, 0.24, 0.0006, 0.005, 606L);
                return b;
            }
        }
    }

    // =========================================================================
    // PACK 2: GOOGLE PIXEL — Organic rosewood marimba, felt mallets & lush bloom
    // =========================================================================
    private static double[] synthPixel(int event) {
        // Rosewood marimba modal profile: fundamental, warm body 2nd, woody 4th (3.98), bright 9.2x
        double[] marimbaRatios = new double[] { 1.0, 2.005, 3.98, 6.24, 9.18 };
        switch (event) {
            case EVENT_LOCK: {
                // Warm felt-mallet rosewood marimba tap (A4)
                double[] b = allocMs(135);
                addBodyResonance(b, 0, 65, 220.0, 198.0, 0.24, 0.0018, 0.018);
                addModalResonator(b, 0, 118, 440.0, marimbaRatios,
                        new double[] { 0.50, 0.11, 0.22, 0.05, 0.025 },
                        new double[] { 0.032, 0.018, 0.010, 0.006, 0.0035 },
                        0.0022, 0.0012);
                addBandpassTransient(b, 0, 14, 1650.0, 1.9, 0.18, 0.0010, 0.004, 701L);
                applyMicroRoom(b, 0.12);
                return b;
            }
            case EVENT_UNLOCK: {
                // Airy ascending marimba fifth (D5 -> A5) with soft felt attack
                double[] b = allocMs(320);
                double[] amps = new double[] { 0.42, 0.10, 0.20, 0.05, 0.022 };
                double[] dec1 = new double[] { 0.058, 0.030, 0.016, 0.009, 0.005 };
                double[] dec2 = new double[] { 0.088, 0.044, 0.022, 0.012, 0.007 };
                addBodyResonance(b, 0, 110, 293.66, 293.66, 0.14, 0.004, 0.040);
                addModalResonator(b, 0, 185, 587.33, marimbaRatios, amps, dec1, 0.0028, 0.0015);
                addBandpassTransient(b, 0, 16, 1800.0, 1.8, 0.13, 0.0012, 0.005, 702L);

                addModalResonator(b, 66, 235, 880.00, marimbaRatios, amps, dec2, 0.0028, 0.0018);
                addBandpassTransient(b, 66, 16, 2100.0, 1.8, 0.13, 0.0012, 0.005, 703L);
                addHarmonicTail(b, 75, 220, 1760.0, 0.05, 0.018, 0.095);
                applyMicroRoom(b, 0.18);
                return b;
            }
            case EVENT_CHARGE: {
                // Lush organic G-major9 harp-marimba charge bloom (G4 -> B4 -> D5 -> A5 -> G5)
                double[] b = allocMs(640);
                double[] warmRatios = new double[] { 1.0, 2.002, 3.005, 3.99, 5.02 };
                double[] warmAmps   = new double[] { 0.28, 0.12, 0.06, 0.032, 0.015 };
                double[] warmDecs   = new double[] { 0.17, 0.10, 0.055, 0.032, 0.018 };

                addBodyResonance(b, 0, 260, 196.00, 196.00, 0.16, 0.016, 0.135);
                addModalResonator(b, 0, 380, 392.00, warmRatios, warmAmps, warmDecs, 0.009, 0.0020);
                addModalResonator(b, 55, 400, 493.88, warmRatios, warmAmps, warmDecs, 0.009, 0.0022);
                addModalResonator(b, 112, 420, 587.33, warmRatios, warmAmps, warmDecs, 0.009, 0.0024);
                addModalResonator(b, 168, 450, 783.99,
                        new double[] { 1.0, 2.002, 2.996, 4.02, 5.45 },
                        new double[] { 0.34, 0.16, 0.08, 0.04, 0.022 },
                        new double[] { 0.23, 0.14, 0.08, 0.045, 0.024 },
                        0.010, 0.0030);
                addHarmonicTail(b, 185, 430, 1174.66, 0.065, 0.025, 0.21);
                addBandpassTransient(b, 0, 32, 2200.0, 1.5, 0.08, 0.006, 0.014, 704L);
                applyMicroRoom(b, 0.24);
                return b;
            }
            default: {
                // Soft tactile wooden-tap camera shutter
                double[] b = allocMs(135);
                addModalResonator(b, 0, 56, 740.0, marimbaRatios,
                        new double[] { 0.38, 0.10, 0.18, 0.05, 0.02 },
                        new double[] { 0.015, 0.009, 0.006, 0.004, 0.002 },
                        0.0012, 0.0);
                addBandpassTransient(b, 0, 16, 2300.0, 1.7, 0.22, 0.0008, 0.005, 707L);

                addModalResonator(b, 40, 74, 587.33, marimbaRatios,
                        new double[] { 0.32, 0.09, 0.14, 0.04, 0.015 },
                        new double[] { 0.020, 0.012, 0.007, 0.004, 0.002 },
                        0.0012, 0.0);
                addBandpassTransient(b, 40, 18, 1750.0, 1.8, 0.16, 0.0009, 0.006, 708L);
                applyMicroRoom(b, 0.10);
                return b;
            }
        }
    }

    // =========================================================================
    // PACK 3: CYBER SCI-FI — Crystalline glassy FM, harmonic sweeps & plasma sub
    // =========================================================================
    private static double[] synthCyber(int event) {
        switch (event) {
            case EVENT_LOCK: {
                // Crystalline glassy FM chime with soft downward photonic settle
                double[] b = allocMs(185);
                addOrganicFmBell(b, 0, 165, 1174.66, 2.756, 1.9, 0.38, 0.0022, 0.046);
                addModalResonator(b, 0, 150, 1174.66,
                        new double[] { 1.0, 2.32, 3.86, 5.42 },
                        new double[] { 0.20, 0.10, 0.05, 0.025 },
                        new double[] { 0.045, 0.028, 0.016, 0.010 },
                        0.0020, 0.0030);
                addBodyResonance(b, 0, 70, 880.0, 440.0, 0.16, 0.0025, 0.022);
                addBandpassTransient(b, 0, 18, 6200.0, 2.4, 0.14, 0.0012, 0.006, 801L);
                applyMicroRoom(b, 0.18);
                return b;
            }
            case EVENT_UNLOCK: {
                // Shimmering harmonic crystal sweep (A4 -> E6 + glistening overtone halo)
                double[] b = allocMs(380);
                addSweep(b, 0, 210, 440.0, 1318.51, 0.24, 0.010, 0.105);
                addOrganicFmBell(b, 38, 300, 1318.51, 2.0, 1.4, 0.32, 0.008, 0.125);
                addModalResonator(b, 72, 285, 1760.0,
                        new double[] { 1.0, 1.50, 2.38, 3.51 },
                        new double[] { 0.20, 0.11, 0.06, 0.03 },
                        new double[] { 0.12, 0.085, 0.050, 0.030 },
                        0.012, 0.0035);
                addBandpassTransient(b, 0, 65, 4800.0, 2.0, 0.09, 0.012, 0.024, 802L);
                applyMicroRoom(b, 0.24);
                return b;
            }
            case EVENT_CHARGE: {
                // Plasma harmonic power-up arpeggio (C5 -> G5 -> B5 -> E6 + warm sub swell)
                double[] b = allocMs(640);
                addSweep(b, 0, 390, 130.81, 261.63, 0.22, 0.025, 0.210);
                addOrganicFmBell(b, 0, 170, 523.25, 2.0, 1.6, 0.26, 0.004, 0.065);
                addOrganicFmBell(b, 58, 195, 783.99, 2.0, 1.4, 0.30, 0.004, 0.078);
                addOrganicFmBell(b, 118, 240, 987.77, 2.0, 1.2, 0.32, 0.005, 0.098);
                addOrganicFmBell(b, 178, 430, 1318.51, 2.5, 1.1, 0.36, 0.006, 0.180);
                addHarmonicTail(b, 190, 420, 1975.53, 0.075, 0.024, 0.200);
                addBandpassTransient(b, 0, 55, 5200.0, 2.2, 0.08, 0.010, 0.022, 803L);
                applyMicroRoom(b, 0.25);
                return b;
            }
            default: {
                // Clean photonic pulse shutter
                double[] b = allocMs(170);
                addSweep(b, 0, 52, 3100.0, 640.0, 0.34, 0.0012, 0.018);
                addBandpassTransient(b, 0, 16, 6400.0, 2.6, 0.24, 0.0008, 0.005, 808L);
                addOrganicFmBell(b, 46, 112, 1864.66, 2.5, 1.5, 0.32, 0.0020, 0.034);
                addBodyResonance(b, 46, 48, 520.0, 260.0, 0.16, 0.0015, 0.014);
                applyMicroRoom(b, 0.16);
                return b;
            }
        }
    }

    // =========================================================================
    // PACK 4: ZEN BOIS & VERRE — Hand-carved kalimba, bamboo & singing crystal glass
    // =========================================================================
    private static double[] synthZen(int event) {
        // Wooden kalimba tine modal ratios (warm fundamental + characteristic 2.756 & 5.404 partials)
        double[] kalimbaRatios = new double[] { 1.0, 1.996, 2.756, 5.404, 8.93 };
        // Singing crystal glass bowl modal ratios (pure + shimmering inharmonic upper partials)
        double[] glassRatios   = new double[] { 1.0, 2.318, 3.854, 5.44, 7.12 };
        switch (event) {
            case EVENT_LOCK: {
                // Organic wooden kalimba pluck (G4) with warm box resonance
                double[] b = allocMs(170);
                addBodyResonance(b, 0, 80, 196.00, 184.0, 0.22, 0.003, 0.028);
                addModalResonator(b, 0, 155, 392.00, kalimbaRatios,
                        new double[] { 0.44, 0.10, 0.18, 0.065, 0.025 },
                        new double[] { 0.048, 0.028, 0.016, 0.009, 0.005 },
                        0.0032, 0.0018);
                addBandpassTransient(b, 0, 16, 1350.0, 1.7, 0.14, 0.0015, 0.005, 901L);
                applyMicroRoom(b, 0.16);
                return b;
            }
            case EVENT_UNLOCK: {
                // Serene kalimba fifth + delicate singing crystal glass overtone (G4 + D5 -> A5)
                double[] b = allocMs(420);
                double[] kAmps = new double[] { 0.34, 0.08, 0.14, 0.05, 0.02 };
                double[] kDecs = new double[] { 0.105, 0.055, 0.032, 0.016, 0.009 };
                addBodyResonance(b, 0, 180, 196.00, 196.00, 0.14, 0.008, 0.080);
                addModalResonator(b, 0, 260, 392.00, kalimbaRatios, kAmps, kDecs, 0.0055, 0.0020);
                addModalResonator(b, 26, 280, 587.33, kalimbaRatios, kAmps, kDecs, 0.0055, 0.0022);

                addModalResonator(b, 86, 320, 880.00, glassRatios,
                        new double[] { 0.30, 0.12, 0.065, 0.032, 0.016 },
                        new double[] { 0.155, 0.092, 0.054, 0.030, 0.016 },
                        0.010, 0.0038);
                addBandpassTransient(b, 86, 38, 3400.0, 2.0, 0.06, 0.008, 0.016, 902L);
                applyMicroRoom(b, 0.24);
                return b;
            }
            case EVENT_CHARGE: {
                // Meditative kalimba & singing crystal bowl bloom (C5 -> D5 -> G5 with gentle beating)
                double[] b = allocMs(680);
                double[] kAmps = new double[] { 0.30, 0.08, 0.13, 0.045, 0.018 };
                double[] kDecs = new double[] { 0.185, 0.100, 0.055, 0.028, 0.014 };
                addBodyResonance(b, 0, 280, 261.63, 261.63, 0.15, 0.018, 0.150);
                addModalResonator(b, 0, 420, 523.25, kalimbaRatios, kAmps, kDecs, 0.008, 0.0022);
                addModalResonator(b, 86, 440, 587.33, kalimbaRatios, kAmps, kDecs, 0.008, 0.0024);

                addModalResonator(b, 172, 490, 783.99, glassRatios,
                        new double[] { 0.34, 0.14, 0.075, 0.038, 0.020 },
                        new double[] { 0.250, 0.155, 0.092, 0.052, 0.028 },
                        0.016, 0.0042);
                // Singing bowl slow organic beating pair (+2.6 Hz)
                addHarmonicTail(b, 176, 480, 786.60, 0.13, 0.028, 0.245);
                addBandpassTransient(b, 172, 48, 3100.0, 1.9, 0.06, 0.012, 0.020, 903L);
                applyMicroRoom(b, 0.28);
                return b;
            }
            default: {
                // Whisper-soft hollow bamboo click + delicate glass-rim tick
                double[] b = allocMs(155);
                addBodyResonance(b, 0, 46, 620.0, 480.0, 0.28, 0.0014, 0.013);
                addModalResonator(b, 0, 62, 640.0,
                        new double[] { 1.0, 2.04, 3.18, 4.72 },
                        new double[] { 0.24, 0.14, 0.07, 0.03 },
                        new double[] { 0.014, 0.009, 0.006, 0.004 },
                        0.0012, 0.0);
                addBandpassTransient(b, 0, 12, 1900.0, 2.1, 0.15, 0.0008, 0.004, 909L);

                addModalResonator(b, 46, 102, 1396.91, glassRatios,
                        new double[] { 0.24, 0.10, 0.055, 0.025, 0.012 },
                        new double[] { 0.028, 0.018, 0.011, 0.006, 0.004 },
                        0.0022, 0.0025);
                applyMicroRoom(b, 0.16);
                return b;
            }
        }
    }

    // =========================================================================
    // MULTI-LAYERED ORGANIC SYNTHESIS PRIMITIVES
    // =========================================================================

    private static double[] allocMs(int ms) {
        return new double[(int) ((SAMPLE_RATE * (long) ms) / 1000L)];
    }

    /**
     * Physically inspired modal resonator: 4-6 tuned harmonic/inharmonic partials,
     * each with its own exponential decay, cosine-squared click-free attack, and
     * optional organic beating detune on the fundamental/2nd partial.
     */
    private static void addModalResonator(double[] buf, int startMs, int durMs, double baseFreq,
                                          double[] ratios, double[] amps, double[] decays,
                                          double attackSec, double beatingRatio) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        int modes = Math.min(ratios.length, Math.min(amps.length, decays.length));

        for (int m = 0; m < modes; m++) {
            double f = baseFreq * ratios[m];
            if (f >= SAMPLE_RATE * 0.45) continue; // strict Nyquist guard (zero aliasing)
            double a = amps[m];
            double dec = Math.max(0.0015, decays[m]);
            // Higher partials bloom slightly faster for natural acoustic snap
            double att = Math.max(0.0005, attackSec * (m == 0 ? 1.0 : (0.75 / Math.sqrt(m + 1.0))));
            double omega = TWO_PI * f / SAMPLE_RATE;
            double omegaBeat = (beatingRatio > 0.0 && m < 2) ? TWO_PI * (f * (1.0 + beatingRatio)) / SAMPLE_RATE : 0.0;
            double phase = 0.0;
            double phaseBeat = 0.0;

            for (int i = start; i < end; i++) {
                double t = (i - start) / (double) SAMPLE_RATE;
                double env = smoothEnv(t, att, dec);
                double s = Math.sin(phase);
                if (omegaBeat > 0.0) {
                    s = 0.78 * s + 0.22 * Math.sin(phaseBeat);
                    phaseBeat += omegaBeat;
                }
                phase += omega;
                buf[i] += s * a * env;
            }
        }
    }

    /**
     * Warm low-end Helmholtz / wooden-box / chassis body resonance with smooth pitch drop.
     */
    private static void addBodyResonance(double[] buf, int startMs, int durMs,
                                         double fStart, double fEnd, double amp,
                                         double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        double pitchTau = Math.max(0.004, decaySec * 0.55);
        double phase = 0.0;
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double f = fEnd + (fStart - fEnd) * Math.exp(-t / pitchTau);
            phase += TWO_PI * f / SAMPLE_RATE;
            double env = smoothEnv(t, attackSec, decaySec);
            buf[i] += Math.sin(phase) * amp * env;
        }
    }

    /**
     * State-variable 2-pole resonant bandpass noise burst for organic breath, felt mallet,
     * air-kiss, wood tap, or mechanical shutter transients.
     */
    private static void addBandpassTransient(double[] buf, int startMs, int durMs,
                                             double centerHz, double q, double amp,
                                             double attackSec, double decaySec, long seed) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        long state = seed ^ 0x5DEECE66DL;

        double clampedHz = Math.max(180.0, Math.min(SAMPLE_RATE * 0.38, centerHz));
        double f = 2.0 * Math.sin(Math.PI * clampedHz / SAMPLE_RATE);
        double damp = 1.0 / Math.max(0.7, q);
        double low = 0.0;
        double band = 0.0;

        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            state = state * 6364136223846793005L + 1442695040888963407L;
            double white = ((state >>> 33) / (double) Integer.MAX_VALUE) * 2.0 - 1.0;

            low += f * band;
            double high = white - low - damp * band;
            band += f * high;

            double env = smoothEnv(t, attackSec, decaySec);
            buf[i] += band * amp * env;
        }
    }

    /**
     * Organic FM bell with decaying modulation index and soft secondary shimmer partial.
     */
    private static void addOrganicFmBell(double[] buf, int startMs, int durMs, double carrierFreq,
                                         double modRatio, double modIndex, double amp,
                                         double attackSec, double decaySec) {
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        double modFreq = carrierFreq * modRatio;
        double shimmerFreq = carrierFreq * 2.003;
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double env = smoothEnv(t, attackSec, decaySec);
            double idx = modIndex * Math.exp(-t / Math.max(0.006, decaySec * 0.48));
            double s = Math.sin(TWO_PI * carrierFreq * t + idx * Math.sin(TWO_PI * modFreq * t));
            if (shimmerFreq < SAMPLE_RATE * 0.45) {
                s += 0.14 * Math.sin(TWO_PI * shimmerFreq * t) * Math.exp(-t / Math.max(0.005, decaySec * 0.65));
            }
            buf[i] += s * amp * env;
        }
    }

    /**
     * Gentle airy harmonic tail with slow cosine-squared swell and long silky decay.
     */
    private static void addHarmonicTail(double[] buf, int startMs, int durMs, double freq,
                                        double amp, double attackSec, double decaySec) {
        if (freq >= SAMPLE_RATE * 0.45) return;
        int start = (int) ((SAMPLE_RATE * (long) startMs) / 1000L);
        int len = (int) ((SAMPLE_RATE * (long) durMs) / 1000L);
        int end = Math.min(buf.length, start + len);
        for (int i = start; i < end; i++) {
            double t = (i - start) / (double) SAMPLE_RATE;
            double env = smoothEnv(t, attackSec, decaySec);
            double s = 0.82 * Math.sin(TWO_PI * freq * t)
                    + 0.18 * Math.sin(TWO_PI * (freq * 1.004) * t);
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
            double env = smoothEnv(t, attackSec, decaySec);
            buf[i] += Math.sin(phase) * amp * env;
        }
    }

    /**
     * Subtle studio early-reflection acoustic warmth (3 prime-ms damped taps, zero metallic ringing).
     */
    private static void applyMicroRoom(double[] buf, double wet) {
        if (wet <= 0.001 || buf.length < 1600) return;
        int n = buf.length;
        int d1 = (int) (SAMPLE_RATE * 0.0113); // 11.3 ms
        int d2 = (int) (SAMPLE_RATE * 0.0197); // 19.7 ms
        int d3 = (int) (SAMPLE_RATE * 0.0311); // 31.1 ms
        double[] copy = new double[n];
        System.arraycopy(buf, 0, copy, 0, n);

        double lp = 0.0;
        for (int i = 0; i < n; i++) {
            double refl = 0.0;
            if (i >= d1) refl += copy[i - d1] * 0.52;
            if (i >= d2) refl += copy[i - d2] * 0.34;
            if (i >= d3) refl += copy[i - d3] * 0.22;
            // Warm low-pass damping on room reflections
            lp += 0.36 * (refl - lp);
            buf[i] += lp * wet;
        }
    }

    /**
     * Click-free envelope: cosine-squared attack ramp * smooth exponential decay.
     */
    private static double smoothEnv(double t, double attackSec, double decaySec) {
        double att;
        if (attackSec <= 0.0 || t >= attackSec) {
            att = 1.0;
        } else {
            double s = Math.sin(HALF_PI * (t / attackSec));
            att = s * s;
        }
        return att * Math.exp(-t / Math.max(0.001, decaySec));
    }
}
