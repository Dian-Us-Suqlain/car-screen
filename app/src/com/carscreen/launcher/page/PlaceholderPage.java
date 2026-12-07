package com.carscreen.launcher.page;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.carscreen.launcher.core.Palette;
import com.carscreen.launcher.ui.Fonts;
import com.carscreen.launcher.ui.ThemeHost;

/**
 * Phase-1 stand-in for the Drive and Media pages: the page title, the live clock, the date and the
 * theme phase line, in the new type and colours. Replaced by the real pages in phases 2 and 3.
 * All sizes are design pixels (DesignFrame scales them).
 */
public final class PlaceholderPage extends FrameLayout implements ThemeHost.Listener {

    private final TextView title;
    private final TextClock time;
    private final TextClock ampm;
    private final TextClock date;
    private final TextView phase;
    private final TextView note;
    private final GradientDrawable card = new GradientDrawable();
    private final boolean home;

    public PlaceholderPage(Context context, String pageTitle, String comingNote, boolean home) {
        super(context);
        this.home = home;
        setPadding(28, 28, 28, 28);

        title = text(context, 30, Fonts.grotesk(context.getAssets(), 600));
        title.setText(pageTitle);

        time = new TextClock(context);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("H:mm");
        time.setTypeface(Fonts.grotesk(context.getAssets(), 600));
        time.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, home ? 80 : 24);
        time.setIncludeFontPadding(false);
        time.setLetterSpacing(home ? -0.03f : 0f);

        ampm = new TextClock(context);
        ampm.setFormat12Hour("a");
        ampm.setFormat24Hour("");
        ampm.setTypeface(Fonts.grotesk(context.getAssets(), 500));
        ampm.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, home ? 22 : 24);
        ampm.setMinWidth(home ? 40 : 44); // room for "PM": TextClock is measured before its first tick

        date = new TextClock(context);
        date.setFormat12Hour("EEEE d MMMM");
        date.setFormat24Hour("EEEE d MMMM");
        date.setTypeface(Fonts.inter(context.getAssets(), 400));
        date.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 16);

        phase = text(context, 13, Fonts.inter(context.getAssets(), 400));
        note = text(context, 15, Fonts.inter(context.getAssets(), 500));
        note.setText(comingNote);
        note.setGravity(Gravity.CENTER);
        note.setPadding(28, 22, 28, 22);
        card.setCornerRadius(24);
        note.setBackground(card);

        for (TextView v : new TextView[]{title, time, ampm, date, phase}) {
            v.setSingleLine(true); // TextClock can be measured before its text is set and wrap "PM"
        }
        LinearLayout clockRow = new LinearLayout(context);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setGravity(Gravity.BOTTOM);
        clockRow.addView(time);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2);
        ap.leftMargin = 8;
        ap.bottomMargin = home ? 4 : 0;
        clockRow.addView(ampm, ap);

        if (home) {
            LinearLayout col = new LinearLayout(context);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(clockRow);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
            dp.topMargin = 12;
            col.addView(date, dp);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.topMargin = 10;
            col.addView(phase, pp);
            addView(col, new LayoutParams(330, -2, Gravity.TOP | Gravity.END)); // the design's 330 px right column
            addView(title, new LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        } else {
            addView(title, new LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
            addView(clockRow, new LayoutParams(-2, -2, Gravity.TOP | Gravity.END));
            LayoutParams pp = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            pp.topMargin = 50;
            addView(phase, pp);
        }
        addView(note, new LayoutParams(-2, -2, Gravity.CENTER));
    }

    private static TextView text(Context c, int px, android.graphics.Typeface tf) {
        TextView t = new TextView(c);
        t.setTypeface(tf);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        t.setIncludeFontPadding(false);
        return t;
    }

    @Override
    public void onTheme(ThemeHost t) {
        int text = t.color(Palette.TEXT);
        int muted = t.color(Palette.MUTED);
        title.setTextColor(home ? t.accent() : text);
        time.setTextColor(home ? text : muted);
        ampm.setTextColor(muted);
        date.setTextColor(muted);
        phase.setText(t.label());
        phase.setTextColor(muted);
        note.setTextColor(t.color(Palette.SOFT));
        card.setColor(t.color(Palette.SURFACE));
        card.setStroke(1, t.color(Palette.LINE));
    }
}
