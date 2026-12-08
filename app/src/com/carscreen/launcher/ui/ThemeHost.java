package com.carscreen.launcher.ui;

import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;

import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.SunTimes;
import com.carscreen.launcher.core.ThemePhase;
import com.carscreen.launcher.core.ThemeSpec;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * Owns the live theme: works out the phase from today's sun at the car's position (or the fallback
 * city), and cross-fades every colour token to the new palette over 800 ms when the phase changes.
 * Views register as listeners and repaint from {@link #palette()} / {@link #accent()}.
 * Main thread only.
 */
public final class ThemeHost {

    public interface Listener {
        void onTheme(ThemeHost theme);
    }

    private static final long FADE_MS = 800;

    private final ThemeSpec spec;
    private final List<Listener> listeners = new ArrayList<>();
    private ThemePhase phase;
    private ThemePhase forced;
    private boolean nightMode;
    private ThemePhase sunPhase;
    private Palette from;
    private Palette to;
    private float t = 1f;
    private ValueAnimator anim;
    private double lat;
    private double lon;
    private boolean hasFix;
    private SunTimes sun;

    public ThemeHost(ThemeSpec spec) {
        this.spec = spec;
        this.lat = spec.cityLat;
        this.lon = spec.cityLon;
        recompute(false);
    }

    public ThemeSpec spec() {
        return spec;
    }

    public void addListener(Listener l) {
        listeners.add(l);
        l.onTheme(this);
    }

    /** A GPS fix moves the sun times to where the car actually is. */
    public void setLocation(double latitude, double longitude) {
        boolean moved = !hasFix || Math.abs(latitude - lat) > 0.05 || Math.abs(longitude - lon) > 0.05;
        lat = latitude;
        lon = longitude;
        hasFix = true;
        if (moved) {
            recompute(true);
        }
    }

    /** The phase the owner fixed, or null when the theme follows the sun. */
    public ThemePhase forced() {
        return forced;
    }

    /** Preview a phase (null = follow the sun again). */
    public void force(ThemePhase p) {
        forced = p;
        recompute(true);
    }

    /** Call every minute (TIME_TICK) and on resume. */
    public void recompute(boolean animate) {
        Calendar c = Calendar.getInstance();
        int utcOffset = TimeZone.getDefault().getOffset(c.getTimeInMillis()) / 60000;
        int doy = SunTimes.dayOfYear(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
        sun = SunTimes.compute(lat, lon, doy, utcOffset);
        int minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        sunPhase = ThemePhase.of(minute, sun);
        ThemePhase next = nightMode ? ThemePhase.NIGHT : forced != null ? forced : sunPhase;
        if (next == phase) {
            notifyListeners(); // the label's clock text may still change
            return;
        }
        Palette target = spec.palette(next);
        phase = next;
        if (!animate || to == null) {
            from = target;
            to = target;
            t = 1f;
            notifyListeners();
            return;
        }
        from = palette();
        to = target;
        t = 0f;
        if (anim != null) {
            anim.cancel();
        }
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(FADE_MS);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                t = (Float) a.getAnimatedValue();
                notifyListeners();
            }
        });
        anim.start();
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            l.onTheme(this);
        }
    }

    public ThemePhase phase() {
        return phase;
    }

    /** The sun's own phase, even in night mode or a preview. */
    public ThemePhase sunPhase() {
        return sunPhase;
    }

    /** Night mode (the Apps page's quick control): the Night palette over any preview, until turned off. */
    public void setNightMode(boolean on) {
        if (on != nightMode) {
            nightMode = on;
            recompute(true);
        }
    }

    public boolean nightMode() {
        return nightMode;
    }

    /** The colours to draw with right now (mid-fade while the phase changes). */
    public Palette palette() {
        return t >= 1f ? to : Palette.lerp(from, to, t);
    }

    public int color(int token) {
        return palette().get(token);
    }

    public boolean light() {
        return palette().light;
    }

    public ThemeSpec.Accent accentSpec() {
        return spec.accent();
    }

    public int accent() {
        ThemeSpec.Accent a = spec.accent();
        return t >= 1f ? a.primary(to.light) : NeonColor.lerp(a.primary(from.light), a.primary(to.light), t);
    }

    public int accent2() {
        ThemeSpec.Accent a = spec.accent();
        return t >= 1f ? a.secondary(to.light) : NeonColor.lerp(a.secondary(from.light), a.secondary(to.light), t);
    }

    public int speedColor(double kmh) {
        ThemeSpec.Accent a = spec.accent();
        return NeonColor.speedColor(a.hueLow, a.hueHigh, kmh, light());
    }

    /** e.g. "Auto · Night theme · sunrise 6:47 AM". */
    public String label() {
        StringBuilder b = new StringBuilder(nightMode ? "Night mode · " : forced != null ? "Preview · " : "Auto · ");
        b.append(phase.label()).append(" theme");
        if (sun != null && !sun.polarDay && !sun.polarNight) {
            boolean up = phase == ThemePhase.DAY || phase == ThemePhase.DAWN;
            b.append(" · ").append(up ? "sunset " : "sunrise ").append(ThemePhase.clock(up ? sun.set : sun.rise));
        }
        if (!hasFix && forced == null && !nightMode) {
            b.append(" (").append(spec.cityName.isEmpty() ? "default city" : spec.cityName).append(")");
        }
        return b.toString();
    }
}
