package com.carscreen.launcher.core;

/**
 * The four looks of the launcher and when each applies, from today's sunrise and sunset:
 * Dawn = rise−45 … rise+30 min, Day, Dusk = set−45 … set+30 min, Night.
 */
public enum ThemePhase {
    DAWN, DAY, DUSK, NIGHT;

    public static final int BEFORE_MIN = 45;
    public static final int AFTER_MIN = 30;

    /** Title case for labels ("Dawn"). */
    public String label() {
        String n = name();
        return n.charAt(0) + n.substring(1).toLowerCase();
    }

    /** Parses "dawn"/"Day"/... ; null for anything else (including "auto"). */
    public static ThemePhase parse(String s) {
        if (s == null) {
            return null;
        }
        for (ThemePhase p : values()) {
            if (p.name().equalsIgnoreCase(s.trim())) {
                return p;
            }
        }
        return null;
    }

    /** The phase at a minute of the local day (0..1439). */
    public static ThemePhase of(int minuteOfDay, SunTimes sun) {
        if (sun.polarDay) {
            return DAY;
        }
        if (sun.polarNight) {
            return NIGHT;
        }
        double m = minuteOfDay;
        if (m >= sun.rise - BEFORE_MIN && m < sun.rise + AFTER_MIN) {
            return DAWN;
        }
        if (m >= sun.rise + AFTER_MIN && m < sun.set - BEFORE_MIN) {
            return DAY;
        }
        if (m >= sun.set - BEFORE_MIN && m < sun.set + AFTER_MIN) {
            return DUSK;
        }
        return NIGHT;
    }

    /**
     * Minutes from minuteOfDay until the next phase boundary, 1..1440 (assumes tomorrow's sun times
     * are about the same as today's, which is within a couple of minutes). Polar days return the
     * minutes until midnight, when the caller recomputes.
     */
    public static int minutesUntilNextSwitch(int minuteOfDay, SunTimes sun) {
        if (sun.polarDay || sun.polarNight) {
            return Math.max(1, 1440 - minuteOfDay);
        }
        double[] edges = {sun.rise - BEFORE_MIN, sun.rise + AFTER_MIN, sun.set - BEFORE_MIN, sun.set + AFTER_MIN};
        int best = 1440;
        for (double e : edges) {
            int edge = (int) Math.ceil(e);
            int d = ((edge - minuteOfDay) % 1440 + 1440) % 1440;
            if (d == 0) {
                d = 1440;
            }
            best = Math.min(best, d);
        }
        return best;
    }

    /** 12-hour clock text for a minute of the day, e.g. 407 → "6:47 AM". */
    public static String clock(double minuteOfDay) {
        int m = (int) Math.round(minuteOfDay);
        m = ((m % 1440) + 1440) % 1440;
        int h = m / 60;
        String ap = h >= 12 ? "PM" : "AM";
        h = h % 12 == 0 ? 12 : h % 12;
        int mm = m % 60;
        return h + ":" + (mm < 10 ? "0" : "") + mm + " " + ap;
    }
}
