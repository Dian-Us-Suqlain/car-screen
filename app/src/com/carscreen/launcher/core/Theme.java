package com.carscreen.launcher.core;

/** Day/night decision for the launcher. Pure so it can be unit-tested on the Mac. */
public final class Theme {
    /** Night runs 19:00–06:59 by the screen's local clock; day is 07:00–18:59. */
    public static final int NIGHT_START_HOUR = 19;
    public static final int DAY_START_HOUR = 7;

    private Theme() {
    }

    public static boolean isNight(int hourOfDay) {
        int h = ((hourOfDay % 24) + 24) % 24;
        return h >= NIGHT_START_HOUR || h < DAY_START_HOUR;
    }

    /** Minutes until the next day<->night switch, for scheduling a re-theme. 1..720. */
    public static int minutesUntilSwitch(int hourOfDay, int minute) {
        int h = ((hourOfDay % 24) + 24) % 24;
        int m = ((minute % 60) + 60) % 60;
        int now = h * 60 + m;
        int day = DAY_START_HOUR * 60;
        int night = NIGHT_START_HOUR * 60;
        int next;
        if (now < day) {
            next = day;
        } else if (now < night) {
            next = night;
        } else {
            next = day + 24 * 60;
        }
        return next - now;
    }
}
