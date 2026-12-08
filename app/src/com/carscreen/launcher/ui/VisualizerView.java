package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import com.carscreen.launcher.core.NeonColor;
import com.carscreen.launcher.core.Spectrum;
import com.carscreen.launcher.core.VizGeometry;
import com.carscreen.launcher.core.VizGeometry.Style;

/**
 * The Media page visualiser, in four styles over the same 64 levels:
 * <ul>
 * <li>Bars: 64 mirrored 12 px pills up to 140 px tall, scaled about the centre line, with the design's
 * accent2 → accent → accent2 gradient (it scales with the bar, as the demo's CSS transform does);</li>
 * <li>Wave: a smooth line through the levels, mirrored about the centre line, drawn as short capsules;</li>
 * <li>Droplets: a dot per band above and below the line, with a falling peak dot;</li>
 * <li>Pulse: bars standing out from a flattened ring (a lens) that breathes with the bass.</li>
 * </ul>
 * The page sets levels; the view only redraws when something moved. Nothing is allocated in onDraw.
 */
public final class VisualizerView extends View {

    private static final float BAR_W = 12;
    private static final float BAR_H = 140;
    private static final float PAD = 4;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint();
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint peak = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    /** Wave and Pulse: a solid colour per capsule, blended across the width. */
    private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Curve samples between each pair of wave points; each sample pair is one capsule. */
    private static final int WAVE_STEPS = 2;
    private static final float WAVE_W = 4f;
    private final float[] levels = new float[Spectrum.BARS];
    private final float[] points = new float[2 * Spectrum.BARS];
    private final float[] wave = new float[2 * VizGeometry.wavePolylineFloats(Spectrum.BARS, WAVE_STEPS)];
    private final RectF capsule = new RectF();
    private final float[] seg = new float[4];
    private final VizGeometry.PeakHold peaks = new VizGeometry.PeakHold(Spectrum.BARS);
    private Style style = Style.BARS;
    private int accent;
    private int accent2;
    private int shaderW = -1;

    public VisualizerView(Context context) {
        super(context);
        java.util.Arrays.fill(levels, Spectrum.FLOOR);
        peak.setAlpha(150);
    }

    public void setColors(int accent, int accent2, int lineColor) {
        this.accent = accent;
        this.accent2 = accent2;
        line.setColor(lineColor);
        bar.setShader(null);
        shaderW = -1;
        invalidate();
    }

    public void setStyle(Style s) {
        if (s == Style.DROPLETS && style != Style.DROPLETS) {
            peaks.reset(levels); // peaks aren't tracked in other styles: start from the live levels
        }
        style = s;
        invalidate();
    }

    public Style style() {
        return style;
    }

    /** Copies the levels in; returns true if anything visibly changed (falling droplet peaks count). */
    public boolean setLevels(float[] l) {
        boolean changed = false;
        for (int i = 0; i < levels.length; i++) {
            if (Math.abs(levels[i] - l[i]) > 0.002f) {
                changed = true;
            }
            levels[i] = l[i];
        }
        if (style == Style.DROPLETS && peaks.update(levels, SystemClock.uptimeMillis())) {
            changed = true;
        }
        if (changed) {
            invalidate();
        }
        return changed;
    }

    @Override
    protected void onDraw(Canvas c) {
        float mid = getHeight() / 2f;
        ensureShaders(mid);
        c.drawRect(0, mid, getWidth(), mid + 1, line);
        switch (style) {
            case WAVE:
                drawWave(c, mid);
                break;
            case DROPLETS:
                drawDroplets(c, mid);
                break;
            case PULSE:
                drawPulse(c, mid);
                break;
            default:
                drawBars(c, mid);
        }
    }

