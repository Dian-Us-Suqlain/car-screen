package com.carscreen.launcher.core;

import java.util.EnumMap;
import java.util.Map;

/**
 * What the launcher's window brightness should be, from the quick controls and the sun.
 *
 * This unit's vendor layer ignores the brightness setting ordinary apps may write (checked on the
 * unit: screen_brightness changes, the backlight doesn't; only the system-only float key moves it).
 * So the launcher sets its own window brightness instead: it holds while the launcher is on screen,
 * and other apps keep the system brightness.
 *
 * Inputs: a manual level from the slider, an optional level per sun phase (theme.json
 * brightnessByPhase), night mode and screen off. Night mode lasts until the next morning (see
 * {@link #onSunPhase}).
 */
public final class ScreenLight {
    /** Night mode never goes brighter than this. */
    public static final float NIGHT_CAP = 0.25f;
    /** "Screen off": the dimmest the backlight goes, under a black overlay. */
    public static final float OFF = 0.01f;
    /** The slider's lowest level, so the screen can't be dimmed to unreadable by accident. */
    public static final float MIN_MANUAL = 0.10f;
    /** No override: follow the system brightness. */
    public static final float SYSTEM = -1f;

    private final Map<ThemePhase, Integer> auto = new EnumMap<>(ThemePhase.class);
    private ThemePhase sunPhase;
    private float manual = SYSTEM;
    private boolean night;
    private long nightDay;
    private boolean sawDark;
    private boolean off;

    public ScreenLight(Map<ThemePhase, Integer> brightnessByPhase) {
        if (brightnessByPhase != null) {
            auto.putAll(brightnessByPhase);
        }
    }

    /**
     * The sun's own phase (not a preview) on local calendar day {@code day}. A new phase with an auto
     * level replaces the manual one. Returns true when this ends night mode: it is morning (dawn or
     * day) after a dark phase, or on a later day than night mode was turned on. The day matters
     * because the launcher only sees phases while it is on screen, and may miss the whole evening.
     */
    public boolean onSunPhase(ThemePhase phase, long day) {
        boolean changed = phase != sunPhase;
        sunPhase = phase;
        if (changed && phase != null && auto.containsKey(phase)) {
            manual = SYSTEM;
        }
        if (!night || phase == null) {
            return false;
        }
        if (phase == ThemePhase.NIGHT || phase == ThemePhase.DUSK) {
            sawDark = true;
            return false;
        }
        if (sawDark || day != nightDay) {
            night = false;
            sawDark = false;
            return true;
        }
        return false;
    }

    public void setManual(float level) {
        manual = Math.max(MIN_MANUAL, Math.min(1f, level));
    }

    /** Back to the automatic level (the phase's level from theme.json, else the system's). */
    public void clearManual() {
        manual = -1f;
    }

    /** The level the owner set (0.10..1), or -1 when it's automatic. */
    public float manual() {
        return manual;
    }

    /** @param day the local calendar day it was turned on (night mode lasts until the next morning) */
    public void setNight(boolean on, long day) {
        night = on;
        nightDay = day;
        sawDark = on && (sunPhase == ThemePhase.NIGHT || sunPhase == ThemePhase.DUSK);
    }

    public boolean night() {
        return night;
    }

    public void setOff(boolean screenOff) {
        off = screenOff;
    }

    public boolean off() {
        return off;
    }

    /** The level before night mode or screen off: manual, else this phase's auto level, else SYSTEM. */
    public float base() {
        if (manual >= 0) {
            return manual;
        }
        Integer a = sunPhase == null ? null : auto.get(sunPhase);
        return a == null ? SYSTEM : a / 100f;
    }

    /**
     * The window brightness to apply (0..1), or SYSTEM to leave it to the system.
     *
     * @param system the system brightness now (0..1), so night mode never makes a dim screen brighter
     */
    public float window(float system) {
        if (off) {
            return OFF;
        }
        float b = base();
        if (!night) {
            return b;
        }
        if (b < 0) {
            return system <= NIGHT_CAP ? SYSTEM : NIGHT_CAP;
        }
        return Math.min(b, NIGHT_CAP);
    }
}
