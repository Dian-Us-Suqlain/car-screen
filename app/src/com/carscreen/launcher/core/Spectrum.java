package com.carscreen.launcher.core;

/**
 * The 64 visualiser bar levels (0..1), from either real audio (an Android Visualizer FFT) or a
 * simulation that matches the design demo (a 118 BPM kick in the lows, wobbling mids, hats in the
 * highs). Sound presets weight the three regions. Pure Java so it can be tested on the Mac.
 */
public final class Spectrum {

    public static final int BARS = 64;
    /** Lowest level a bar shows (a thin pill, never nothing). */
    public static final float FLOOR = 0.04f;

    public static final String[] PRESETS = {"Flat", "Bass+", "Vocal", "Rock", "Night"};
    private static final float[][] WEIGHTS = {
            {1f, 1f, 1f}, {1.45f, 0.9f, 0.85f}, {0.8f, 1.35f, 1f}, {1.3f, 0.9f, 1.3f}, {0.7f, 0.75f, 0.6f}};

    private Spectrum() {
    }

    /** Preset weights for lows / mids / highs; unknown names are Flat. */
    public static float[] weights(String preset) {
        for (int i = 0; i < PRESETS.length; i++) {
            if (PRESETS[i].equals(preset)) {
                return WEIGHTS[i];
            }
        }
        return WEIGHTS[0];
    }

    /** Which weight a bar uses: 0 lows (first quarter), 1 mids (to 60 %), 2 highs. */
    static int region(int bar) {
        float f = bar / (float) (BARS - 1);
        return f < 0.25f ? 0 : f < 0.6f ? 1 : 2;
    }

    /** The demo's simulated spectrum at time t (s). gain 0 gives all floor. */
    public static void simulate(double t, String preset, float gain, float[] out) {
        double period = 60.0 / 118;
        double kick = Math.exp(-((t % period) / period) * 7);
        double hat = Math.exp(-(((t + period / 2) % period) / period) * 10);
        float[] eq = weights(preset);
        for (int i = 0; i < BARS; i++) {
            double f = i / (double) (BARS - 1);
            double wob = 0.5 + 0.5 * Math.sin(t * (2.1 + i * 0.37) + i * 1.7) * Math.sin(t * (0.9 + i * 0.13) + i);
            double v;
            if (f < 0.25) {
                v = ((0.35 + 0.65 * kick) * (1 - f * 1.6) + wob * 0.15) * eq[0];
            } else if (f < 0.6) {
                v = ((0.25 + 0.55 * wob) + kick * 0.15) * eq[1];
            } else {
                v = (0.12 + 0.35 * wob + 0.45 * hat * f) * eq[2];
            }
            out[i] = clamp((float) (v * gain));
        }
    }

    /** Highest frequency shown (Hz) and the mixer's sample rate. */
    private static final double TOP_HZ = 16000;
    private static final double RATE = 44100;

    /**
     * Bar edges for an FFT of `fftBytes` bytes (fftBytes/2 bins): edge[b]..edge[b+1]-1 feed bar b.
     * Log-spaced up to ~16 kHz, but every bar gets at least one bin of its own, so the low bars
     * (where log spacing would share one bin) step through single bins instead of moving in twins.
     */
    public static int[] edges(int fftBytes) {
        int bins = fftBytes / 2;
        int top = (int) Math.min(bins - 1, Math.round(TOP_HZ / (RATE / fftBytes)));
        int[] e = new int[BARS + 1];
        e[0] = 1;
        for (int b = 1; b <= BARS; b++) {
            int log = (int) Math.round(Math.pow(top, b / (double) BARS));
            e[b] = Math.min(top + 1, Math.max(e[b - 1] + 1, log));
        }
        return e;
    }

    /**
     * Bars from a Visualizer FFT capture (Android's byte layout: [0] DC, [1] Nyquist, then re/im
     * pairs for bins 1..n/2-1). Each bar is the loudest bin in its range in dB, mapped to 0..1.
     * With `agc` (one slot per bar, kept between calls) each bar is scaled by its own recent peak,
     * which decays over ~10 s: otherwise bass, which carries the most energy, pins the low bars at
     * full height while the highs barely move. Returns the loudest raw level (before AGC and preset
     * weights) so callers can tell silence from music.
     */
    public static float fromFft(byte[] fft, int[] edges, String preset, float[] agc, float[] out) {
        float[] eq = weights(preset);
        int bins = fft.length / 2;
        float peak = 0f;
        for (int b = 0; b < BARS; b++) {
            double best = 0;
            for (int k = edges[b]; k < edges[b + 1] && k < bins; k++) {
                double re = fft[2 * k];
                double im = fft[2 * k + 1];
                best = Math.max(best, re * re + im * im);
            }
            // magnitude up to ~181 → 0..45 dB; 10 dB and below is silence.
            double db = 10 * Math.log10(best + 1);
            float level = Math.max(0f, Math.min(1f, (float) ((db - 10) / 32)));
            peak = Math.max(peak, level);
            if (agc != null) {
                agc[b] = Math.max(Math.max(level, AGC_MIN), agc[b] * AGC_DECAY);
                level = (float) Math.pow(level / agc[b], 1.8) * 0.95f; // contrast, so beats stand out
            }
            out[b] = clamp(level * eq[region(b)]);
        }
        return Math.max(FLOOR, peak);
    }

    /** AGC: a bar's reference never drops below this (silence stays low), and decays ~10 s at 20 Hz. */
    static final float AGC_MIN = 0.18f;
    static final float AGC_DECAY = 0.995f;

    /** One display step: rise fast towards the target, fall slowly (the demo's 0.55 / 0.9). */
    public static float smooth(float current, float target) {
        float v = target > current ? current + (target - current) * 0.55f : current * 0.9f + target * 0.1f;
        return Math.max(FLOOR, v);
    }

    private static float clamp(float v) {
        return Math.max(FLOOR, Math.min(1f, v));
    }

    /**
     * Decides when the real spectrum is useless (playing, but silent for 3 s: e.g. the radio tuner,
     * which bypasses Android's mixer) and the simulation should be shown instead. Switches back as
     * soon as real sound shows up again.
     */
    public static final class FallbackDetector {
        public static final long GRACE_MS = 3000;
        public static final float THRESHOLD = 0.12f;
        private boolean simulated;
        private boolean wasPlaying;
        private long lastHeard;

        /** Feed every capture (or frame). Returns true when the simulation should be shown. */
        public boolean update(boolean playing, float realPeak, long nowMs) {
            if (playing && !wasPlaying) {
                lastHeard = nowMs; // fresh grace period each time playback starts
            }
            wasPlaying = playing;
            if (realPeak >= THRESHOLD) {
                lastHeard = nowMs;
                simulated = false;
            } else if (playing && nowMs - lastHeard >= GRACE_MS) {
                simulated = true;
            }
            return simulated;
        }

        public boolean simulated() {
            return simulated;
        }
    }
}