    /** Gradients are made once per size and colour change, never per frame. */
    private void ensureShaders(float mid) {
        if (bar.getShader() == null) {
            bar.setShader(new LinearGradient(0, mid - BAR_H / 2, 0, mid + BAR_H / 2,
                    new int[]{accent2, accent, accent, accent2}, new float[]{0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        }
        if (shaderW != getWidth()) {
            shaderW = getWidth();
            Shader across = new LinearGradient(0, 0, shaderW, 0,
                    new int[]{accent2, accent, accent2}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            dot.setShader(across);
            peak.setShader(across);
        }
    }

    private void drawBars(Canvas c, float mid) {
        float step = (getWidth() - 2 * PAD - BAR_W) / (Spectrum.BARS - 1);
        r.set(0, mid - BAR_H / 2, BAR_W, mid + BAR_H / 2);
        for (int i = 0; i < Spectrum.BARS; i++) {
            float x = PAD + i * step;
            c.save();
            c.translate(x, 0);
            c.scale(1f, Math.max(Spectrum.FLOOR, levels[i]), BAR_W / 2, mid);
            c.drawRoundRect(r, 6, 6, bar);
            c.restore();
        }
    }

    // Every style draws only rounded rects, the shape this GPU draws cheaply (as Bars does). Measured on the
    // unit (RK3326) on 2026-12-08, janky frames against Bars' ~10%: thick anti-aliased lines as Paths, Wave
    // 68% and Pulse 39%; with drawLines, 100%; ~1500 round points with a glow, 100%. As a few hundred
    // rounded rects (capsules for Wave, rotated bars for Pulse), each style is within a few points of Bars.

    private void drawWave(Canvas c, float mid) {
        VizGeometry.wavePoints(levels, PAD + 6, getWidth() - PAD - 6, mid, BAR_H / 2, points);
        int half = VizGeometry.wavePolyline(points, WAVE_STEPS, mid, false, wave, 0);
        int end = VizGeometry.wavePolyline(points, WAVE_STEPS, mid, true, wave, half);
        float w = getWidth();
        for (int k = 2; k < end; k += 2) {
            if (k == half) {
                continue; // the lower half starts here: don't join it to the end of the upper half
            }
            float x0 = wave[k - 2];
            float y0 = wave[k - 1];
            float dx = wave[k] - x0;
            float dy = wave[k + 1] - y0;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            // A capsule per segment, coloured across the width (a shader would turn with each segment).
            solid.setColor(NeonColor.lerp(accent, accent2, Math.abs(2f * x0 / w - 1f)));
            capsule.set(-WAVE_W / 2, -WAVE_W / 2, WAVE_W / 2, len + WAVE_W / 2);
            c.save();
            c.translate(x0, y0);
            c.rotate((float) Math.toDegrees(Math.atan2(-dx, dy)));
            c.drawRoundRect(capsule, WAVE_W / 2, WAVE_W / 2, solid);
            c.restore();
        }
    }

    private void drawDroplets(Canvas c, float mid) {
        float half = BAR_H / 2;
        float step = (getWidth() - 2 * PAD - BAR_W) / (Spectrum.BARS - 1);
        for (int i = 0; i < Spectrum.BARS; i++) {
            float x = PAD + BAR_W / 2 + i * step;
            float h = Math.max(Spectrum.FLOOR, levels[i]) * half;
            // Dots as round rects, the shape this GPU draws cheapest (the gradient shader stays put: no transform).
            c.drawRoundRect(x - 5, mid - h - 5, x + 5, mid - h + 5, 5, 5, dot);
            c.drawRoundRect(x - 5, mid + h - 5, x + 5, mid + h + 5, 5, 5, dot);
            float ph = Math.min(1f, peaks.peaks[i]) * half;
            if (ph > h + 6) {
                c.drawRoundRect(x - 3, mid - ph - 3, x + 3, mid - ph + 3, 3, 3, peak);
                c.drawRoundRect(x - 3, mid + ph - 3, x + 3, mid + ph + 3, 3, 3, peak);
            }
        }
    }

    private void drawPulse(Canvas c, float mid) {
        float bass = 0;
        for (int i = 0; i < 8; i++) {
            bass += levels[i];
        }
        bass /= 8;
        float breathe = 1f + 0.12f * Math.min(1f, bass);
        float rx = getWidth() * 0.30f * breathe;
        float ry = 22f * breathe;
        float cx = getWidth() / 2f;
        float maxLen = mid - ry - 4;
        for (int i = 0; i < Spectrum.BARS; i++) {
            float len = 4 + Math.max(Spectrum.FLOOR, levels[i]) * (maxLen - 4);
            // A shader would turn with each bar, so the gradient is a solid colour per bar across the width.
            float t = Math.abs(2f * i / (Spectrum.BARS - 1) - 1f);
            solid.setColor(NeonColor.lerp(accent, accent2, t));
            capsule.set(-2f, 0, 2f, len);
            for (int half = 0; half < 2; half++) {
                VizGeometry.lensBar(i, Spectrum.BARS, half == 0, cx, mid, rx, ry, len, seg);
                float deg = (float) Math.toDegrees(Math.atan2(-(seg[2] - seg[0]), seg[3] - seg[1]));
                c.save();
                c.translate(seg[0], seg[1]);
                c.rotate(deg); // the bar's local +y now points along the bar
                c.drawRoundRect(capsule, 2f, 2f, solid);
                c.restore();
            }
        }
    }
}
