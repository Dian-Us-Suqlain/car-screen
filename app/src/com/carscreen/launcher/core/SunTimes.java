package com.carscreen.launcher.core;

/**
 * Sunrise and sunset from the NOAA "general solar position" approximation (about 1–2 minutes of
 * accuracy at mid latitudes, which is plenty for switching a colour theme). Pure maths so it is
 * tested on the Mac.
 */
public final class SunTimes {

    /** Minutes after local midnight; can fall outside 0..1440 for far-off time zones. */
    public final double rise;
    public final double set;
    /** The sun never sets today (high-latitude summer). rise/set are NaN. */
    public final boolean polarDay;
    /** The sun never rises today (high-latitude winter). rise/set are NaN. */
    public final boolean polarNight;

    private SunTimes(double rise, double set, boolean polarDay, boolean polarNight) {
        this.rise = rise;
        this.set = set;
        this.polarDay = polarDay;
        this.polarNight = polarNight;
    }

    /**
     * @param lat           latitude in degrees (north positive)
     * @param lon           longitude in degrees (east positive)
     * @param dayOfYear     1..366
     * @param utcOffsetMin  local offset from UTC in minutes (Pakistan = +300)
     */
    public static SunTimes compute(double lat, double lon, int dayOfYear, int utcOffsetMin) {
        double rad = Math.PI / 180.0;
        double g = 2 * Math.PI / 365.0 * (dayOfYear - 1);
        double eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(g) - 0.032077 * Math.sin(g)
                - 0.014615 * Math.cos(2 * g) - 0.040849 * Math.sin(2 * g));
        double decl = 0.006918 - 0.399912 * Math.cos(g) + 0.070257 * Math.sin(g)
                - 0.006758 * Math.cos(2 * g) + 0.000907 * Math.sin(2 * g)
                - 0.002697 * Math.cos(3 * g) + 0.00148 * Math.sin(3 * g);
        // 90.833° = the sun's upper edge on the horizon, including atmospheric refraction.
        double cosHa = Math.cos(90.833 * rad) / (Math.cos(lat * rad) * Math.cos(decl))
                - Math.tan(lat * rad) * Math.tan(decl);
        if (cosHa > 1) {
            return new SunTimes(Double.NaN, Double.NaN, false, true);
        }
        if (cosHa < -1) {
            return new SunTimes(Double.NaN, Double.NaN, true, false);
        }
        double ha = Math.acos(cosHa) / rad;
        double rise = 720 - 4 * (lon + ha) - eqTime + utcOffsetMin;
        double set = 720 - 4 * (lon - ha) - eqTime + utcOffsetMin;
        return new SunTimes(rise, set, false, false);
    }

    /** Day of year (1-based) for a Gregorian date. */
    public static int dayOfYear(int year, int month, int day) {
        int[] cum = {0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334};
        boolean leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
        return cum[month - 1] + day + (leap && month > 2 ? 1 : 0);
    }
}
