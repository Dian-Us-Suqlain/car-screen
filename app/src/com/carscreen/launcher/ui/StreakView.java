package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Light streaks rushing past behind the gauge, built to cost almost nothing per frame: the strip
 * (12 fixed pseudo-random streaks from the design's seed, repeated twice across a double-width
 * view) is drawn once, in white, into a GPU layer. Motion is then just translationX, strength is
 * the view's alpha, and the speed colour is a colour filter on the layer, so nothing is redrawn
 * while driving. The parent clips it and fades its edges.
 */
public final class StreakView extends View {

    private static final int COUNT = 12;
    private final float[] sx = new float[COUNT];
    private final float[] sy = new float[COUNT];
    private final float[] sw = new float[COUNT];
    private final float[] so = new float[COUNT];
    private final Bitmap gradient;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint layer = new Paint();
    private final RectF dst = new RectF();
    private final int repeat;
    private int color;

    /** repeatWidth: the visible width; the view itself is twice as wide. */
    public StreakView(Context context, int repeatWidth) {
        super(context);
        this.repeat = repeatWidth;
        long seed = 7;
        for (int i = 0; i < COUNT; i++) {
            seed = (seed * 9301 + 49297) % 233280;
            sx[i] = seed / 233280f * 48f;
            seed = (seed * 9301 + 49297) % 233280;
            sy[i] = 10 + seed / 233280f * 450f;
            seed = (seed * 9301 + 49297) % 233280;
            sw[i] = 60 + seed / 233280f * 180f;
            seed = (seed * 9301 + 49297) % 233280;
            so[i] = 0.25f + seed / 233280f * 0.6f;
        }
        gradient = Bitmap.createBitmap(256, 2, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(gradient);
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 256, 0, 0x00FFFFFF, 0xFFFFFFFF, Shader.TileMode.CLAMP));
        g.drawRect(0, 0, 256, 2, p);
        setLayerType(LAYER_TYPE_HARDWARE, layer);
        setAlpha(0f);
    }

    /** Scroll position; one unit = one full repeat. */
    public void setOffset(float f) {
        float frac = f - (float) Math.floor(f);
        setTranslationX(-frac * repeat);
    }

    /** Strength 0..1 (0 when parked) and the speed colour; neither redraws the streaks. */
    public void setLevel(float level, int speedColor) {
        setAlpha(level);
        if (speedColor != color) {
            color = speedColor;
            layer.setColorFilter(new PorterDuffColorFilter(speedColor, PorterDuff.Mode.SRC_IN));
            setLayerPaint(layer);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        // The design's pattern repeats every `repeat` px (its 200% strip with a copy at +50%). Draw
        // it at −1, 0 and +1 repeats so streaks crossing a seam continue, and translating by one
        // repeat loops seamlessly.
        for (int k = -1; k <= 1; k++) {
            for (int i = 0; i < COUNT; i++) {
                float left = k * repeat + sx[i] / 100f * 2f * repeat;
                paint.setAlpha((int) (255 * so[i]));
                dst.set(left, sy[i], left + sw[i], sy[i] + 2);
                c.drawBitmap(gradient, null, dst, paint);
            }
        }
    }
}
