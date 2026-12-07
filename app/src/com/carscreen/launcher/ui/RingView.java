package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.view.View;

/**
 * The dotted ring around the gauge. Drawn once in white into a GPU layer; the page spins it with
 * setRotation and tints it through the layer paint, so spinning costs no redraw.
 */
public final class RingView extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint layer = new Paint();
    private int color;

    public RingView(Context context) {
        super(context);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f);
        ring.setColor(0xFFFFFFFF);
        ring.setPathEffect(new DashPathEffect(new float[]{2, 12}, 0));
        setLayerType(LAYER_TYPE_HARDWARE, layer);
        setAlpha(0.45f);
    }

    public void setColor(int c) {
        if (c != color) {
            color = c;
            layer.setColorFilter(new PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN));
            setLayerPaint(layer);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float mid = getWidth() / 2f;
        c.drawCircle(mid, mid, 174, ring);
    }
}
