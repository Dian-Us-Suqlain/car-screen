package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** Small builders shared by the pages: absolute placement, text in design px, cards and pills. */
public final class Views {

    private Views() {
    }

    public static FrameLayout.LayoutParams at(int x, int y, int w, int h) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.leftMargin = x;
        p.topMargin = y;
        return p;
    }

    public static LinearLayout.LayoutParams margins(int left, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.leftMargin = left;
        p.topMargin = top;
        return p;
    }

    public static TextView text(Context c, int px, Typeface tf) {
        TextView t = new TextView(c);
        t.setTypeface(tf);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setIncludeFontPadding(false);
        return t;
    }

    public static TextView label(Context c, String s) {
        TextView t = text(c, 12, Fonts.inter(c.getAssets(), 600));
        t.setLetterSpacing(0.14f);
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    public static TextClock textClock(Context c, String f12, String f24, int px, Typeface tf) {
        TextClock t = new TextClock(c);
        t.setFormat12Hour(f12);
        t.setFormat24Hour(f24);
        t.setTypeface(tf);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        return t;
    }

    public static GradientDrawable card(int fill, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(1, stroke);
        d.setCornerRadius(radius);
        return d;
    }

    public static GradientDrawable round(int fill, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        return d;
    }

    public static android.graphics.drawable.Drawable sized(android.graphics.drawable.Drawable d, int px) {
        if (d != null) {
            d.setBounds(0, 0, px, px);
        }
        return d;
    }
}
