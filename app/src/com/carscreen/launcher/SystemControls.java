package com.carscreen.launcher;

import android.app.Activity;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.core.ScreenLight;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.ThemeHost;

import java.util.ArrayList;
import java.util.List;

/**
 * The Apps page's brightness, night mode and screen-off controls. Brightness is the launcher's own
 * window brightness (see {@link ScreenLight} for why), so it applies while the launcher is on screen.
 */
public final class SystemControls implements ThemeHost.Listener {

    public interface Listener {
        void onControls(SystemControls c);
    }

    private final Activity activity;
    private final ThemeHost theme;
    private final ScreenLight light;
    private final TextView offOverlay;
    private final List<Listener> listeners = new ArrayList<>();
    private float applied = Float.NaN;

    public SystemControls(Activity activity, ThemeHost theme) {
        this.activity = activity;
        this.theme = theme;
        this.light = new ScreenLight(theme.spec().brightnessByPhase);

        offOverlay = new TextView(activity);
        offOverlay.setBackgroundColor(0xFF000000);
        offOverlay.setGravity(Gravity.CENTER);
        offOverlay.setTypeface(Fonts.inter(activity.getAssets(), 500));
        offOverlay.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 15);
        offOverlay.setLetterSpacing(0.04f);
        offOverlay.setText("Screen off · tap to wake");
        offOverlay.setContentDescription("Screen off. Tap to wake.");
        offOverlay.setVisibility(View.GONE);
        offOverlay.setClickable(true); // swallows the tap so it doesn't reach the page underneath
        offOverlay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                wake();
            }
        });
    }

    /** The full-screen black layer for "Screen off"; MainActivity puts it above everything. */
    public View offOverlay() {
        return offOverlay;
    }

    public void addListener(Listener l) {
        listeners.add(l);
        l.onControls(this);
    }

    @Override
    public void onTheme(ThemeHost t) {
        offOverlay.setTextColor(t.color(Palette.MUTED));
        boolean morning = light.onSunPhase(t.sunPhase(), today());
        if (apply() || morning) {
            notifyListeners(); // an auto level or the morning changed what the slider and tiles show
        }
        if (morning) {
            t.setNightMode(false); // re-enters onTheme with the sun's palette
        }
    }

    /** The local calendar day, as a day count. */
    private static long today() {
        long now = System.currentTimeMillis();
        return (now + java.util.TimeZone.getDefault().getOffset(now)) / 86_400_000L;
    }

    /** 0..1 for the slider: the launcher's own level, else the system's. */
    public float brightness() {
        float b = light.base();
        return b >= 0 ? b : systemBrightness();
    }

    public void setBrightness(float level) {
        light.setManual(level);
        apply();
        notifyListeners();
    }

    /** Back to the automatic level (the phone remote's "Auto"). */
    public void clearBrightness() {
        light.clearManual();
        apply();
        notifyListeners();
    }

    /** The launcher level the owner set, as a percentage, or null when it's automatic. */
    public Integer manualBrightness() {
        float m = light.manual();
        return m < 0 ? null : Math.round(m * 100);
    }

    public void setNight(boolean on) {
        if (on != light.night()) {
            toggleNight();
        }
    }

    public boolean night() {
        return light.night();
    }

    public void toggleNight() {
        boolean on = !light.night();
        light.setNight(on, today());
        theme.setNightMode(on); // a preview set separately (EXTRA_THEME) survives night mode going off
        apply();
        notifyListeners();
    }

    public boolean screenOff() {
        return light.off();
    }

    public void turnScreenOff() {
        light.setOff(true);
        offOverlay.setVisibility(View.VISIBLE);
        apply();
        notifyListeners();
    }

    /** Ends "Screen off" (a tap, Home, or the launcher leaving the screen). */
    public void wake() {
        if (!light.off()) {
            return;
        }
        light.setOff(false);
        offOverlay.setVisibility(View.GONE);
        apply();
        notifyListeners();
    }

    /** Sets the window brightness; true when it changed. */
    private boolean apply() {
        float w = light.window(systemBrightness());
        if (w == applied) {
            return false;
        }
        applied = w;
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        lp.screenBrightness = w < 0 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : w;
        activity.getWindow().setAttributes(lp);
        return true;
    }

    /** Android 11 keeps the real level in the float key; older units only have the 0..255 one. */
    private float systemBrightness() {
        android.content.ContentResolver cr = activity.getContentResolver();
        try {
            float f = Settings.System.getFloat(cr, "screen_brightness_float");
            if (f >= 0f && f <= 1f) {
                return f;
            }
        } catch (Settings.SettingNotFoundException ignored) {
        }
        return Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f;
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            l.onControls(this);
        }
    }
}
