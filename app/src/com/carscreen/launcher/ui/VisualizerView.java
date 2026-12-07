package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import com.carscreen.launcher.core.Spectrum;

/**
 * The 64 mirrored bars of the Media page: each a 12 px pill up to 140 px tall, scaled about the
 * centre line by its level, with the design's accent2 → accent → accent2 gradient (the gradient
 * scales with the bar, as the demo's CSS transform does). The page sets levels and invalidates.
 */
public final class VisualizerView extends View {

    private static final float BAR_W = 12;
    private static final float BAR_H = 140;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint();
    private final RectF r = new RectF();
    private final float[] levels = new float[Spectrum.BARS];
    private int accent;
    private int accent2;

    public VisualizerView(Context context) {
        super(context);
        java.util.Arrays.fill(levels, Spectrum.FLOOR);
    }

    public void setColors(int accent, int accent2, int lineColor) {
        this.accent = accent;
        this.accent2 = accent2;
        line.setColor(lineColor);
        bar.setShader(null);
        invalidate();
    }

    /** Copies the levels in; returns true if anything visibly changed. */
    public boolean setLevels(float[] l) {
        boolean changed = false;
        for (int i = 0; i < levels.length; i++) {
            if (Math.abs(levels[i] - l[i]) > 0.002f) {
                changed = true;
            }
            levels[i] = l[i];
        }
        if (changed) {
            invalidate();
        }
        return changed;
    }

    @Override
    protected void onDraw(Canvas c) {
        float mid = getHeight() / 2f;
        if (bar.getShader() == null) {
            bar.setShader(new LinearGradient(0, mid - BAR_H / 2, 0, mid + BAR_H / 2,
                    new int[]{accent2, accent, accent, accent2}, new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, mid, getWidth(), mid + 1, line);
        float pad = 4;
        float step = (getWidth() - 2 * pad - BAR_W) / (Spectrum.BARS - 1);
        r.set(0, mid - BAR_H / 2, BAR_W, mid + BAR_H / 2);
        for (int i = 0; i < Spectrum.BARS; i++) {
            float x = pad + i * step;
            c.save();
            c.translate(x, 0);
            c.scale(1f, Math.max(Spectrum.FLOOR, levels[i]), BAR_W / 2, mid);
            c.drawRoundRect(r, 6, 6, bar);
            c.restore();
        }
    }
}
