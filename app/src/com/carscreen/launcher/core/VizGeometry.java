package com.carscreen.launcher.core;

import java.util.Locale;

/**
 * The maths behind the Media page visualiser styles, kept out of the view so it can be tested on the Mac.
 * Everything writes into arrays the caller owns: the view draws at 30 fps and allocates nothing per frame.
 */
public final class VizGeometry {

    private VizGeometry() {
    }

    public enum Style {
        BARS("Bars"), WAVE("Wave"), DROPLETS("Droplets"), PULSE("Pulse");

        public final String label;

        Style(String label) {
            this.label = label;
        }

        public Style next() {
            Style[] all = values();
            return all[(ordinal() + 1) % all.length];
        }

        /** By name, any case; anything else is BARS (the original look). */
        public static Style parse(String s) {
            if (s != null) {
                for (Style st : values()) {
                    if (st.name().equals(s.trim().toUpperCase(Locale.ROOT))) {
                        return st;
                    }
                }
            }
            return BARS;
        }
    }

    /**
     * The upper half of the wave: out[2i] = x, out[2i+1] = y of band i, spread evenly from left to right,
     * at mid − level × halfHeight (levels below {@link Spectrum#FLOOR} are drawn at the floor). The view
     * mirrors it below the centre line. out must hold 2 × levels.length floats.
     */
    public static void wavePoints(float[] levels, float left, float right, float mid, float halfHeight, float[] out) {
        int n = levels.length;
        float step = n > 1 ? (right - left) / (n - 1) : 0;
        for (int i = 0; i < n; i++) {
            float level = Math.min(1f, Math.max(Spectrum.FLOOR, levels[i]));
            out[2 * i] = left + i * step;
            out[2 * i + 1] = mid - level * halfHeight;
        }
    }

    /**
     * A smooth curve through the wave's points (Catmull-Rom, {@code steps} samples between each pair),
     * written as {x, y} pairs for Canvas.drawPoints with round caps: dense round dots read as a line. On the
     * unit (RK3326, 2026-12-08) thick anti-aliased lines were far too slow whether drawn as a Path (68% janky
     * frames) or with drawLines (100%), while round points cost no more than the Bars style. When
     * {@code mirror} is set the curve is reflected about {@code mid}. Writes from {@code offset}; returns the
     * next offset. points is the output of {@link #wavePoints}.
     */
    public static int wavePolyline(float[] points, int steps, float mid, boolean mirror, float[] out, int offset) {
        int n = points.length / 2;
        int o = offset;
        out[o++] = points[0];
        out[o++] = mirror ? 2 * mid - points[1] : points[1];
        for (int i = 0; i < n - 1; i++) {
            int i0 = Math.max(0, i - 1);
            int i2 = i + 1;
            int i3 = Math.min(n - 1, i + 2);
            for (int s = 1; s <= steps; s++) {
                float t = (float) s / steps;
                float y = catmull(points[2 * i0 + 1], points[2 * i + 1], points[2 * i2 + 1], points[2 * i3 + 1], t);
                out[o++] = catmull(points[2 * i0], points[2 * i], points[2 * i2], points[2 * i3], t);
                out[o++] = mirror ? 2 * mid - y : y;
            }
        }
        return o;
    }

    /** How many floats {@link #wavePolyline} writes for n points and the given steps (one half). */
    public static int wavePolylineFloats(int n, int steps) {
        return ((n - 1) * steps + 1) * 2;
    }

    private static float catmull(float p0, float p1, float p2, float p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        return 0.5f * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (3 * p1 - p0 - 3 * p2 + p3) * t3);
    }

    /**
     * One bar of the Pulse lens: bar i of n spread evenly across the width of an ellipse (centre cx, cy;
     * radii rx, ry), on its top half or bottom half, pointing outwards (along the ellipse's normal) by
     * length. Even spacing in x keeps the bars from crowding at the ends of a flat ellipse.
     * out = {innerX, innerY, outerX, outerY}.
     */
    public static void lensBar(int i, int n, boolean top, float cx, float cy, float rx, float ry, float length, float[] out) {
        float u = -1f + 2f * (i + 0.5f) / n; // −1 … 1 across the width
        float sin = (float) Math.sqrt(Math.max(0, 1 - u * u));
        float nx = u / rx;
        float ny = (top ? -sin : sin) / ry;
        float len = (float) Math.sqrt(nx * nx + ny * ny);
        out[0] = cx + rx * u;
        out[1] = cy + (top ? -ry : ry) * sin;
        out[2] = out[0] + length * nx / len;
        out[3] = out[1] + length * ny / len;
    }

    /** Droplets: each band's peak holds for HOLD_MS, then falls at FALL_PER_S, never below the live level. */
    public static final class PeakHold {
        public static final long HOLD_MS = 300;
        public static final float FALL_PER_S = 1.5f;

        public final float[] peaks;
        private final long[] heldSince;
        private long lastMs = -1;

        public PeakHold(int bands) {
            peaks = new float[bands];
            heldSince = new long[bands];
        }

        /** Peaks back to the given levels, with no fall-off history (used when Droplets is switched on). */
        public void reset(float[] levels) {
            for (int i = 0; i < peaks.length; i++) {
                peaks[i] = Math.max(0, levels[i]);
                heldSince[i] = 0;
            }
            lastMs = -1;
        }

        /** Updates the peaks; returns true while any peak is still above its level (so keep redrawing). */
        public boolean update(float[] levels, long nowMs) {
            float dt = lastMs < 0 ? 0 : Math.max(0, nowMs - lastMs) / 1000f;
            lastMs = nowMs;
            boolean moving = false;
            for (int i = 0; i < peaks.length; i++) {
                float level = Math.max(0, levels[i]);
                if (level >= peaks[i]) {
                    peaks[i] = level;
                    heldSince[i] = nowMs;
                } else if (nowMs - heldSince[i] > HOLD_MS) {
                    peaks[i] = Math.max(level, peaks[i] - FALL_PER_S * dt);
                }
                if (peaks[i] > level) {
                    moving = true;
                }
            }
            return moving;
        }
    }
}
