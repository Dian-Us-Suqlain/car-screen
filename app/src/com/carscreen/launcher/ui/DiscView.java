package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * The vinyl disc from the design (260×260): grooves, two light sheens, and a label in the theme's
 * two accents, or the album art when the app shares one. Drawn once into a GPU layer; the page
 * spins it with setRotation, so turning costs no redraw.
 */
public final class DiscView extends View {

    public static final int SIZE = 260;
    private static final float C = SIZE / 2f;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint artPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF arc = new RectF(C - 114, C - 114, C + 114, C + 114);
    private final RectF label = new RectF(C - 46, C - 46, C + 46, C + 46);
    private int accent;
    private int accent2;
    private Bitmap art;

    public DiscView(Context context) {
        super(context);
        stroke.setStyle(Paint.Style.STROKE);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setColors(int accent, int accent2) {
        this.accent = accent;
        this.accent2 = accent2;
        invalidate();
    }

    /** Album art for the label, or null for the accent label. */
    public void setArt(Bitmap b) {
        if (b == art) {
            return;
        }
        art = b;
        if (b != null) {
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float scale = 92f / Math.min(b.getWidth(), b.getHeight());
            m.setScale(scale, scale);
            m.postTranslate(C - b.getWidth() * scale / 2, C - b.getHeight() * scale / 2);
            s.setLocalMatrix(m);
            artPaint.setShader(s);
        } else {
            artPaint.setShader(null);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        fill.setColor(0xFF07090D);
        c.drawCircle(C, C, 128, fill);
        stroke.setStrokeWidth(1);
        stroke.setColor(0xFF1C222E);
        c.drawCircle(C, C, 128, stroke);
        stroke.setColor(0xFF151B27);
        for (int r = 114; r >= 66; r -= 12) {
            c.drawCircle(C, C, r, stroke);
        }
        stroke.setStrokeWidth(10);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setColor(0x1AFFFFFF);
        c.drawArc(arc, -90, 59.3f, false, stroke);   // M130 16 A114 to 228 72
        stroke.setColor(0x0FFFFFFF);
        c.drawArc(arc, 90, 59.3f, false, stroke);    // M130 244 A114 to 32 188
        stroke.setStrokeCap(Paint.Cap.BUTT);
        if (art != null) {
            c.drawCircle(C, C, 46, artPaint);
        } else {
            fill.setColor(accent);
            c.drawCircle(C, C, 46, fill);
            fill.setColor(accent2);
            c.drawArc(label, -90, 180, true, fill);
        }
        fill.setColor(0xFF07090D);
        c.drawCircle(C, C, 6, fill);
    }
}
