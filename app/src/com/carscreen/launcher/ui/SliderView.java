package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/**
 * A touch slider in two looks from the design: horizontal seek bar (6 px track, accent fill,
 * glowing thumb) or the tall volume column (rounded well filled from the bottom with an
 * accent → accent2 gradient). Value 0..1. Claims the touch on press so the pager doesn't swipe.
 */
public final class SliderView extends View {

    public interface Listener {
        /** done = finger lifted (commit); otherwise still dragging. */
        void onValue(SliderView s, float value, boolean done);
    }

    private final boolean vertical;
    private boolean bar;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path clip = new Path();
    private Listener listener;
    private float value;
    private boolean dragging;
    private int accent;
    private int accent2;

    public SliderView(Context context, boolean vertical) {
        super(context);
        this.vertical = vertical;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** Horizontal only: draw as a filled bar (the Apps page's quick sliders) instead of a seek line. */
    public void setBar(boolean filledBar) {
        bar = filledBar;
        invalidate();
    }

    public void setColors(int trackColor, int accent, int accent2, int thumbColor) {
        track.setColor(trackColor);
        this.accent = accent;
        this.accent2 = accent2;
        fill.setShader(null);
        fill.setColor(accent);
        thumb.setColor(thumbColor);
        glow.setColor(accent);
        invalidate();
    }

    /** Sets the value unless the user is dragging it right now. */
    public void setValue(float v) {
        if (dragging) {
            return;
        }
        v = Math.max(0f, Math.min(1f, v));
        if (Math.abs(v - value) > 0.0005f) {
            value = v;
            invalidate();
        }
    }

    public float value() {
        return value;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled()) {
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                setPressed(true);
                track(e, false);
                return true;
            case MotionEvent.ACTION_MOVE:
                track(e, false);
                return true;
            case MotionEvent.ACTION_UP:
                track(e, true);
                dragging = false;
                setPressed(false);
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                setPressed(false);
                if (listener != null) {
                    listener.onValue(this, value, true);
                }
                return true;
            default:
                return true;
        }
    }

    private void track(MotionEvent e, boolean done) {
        float v = vertical ? 1f - e.getY() / getHeight()
                : bar ? e.getX() / getWidth() : (e.getX() - 8) / (getWidth() - 16);
        value = Math.max(0f, Math.min(1f, v));
        invalidate();
        if (listener != null) {
            listener.onValue(this, value, done);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (vertical) {
            r.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(r, 16, 16, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawRect(r, track);
            if (fill.getShader() == null) {
                fill.setShader(new LinearGradient(0, h, 0, 0, accent, accent2, Shader.TileMode.CLAMP));
            }
            c.drawRect(0, h * (1 - value), w, h, fill);
            c.restore();
            return;
        }
        if (bar) {
            r.set(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(r, 12, 12, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            c.drawRect(r, track);
            if (fill.getShader() == null) {
                fill.setShader(new LinearGradient(0, 0, w, 0, accent, accent2, Shader.TileMode.CLAMP));
            }
            c.drawRect(0, 0, w * value, h, fill);
            c.restore();
            return;
        }
        float cy = h / 2;
        float left = 8;
        float right = w - 8;
        float x = left + (right - left) * value;
        r.set(0, cy - 3, w, cy + 3);
        c.drawRoundRect(r, 3, 3, track);
        r.set(0, cy - 3, x, cy + 3);
        c.drawRoundRect(r, 3, 3, fill);
        if (isEnabled()) {
            glow.setAlpha(dragging ? 90 : 55);
            c.drawCircle(x, cy, dragging ? 16 : 13, glow);
            c.drawCircle(x, cy, 8, thumb);
        }
    }
}
