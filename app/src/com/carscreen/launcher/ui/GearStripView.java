package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import com.carscreen.launcher.core.GearEstimator;
import com.carscreen.launcher.core.Palette;

/**
 * "GEAR · EST  N 1 2 3 4 5  SHIFT ↑": the estimated gear lit in the speed colour, and a shift hint
 * that fades in near the next band while accelerating. Fixed 382×50 design px.
 */
public final class GearStripView extends View {

    public static final int W = 382;
    public static final int H = 50;
    private static final float CHIP_W = 34;
    private static final float CHIP_H = 36;
    private static final float GAP = 4;

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint active = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint num = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int gears = 6;
    private int gear;
    private float hintAlpha;
    private int color;
    private int muted;
    private int onAccent;

    public GearStripView(Context context) {
        super(context);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(1);
        small.setTypeface(Fonts.inter(context.getAssets(), 400));
        small.setTextSize(11);
        small.setLetterSpacing(0.12f);
        num.setTypeface(Fonts.grotesk(context.getAssets(), 600));
        num.setTextSize(17);
        num.setTextAlign(Paint.Align.CENTER);
        hint.setTypeface(Fonts.inter(context.getAssets(), 700));
        hint.setTextSize(11);
        hint.setLetterSpacing(0.1f);
        hint.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Estimated gear");
    }

    public void setTheme(ThemeHost t) {
        bg.setColor(t.color(Palette.SURFACE));
        border.setColor(t.color(Palette.LINE));
        muted = t.color(Palette.MUTED);
        onAccent = t.color(Palette.ON_ACCENT);
        small.setColor(muted);
        invalidate();
    }

    public void setGearCount(int topGear) {
        gears = topGear + 1;
    }

    /** hintTarget 0 or 1; the strip eases towards it each frame. */
    public void setState(int g, boolean showHint, int speedColor) {
        float target = showHint ? 1f : 0f;
        float a = hintAlpha + (target - hintAlpha) * 0.2f;
        if (Math.abs(target - a) < 0.02f) {
            a = target;
        }
        if (g != gear || speedColor != color || a != hintAlpha) {
            gear = g;
            color = speedColor;
            hintAlpha = a;
            setContentDescription("Estimated gear " + GearEstimator.label(g));
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        r.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
        c.drawRoundRect(r, 18, 18, bg);
        c.drawRoundRect(r, 18, 18, border);
        float x = 14;
        float cy = h / 2;
        c.drawText("GEAR · EST", x, cy + 4, small);
        x += small.measureText("GEAR · EST") + 12;
        for (int i = 0; i < gears; i++) {
            boolean on = i == gear;
            r.set(x, cy - CHIP_H / 2, x + CHIP_W, cy + CHIP_H / 2);
            if (on) {
                active.setColor(color);
                c.drawRoundRect(r, 10, 10, active);
            }
            num.setColor(on ? onAccent : muted);
            c.drawText(GearEstimator.label(i), x + CHIP_W / 2, cy + 6, num);
            x += CHIP_W + GAP;
        }
        if (hintAlpha > 0) {
            hint.setColor(color);
            hint.setAlpha((int) (255 * hintAlpha));
            c.drawText("SHIFT ↑", (x + w - 8) / 2, cy + 4, hint);
        }
    }
}
