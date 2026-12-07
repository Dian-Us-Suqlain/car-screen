package com.carscreen.launcher.core;

/**
 * Trip numbers for the Drive page: average speed over the time actually moving, top speed, and
 * driving time since the trip began. A trip begins with the first movement and ends after
 * {@link #NEW_TRIP_AFTER_MS} parked, so a fresh drive starts from zero.
 */
public final class TripStats {

    public static final long NEW_TRIP_AFTER_MS = 30 * 60 * 1000L;

    private long start = -1;
    private long lastSample = -1;
    private long lastMoving = -1;
    private double distanceKm;
    private long movingMs;
    private double max;

    /** Feed the filtered speed regularly (e.g. once a second). */
    public void sample(double kmh, long nowMs) {
        boolean moving = kmh >= 0.5;
        if (moving && (start < 0 || (lastMoving >= 0 && nowMs - lastMoving > NEW_TRIP_AFTER_MS))) {
            start = nowMs;
            distanceKm = 0;
            movingMs = 0;
            max = 0;
            lastSample = nowMs;
        }
        if (start >= 0 && lastSample >= 0 && moving) {
            long dt = Math.max(0, Math.min(nowMs - lastSample, 5000)); // a long gap isn't driving time
            movingMs += dt;
            distanceKm += kmh * dt / 3_600_000.0;
        }
        if (moving) {
            lastMoving = nowMs;
            max = Math.max(max, kmh);
        }
        lastSample = nowMs;
    }

    /** Average while moving (stops don't drag it down), rounded km/h; 0 before any movement. */
    public int average() {
        return movingMs <= 0 ? 0 : (int) Math.round(distanceKm / (movingMs / 3_600_000.0));
    }

    public int max() {
        return (int) Math.round(max);
    }

    /** Elapsed time since the trip began (stops included), in ms; 0 before any movement. */
    public long elapsedMs(long nowMs) {
        return start < 0 ? 0 : nowMs - start;
    }

    /** "m:ss" under an hour, "h:mm:ss" after. */
    public static String clock(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        String ss = (sec < 10 ? "0" : "") + sec;
        if (h > 0) {
            return h + ":" + (m < 10 ? "0" : "") + m + ":" + ss;
        }
        return m + ":" + ss;
    }
}
