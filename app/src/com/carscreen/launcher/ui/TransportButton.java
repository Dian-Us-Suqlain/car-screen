package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Previous / play-pause / next buttons drawn with the design's glyph shapes (24-unit box). */
public final class TransportButton extends View {

    public static final int PREV = 0;
    public static final int PLAY = 1;
    public static final int NEXT = 2;

    private final int kind;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private boolean playing;
    private boolean circle;
    private float glyphSize = 22;

    public TransportButton(Context context, int kind) {
        super(context);
        this.kind = kind;
        setClickable(true);
        setFocusable(true);
        updateDescription();
    }

    /** Circle background (play) or none (prev/next); glyph size in px. */
    public void setStyle(boolean filledCircle, float glyphPx) {
        circle = filledCircle;
        glyphSize = glyphPx;
        invalidate();
    }

    public void setColors(int glyphColor, int circleColor) {
        glyph.setColor(glyphColor);
        fill.setColor(circleColor);
        invalidate();
    }

    public void setPlaying(boolean p) {
        if (p != playing) {
            playing = p;
            updateDescription();
            invalidate();
        }
    }

    private void updateDescription() {
        setContentDescription(kind == PREV ? "Previous track" : kind == NEXT ? "Next track" : playing ? "Pause" : "Play");
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (circle) {
            c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, fill);
        }
        float s = glyphSize / 24f;
        c.save();
        c.translate((w - glyphSize) / 2, (h - glyphSize) / 2);
        c.scale(s, s);
        path.reset();
        if (kind == PREV) {
            path.moveTo(17, 6);
            path.lineTo(17, 18);
            path.lineTo(8, 12);
            path.close();
            c.drawPath(path, glyph);
            r.set(6, 6, 8.4f, 18);
            c.drawRoundRect(r, 1, 1, glyph);
        } else if (kind == NEXT) {
            path.moveTo(7, 6);
            path.lineTo(7, 18);
            path.lineTo(16, 12);
            path.close();
            c.drawPath(path, glyph);
            r.set(15.6f, 6, 18, 18);
            c.drawRoundRect(r, 1, 1, glyph);
        } else if (playing) {
            r.set(6.5f, 5, 10.5f, 19);
            c.drawRoundRect(r, 1.2f, 1.2f, glyph);
            r.set(13.5f, 5, 17.5f, 19);
            c.drawRoundRect(r, 1.2f, 1.2f, glyph);
        } else {
            path.moveTo(8, 5);
            path.lineTo(8, 19);
            path.lineTo(19, 12);
            path.close();
            c.drawPath(path, glyph);
        }
        c.restore();
    }

    @Override
    public void setPressed(boolean pressed) {
        super.setPressed(pressed);
        setScaleX(pressed ? 0.94f : 1f);
        setScaleY(pressed ? 0.94f : 1f);
    }
}
