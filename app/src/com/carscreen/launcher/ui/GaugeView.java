package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Palette;

/**
 * The 360×360 speed gauge from the design: a 270° arc (r 150, 16 wide) whose colour follows speed,
 * a soft glow drawn as two wider translucent strokes (cheap on the GPU, unlike a blur), 33 ticks lit
 * up to the speed, 0–160 labels, the speed in Space Grotesk 96, KM/H and the mode chip. The dotted
 * ring around it is a separate {@link RingView} so spinning it never redraws the gauge.
 */
public final class GaugeView extends View {

    public static final int SIZE = 360;
    private static final float C = 180f;
    private static final float R = 150f;
    private static final float MAX_KMH = 160f;
    private static final float[][] LABELS = {{105, 255}, {82, 139}, {180, 74}, {278, 139}, {255, 255}};
    private static final String[] LABEL_TEXT = {"0", "40", "80", "120", "160"};

    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chipText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF(C - R, C - R, C + R, C + R);
    private final RectF chipRect = new RectF();
    private final float[] tickLines = new float[33 * 4];

    private double speed;
    private String speedText = "0";
    private String mode = "PARKED";
    private int color = 0xFF00E5FF;
    private int track;
    private int tickOff;
    private int text;
    private int muted;

    public GaugeView(Context context) {
        super(context);
        Typeface num = Fonts.grotesk(context.getAssets(), 600);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        tick.setStrokeWidth(2f);
        tick.setStrokeCap(Paint.Cap.ROUND);
        label.setTypeface(Fonts.grotesk(context.getAssets(), 500));
        label.setTextSize(13);
        label.setTextAlign(Paint.Align.CENTER);
        big.setTypeface(num);
        big.setTextSize(96);
        big.setTextAlign(Paint.Align.CENTER);
        big.setLetterSpacing(-0.03f);
        unit.setTypeface(Fonts.inter(context.getAssets(), 400));
        unit.setTextSize(14);
        unit.setLetterSpacing(0.18f);
        unit.setTextAlign(Paint.Align.CENTER);
        chip.setStyle(Paint.Style.STROKE);
        chip.setStrokeWidth(1f);
        chipText.setTypeface(Fonts.inter(context.getAssets(), 600));
        chipText.setTextSize(12);
        chipText.setLetterSpacing(0.16f);
        chipText.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i <= 32; i++) {
            double a = Math.toRadians(135 + 270.0 * i / 32);
            float r1 = i % 4 == 0 ? 118 : 124;
            tickLines[i * 4] = (float) (C + r1 * Math.cos(a));
            tickLines[i * 4 + 1] = (float) (C + r1 * Math.sin(a));
            tickLines[i * 4 + 2] = (float) (C + 134 * Math.cos(a));
            tickLines[i * 4 + 3] = (float) (C + 134 * Math.sin(a));
        }
    }

    public void setTheme(ThemeHost t) {
        track = t.color(Palette.SURFACE2);
        tickOff = t.color(Palette.TICK_OFF);
        text = t.color(Palette.TEXT);
        muted = t.color(Palette.MUTED);
        label.setColor(t.color(Palette.GAUGE_LABEL));
        invalidate();
    }

    /** Speed (km/h, fractional while gliding), its colour, and the mode text. */
    public void setSpeed(double kmh, int speedColor, String modeText) {
        String s = String.valueOf((int) Math.round(kmh));
        boolean changed = Math.abs(kmh - speed) > 0.05 || speedColor != color || !s.equals(speedText) || !modeText.equals(mode);
        speed = kmh;
        speedText = s;
        color = speedColor;
        mode = modeText;
        if (changed) {
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        // Track, glow and value arc.
        arc.setColor(track);
        arc.setStrokeWidth(16);
        c.drawArc(oval, 135, 270, false, arc);
        float sweep = (float) (270 * Math.min(speed, MAX_KMH) / MAX_KMH);
        if (sweep > 0.5f) {
            arc.setColor(NeonColor.withAlpha(color, 38));
            arc.setStrokeWidth(36);
            c.drawArc(oval, 135, sweep, false, arc);
            arc.setColor(NeonColor.withAlpha(color, 64));
            arc.setStrokeWidth(26);
            c.drawArc(oval, 135, sweep, false, arc);
            arc.setColor(color);
            arc.setStrokeWidth(16);
            c.drawArc(oval, 135, sweep, false, arc);
        }

        // Ticks: lit up to the speed in 5 km/h steps.
        int lit = (int) Math.floor(speed / 5);
        for (int i = 0; i <= 32; i++) {
            tick.setColor(i <= lit ? color : tickOff);
            c.drawLine(tickLines[i * 4], tickLines[i * 4 + 1], tickLines[i * 4 + 2], tickLines[i * 4 + 3], tick);
        }
        for (int i = 0; i < LABELS.length; i++) {
            c.drawText(LABEL_TEXT[i], LABELS[i][0], LABELS[i][1] + 4.5f, label);
        }

        // Speed, unit and mode chip, stacked around the centre as in the design.
        big.setColor(text);
        c.drawText(speedText, C, 176, big);
        unit.setColor(muted);
        c.drawText("KM/H", C + 1.2f, 203, unit);
        float w = chipText.measureText(mode) + 24;
        chipRect.set(C - w / 2, 221, C + w / 2, 245);
        chip.setColor(color);
        c.drawRoundRect(chipRect, 12, 12, chip);
        chipText.setColor(color);
        c.drawText(mode, C + 1f, 237.5f, chipText);
    }
}
