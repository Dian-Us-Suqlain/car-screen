package com.carscreen.launcher.core;

/**
 * Turns raw GPS fixes into a calm speed for the gauge. A 3-fix moving average removes jitter; slow
 * crawl readings (< 3 km/h, or < 10 km/h with a poor fix) show 0 so the gauge doesn't wander while
 * parked; no fix for 4 s means "stale" and the speed falls to 0. Between fixes (about one a second)
 * {@link #displayAt} glides from the previous value to the new one, so the needle never jumps.
 */
public final class SpeedFilter {

    public static final double PARKED_KMH = 3;
    public static final double POOR_ACCURACY_M = 50;
    public static final double POOR_FIX_MIN_KMH = 10;
    public static final long STALE_MS = 4000;
    public static final long GLIDE_MS = 1000;

    private final double[] window = new double[3];
    private int count;
    private int next;
    private double target;
    private double from;
    private long targetTime = Long.MIN_VALUE;
    private long lastFix = Long.MIN_VALUE;

    /**
     * Feed one fix. hasSpeed=false (the GPS didn't report speed) counts as a fix with unknown speed
     * and keeps the last value.
     */
    public void onFix(double speedMs, boolean hasSpeed, double accuracyM, long timeMs) {
        double shown = displayAt(timeMs);
        lastFix = timeMs;
        if (!hasSpeed) {
            return;
        }
        double kmh = Math.max(0, speedMs * 3.6);
        if (kmh < PARKED_KMH || (accuracyM > POOR_ACCURACY_M && kmh < POOR_FIX_MIN_KMH)) {
            kmh = 0;
        }
        window[next] = kmh;
        next = (next + 1) % window.length;
        count = Math.min(window.length, count + 1);
        double sum = 0;
        for (int i = 0; i < count; i++) {
            sum += window[i];
        }
        double avg = sum / count;
        // A stop is shown at once rather than averaged down over three seconds.
        if (kmh == 0 && avg < PARKED_KMH * 2) {
            avg = 0;
            count = 0;
            next = 0; // restart the window, so the next average reads only fresh fixes
        }
        from = shown;
        target = avg;
        targetTime = timeMs;
    }

    /** No fix for STALE_MS. */
    public boolean isStale(long nowMs) {
        return lastFix == Long.MIN_VALUE || nowMs - lastFix > STALE_MS;
    }

    /** The latest filtered value (km/h), without gliding; 0 when stale. */
    public double target(long nowMs) {
        return isStale(nowMs) ? 0 : target;
    }

    /** The value to draw at nowMs: a linear glide over GLIDE_MS towards the latest target. */
    public double displayAt(long nowMs) {
        if (targetTime == Long.MIN_VALUE) {
            return 0;
        }
        if (isStale(nowMs)) {
            return 0;
        }
        double t = (nowMs - targetTime) / (double) GLIDE_MS;
        if (t >= 1) {
            return target;
        }
        if (t <= 0) {
            return from;
        }
        return from + (target - from) * t;
    }

    /** Speeding up: the latest reading is above where the gauge was when it arrived. */
    public boolean accelerating(long nowMs) {
        return !isStale(nowMs) && target > from + 0.5;
    }
}
