package com.carscreen.launcher.core;

/** Colour helpers in plain ARGB ints (no android.graphics, so they run in the Mac tests). */
public final class NeonColor {

    private NeonColor() {
    }

    /** HSL (h in degrees, any range; s and l 0..1) to opaque ARGB. */
    public static int hsl(double h, double s, double l) {
        h = ((h % 360) + 360) % 360 / 360.0;
        double r;
        double g;
        double b;
        if (s == 0) {
            r = g = b = l;
        } else {
            double q = l < 0.5 ? l * (1 + s) : l + s - l * s;
            double p = 2 * l - q;
            r = hue(p, q, h + 1.0 / 3);
            g = hue(p, q, h);
            b = hue(p, q, h - 1.0 / 3);
        }
        return 0xFF000000 | (ch(r) << 16) | (ch(g) << 8) | ch(b);
    }

    private static double hue(double p, double q, double t) {
        if (t < 0) {
            t += 1;
        }
        if (t > 1) {
            t -= 1;
        }
        if (t < 1.0 / 6) {
            return p + (q - p) * 6 * t;
        }
        if (t < 0.5) {
            return q;
        }
        if (t < 2.0 / 3) {
            return p + (q - p) * (2.0 / 3 - t) * 6;
        }
        return p;
    }

    private static int ch(double v) {
        return (int) Math.round(Math.max(0, Math.min(1, v)) * 255);
    }

    /** Linear blend of two ARGB colours per channel, t clamped to 0..1. */
    public static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = (a >>> shift) & 0xFF;
            int cb = (b >>> shift) & 0xFF;
            r |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return r;
    }

    /**
     * The gauge colour: hue slides from lo to hi as speed goes 0 → 140 km/h. Light (Day) themes use
     * a deeper, darker shade so it reads on white.
     */
    public static int speedColor(double lo, double hi, double speedKmh, boolean light) {
        double f = Math.max(0, Math.min(1, speedKmh / 140.0));
        double h = lo + (hi - lo) * f;
        return light ? hsl(h, 0.9, 0.40) : hsl(h, 1.0, 0.60);
    }

    /** Same colour with a new alpha (0..255). */
    public static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    /**
     * Parses "#RRGGBB" or CSS-style "#RRGGBBAA" (alpha last, as in the design file) to ARGB.
     * Returns fallback for anything else.
     */
    public static int parse(String s, int fallback) {
        if (s == null || !s.startsWith("#") || (s.length() != 7 && s.length() != 9)) {
            return fallback;
        }
        try {
            long v = Long.parseLong(s.substring(1), 16);
            if (s.length() == 7) {
                return (int) (0xFF000000L | v);
            }
            int rgb = (int) (v >>> 8);
            int a = (int) (v & 0xFF);
            return (a << 24) | rgb;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
