package com.carscreen.launcher.core;

/**
 * Estimates the gear of a manual car from road speed alone (there is no RPM signal). Bands come from
 * the theme: with {10, 30, 50, 86}, 1st is below 10 km/h, 2nd 10–30, 3rd 30–50, 4th 50–86, 5th
 * above. Up-shifts happen at the band edge; down-shifts only once the speed is `hysteresis` km/h
 * below it, so cruising at 25 doesn't flicker between 2nd and 3rd. 0 km/h is neutral.
 */
public final class GearEstimator {

    public static final int NEUTRAL = 0;
    /** How close (km/h) to the next band "SHIFT ↑" appears while accelerating. */
    public static final double HINT_KMH = 4;

    private final int[] bands;
    private final int hysteresis;
    private int gear = NEUTRAL;

    public GearEstimator(int[] bands, int hysteresis) {
        this.bands = bands.clone();
        this.hysteresis = hysteresis;
    }

    public int topGear() {
        return bands.length + 1;
    }

    /** The gear the speed falls in, ignoring history. */
    public int rawGear(double kmh) {
        if (kmh < 0.5) {
            return NEUTRAL;
        }
        int g = 1;
        for (int b : bands) {
            if (kmh >= b) {
                g++;
            }
        }
        return g;
    }

    private double lower(int g) {
        return g <= 1 ? 0 : bands[g - 2];
    }

    private double upper(int g) {
        return g >= topGear() ? Double.MAX_VALUE : bands[g - 1];
    }

    /** Updates and returns the gear for a new speed. */
    public int update(double kmh) {
        if (kmh < 0.5) {
            gear = NEUTRAL;
            return gear;
        }
        if (gear == NEUTRAL) {
            gear = rawGear(kmh);
            return gear;
        }
        while (gear < topGear() && kmh >= upper(gear)) {
            gear++;
        }
        while (gear > 1 && kmh < lower(gear) - hysteresis) {
            gear--;
        }
        return gear;
    }

    public int gear() {
        return gear;
    }

    /** "N", "1" … "5". */
    public static String label(int gear) {
        return gear == NEUTRAL ? "N" : String.valueOf(gear);
    }

    /** True when speeding up and within HINT_KMH of the next gear's band. */
    public boolean shiftHint(double kmh, boolean accelerating) {
        if (!accelerating || gear == NEUTRAL || gear >= topGear()) {
            return false;
        }
        double edge = upper(gear);
        return kmh < edge && edge - kmh <= HINT_KMH;
    }

    /** PARKED / CITY / CRUISE / HIGHWAY from the theme's two thresholds. */
    public static String mode(double kmh, int[] thresholds) {
        if (kmh < 0.5) {
            return "PARKED";
        }
        if (kmh < thresholds[0]) {
            return "CITY";
        }
        return kmh < thresholds[1] ? "CRUISE" : "HIGHWAY";
    }
}
