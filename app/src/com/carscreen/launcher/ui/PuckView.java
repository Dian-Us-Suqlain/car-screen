package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;

import com.carscreen.launcher.core.NeonColor;

/**
 * The car marker on the map: a halo pulsing outward every 2 s in the speed colour and an arrow
 * pointing the way the car is heading. The page's frame loop ticks the pulse.
 */
public final class PuckView extends View {

    public static final int SIZE = 80;
    private static final long PULSE_MS = 2000;

    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private int color = 0xFF00E5FF;
    private float bearing;

    public PuckView(Context context) {
        super(context);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(2);
        edge.setStrokeJoin(Paint.Join.ROUND);
        float c = SIZE / 2f;
        // The design's arrow (M230 398 L246 436 L230 427 L214 436 Z), centred on its tip-to-base middle.
        shape.moveTo(c, c - 22);
        shape.lineTo(c + 16, c + 16);
        shape.lineTo(c, c + 7);
        shape.lineTo(c - 16, c + 16);
        shape.close();
    }

    public void setColors(int speedColor, int fill, int outline) {
        color = speedColor;
        arrow.setColor(fill);
        edge.setColor(outline);
        invalidate();
    }

    public void setBearing(float degrees) {
        bearing = degrees;
        invalidate();
    }

    /** Advance the pulse; called by the page's frame loop (30 fps). */
    public void tick() {
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float mid = SIZE / 2f;
        float f = (SystemClock.uptimeMillis() % PULSE_MS) / (float) PULSE_MS;
        float r = 14 * (0.6f + 1.8f * f);
        halo.setColor(NeonColor.withAlpha(color, (int) (230 * (1 - f))));
        c.drawCircle(mid, mid, r, halo);
        halo.setColor(NeonColor.withAlpha(color, 255));
        c.drawCircle(mid, mid, 9, halo);
        c.save();
        c.rotate(bearing, mid, mid);
        c.drawPath(shape, arrow);
        c.drawPath(shape, edge);
        c.restore();
    }
}
