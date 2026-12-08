package com.carscreen.launcher.core;

import java.util.Locale;

/**
 * The station the unit's radio (iMotor {@code com.imotor.fmam}) is tuned to when it's opened from the
 * launcher, parsed from theme.json's {@code "radioDefault"}: "FM 106.2" (MHz) or "AM 999" (kHz).
 *
 * <p>The radio takes a tune command as the broadcast {@link #ACTION} to {@link #PACKAGE} with the extras
 * {@code action} ("play"), {@code type} ("FM"/"AM") and {@code frequency}, an int in <b>kHz</b>: 106.2 MHz
 * is 106200 (it divides by 10 into its own 10 kHz units; 10620 would land on 1062, off the band). Found on
 * the unit on 2026-12-08: the radio's SpeechBroadcastReceiver hands it to RadioService.cmdByVoice, which
 * switches band, tunes, takes audio focus and opens its screen. So it's only ever sent on a deliberate open.
 */
public final class RadioTune {

    public static final String PACKAGE = "com.imotor.fmam";
    public static final String ACTION = "com.imotor.radio.data";
    public static final String EXTRA_ACTION = "action";
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_FREQUENCY = "frequency";
    public static final String PLAY = "play";

    public static final int FM_MIN_KHZ = 87500;
    public static final int FM_MAX_KHZ = 108000;
    public static final int AM_MIN_KHZ = 522;
    public static final int AM_MAX_KHZ = 1620;

    /** "FM" or "AM". */
    public final String band;
    public final int khz;

    private RadioTune(String band, int khz) {
        this.band = band;
        this.khz = khz;
    }

    /** "FM 106.2" / "AM 999" (any case, any spacing); null when empty, junk or off the band. */
    public static RadioTune parse(String s) {
        if (s == null) {
            return null;
        }
        String[] parts = s.trim().split("\\s+");
        if (parts.length != 2) {
            return null;
        }
        String band = parts[0].toUpperCase(Locale.ROOT);
        double value;
        try {
            value = Double.parseDouble(parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return null;
        }
        if ("FM".equals(band)) {
            long khz = Math.round(value * 100) * 10; // MHz to kHz on the 10 kHz grid
            return khz >= FM_MIN_KHZ && khz <= FM_MAX_KHZ ? new RadioTune(band, (int) khz) : null;
        }
        if ("AM".equals(band)) {
            long khz = Math.round(value);
            return khz >= AM_MIN_KHZ && khz <= AM_MAX_KHZ ? new RadioTune(band, (int) khz) : null;
        }
        return null;
    }

    /** "FM 106.2" / "AM 999". */
    @Override
    public String toString() {
        return "FM".equals(band)
                ? String.format(Locale.US, "FM %.1f", khz / 1000.0)
                : "AM " + khz;
    }
}
