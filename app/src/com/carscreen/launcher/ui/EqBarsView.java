package com.carscreen.launcher.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * The four little bars in the mini player that bounce while music plays (0.9 s cycle, staggered as in
 * the design). They rest low when paused.
 */
public final class EqBarsView extends View {

    private static final float[] DELAY = {0.1f, 0.5f, 0.3f, 0.7f};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int c1;
    private int c2;
    private int bg;
    private boolean playing;

    public EqBarsView(Context context) {
        super(context);
    }

    public void setColors(int accent, int accent2, int background) {
        c1 = accent;
        c2 = accent2;
        bg = background;
        invalidate();
    }

    public void setPlaying(boolean p) {
        if (p != playing) {
            playing = p;
            invalidate();
        }
    }

    public boolean isPlaying() {
        return playing;
    }

    /** Advance the bounce; called by the page's frame loop (30 fps) while playing. */
    public void tick() {
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        paint.setColor(bg);
        r.set(0, 0, getWidth(), getHeight());
        c.drawRoundRect(r, 16, 16, paint);
        float t = (SystemClock.uptimeMillis() % 900) / 900f;
        float x = (getWidth() - (4 * 5 + 3 * 4)) / 2f;
        float base = getHeight() - 16;
        for (int i = 0; i < 4; i++) {
            float s;
            if (playing) {
                float ph = (t + DELAY[i]) % 1f;
                s = 0.25f + 0.75f * (float) (0.5 - 0.5 * Math.cos(ph * 2 * Math.PI));
            } else {
                s = 0.25f;
            }
            paint.setColor(i < 2 ? c1 : c2);
            r.set(x, base - 30 * s, x + 5, base);
            c.drawRoundRect(r, 3, 3, paint);
            x += 9;
        }
    }
}
