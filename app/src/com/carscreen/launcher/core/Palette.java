package com.carscreen.launcher.core;

/**
 * One time-of-day colour set (the tokens of the approved design). Immutable; ARGB ints.
 * Index constants keep the set compact so whole palettes can be blended in one loop.
 */
public final class Palette {
    public static final int BG = 0;
    public static final int MAP = 1;
    public static final int SURFACE = 2;
    public static final int SURFACE2 = 3;
    public static final int LINE = 4;
    public static final int TEXT = 5;
    public static final int MUTED = 6;
    public static final int SOFT = 7;
    public static final int FAINT = 8;
    public static final int GAUGE_LABEL = 9;
    public static final int TICK_OFF = 10;
    public static final int DOT_OFF = 11;
    public static final int CHIP = 12;
    public static final int ON_ACCENT = 13;
    public static final int OK = 14;

    /** Token names as written in theme.json, in index order. */
    public static final String[] KEYS = {
            "bg", "map", "surface", "surface2", "line", "text", "muted", "soft", "faint",
            "gaugeLabel", "tickOff", "dotOff", "chip", "onAccent", "ok"};

    private final int[] c;
    /** True for light palettes (Day): accents switch to their deeper "day" shades. */
    public final boolean light;

    public Palette(int[] colors, boolean light) {
        if (colors.length != KEYS.length) {
            throw new IllegalArgumentException("palette needs " + KEYS.length + " colours");
        }
        this.c = colors.clone();
        this.light = light;
    }

    public int get(int token) {
        return c[token];
    }

    /** Copy with one token replaced. */
    public Palette with(int token, int argb) {
        int[] n = c.clone();
        n[token] = argb;
        return new Palette(n, light);
    }

    /** Blend from a to b; "light" flips at the halfway point. */
    public static Palette lerp(Palette a, Palette b, float t) {
        int[] n = new int[KEYS.length];
        for (int i = 0; i < n.length; i++) {
            n[i] = NeonColor.lerp(a.c[i], b.c[i], t);
        }
        return new Palette(n, t < 0.5f ? a.light : b.light);
    }

    static Palette of(boolean light, String... hex) {
        int[] n = new int[hex.length];
        for (int i = 0; i < hex.length; i++) {
            n[i] = NeonColor.parse(hex[i], 0xFFFF00FF);
        }
        return new Palette(n, light);
    }

    // Built-in palettes, identical to the approved canvas design.
    public static final Palette NIGHT = of(false, "#05060A", "#0A0D14", "#0C0F17", "#121826", "#1A2030",
            "#E9EEF6", "#8A94A7", "#C4CCDA", "#5E687C", "#7A8498", "#262E40", "#3A4256", "#05060AE6", "#05060A", "#3DFFA2");
    public static final Palette DAWN = of(false, "#0B1220", "#0F1828", "#121B2C", "#192438", "#243049",
            "#EEF3FA", "#98A6BE", "#CBD5E6", "#66748E", "#7A88A0", "#2A3650", "#3D4A64", "#0B1220E6", "#0B1220", "#3DFFA2");
    public static final Palette DAY = of(true, "#EEF1F6", "#E3E8EF", "#FFFFFF", "#EDF0F5", "#D6DCE6",
            "#0E1320", "#566175", "#2B3446", "#6E788A", "#5F6A7D", "#CDD4DF", "#B5BECC", "#FFFFFFE6", "#FFFFFF", "#0FA968");
    public static final Palette DUSK = of(false, "#0F0A12", "#140E18", "#18111D", "#211827", "#2E2236",
            "#F4ECF3", "#A897AD", "#D9CAD9", "#6F6077", "#857689", "#342839", "#4A3B51", "#0F0A12E6", "#0F0A12", "#3DFFA2");

    public static Palette builtIn(ThemePhase p) {
        switch (p) {
            case DAWN:
                return DAWN;
            case DAY:
                return DAY;
            case DUSK:
                return DUSK;
            default:
                return NIGHT;
        }
    }
}
