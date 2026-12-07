package com.carscreen.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import com.carscreen.launcher.core.Palette;

/**
 * The ◀ ● ● ● ▶ pill from the design: chevrons step pages, a dot jumps to its page, the active dot
 * stretches to a 28 px bar. Size 208×52 design px.
 */
public final class PagePill extends View implements ThemeHost.Listener, NeonPager.Listener {

    public static final int W = 208;
    public static final int H = 52;
    private static final float BTN = 44f;
    private static final float DOT_SLOT = 36f;

    private final NeonPager pager;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path chevron = new Path();
    private final RectF r = new RectF();
    private int surface;
    private int line;
    private int muted;
    private int dotOff;
    private int accent;
    private float pos;
    private ValueAnimator anim;

    public PagePill(Context context, NeonPager pager) {
        super(context);
        this.pager = pager;
        pos = pager.page();
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription("Pages: tap a dot or arrow, or swipe the screen");
        pager.addListener(this);
    }

    @Override
    public void onTheme(ThemeHost t) {
        surface = t.color(Palette.SURFACE);
        line = t.color(Palette.LINE);
        muted = t.color(Palette.MUTED);
        dotOff = t.color(Palette.DOT_OFF);
        accent = t.accent();
        invalidate();
    }

    @Override
    public void onPageChanged(int page) {
        if (anim != null) {
            anim.cancel();
        }
        anim = ValueAnimator.ofFloat(pos, page);
        anim.setDuration(300);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator a) {
                pos = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        r.set(0.5f, 0.5f, w - 0.5f, h - 0.5f);
        fill.setColor(surface);
        c.drawRoundRect(r, h / 2, h / 2, fill);
        stroke.setColor(line);
        stroke.setStrokeWidth(1f);
        c.drawRoundRect(r, h / 2, h / 2, stroke);

        float cy = h / 2;
        stroke.setColor(muted);
        stroke.setStrokeWidth(2f);
        float lx = 5 + BTN / 2;
        chevron.reset();
        chevron.moveTo(lx + 3, cy - 6);
        chevron.lineTo(lx - 3, cy);
        chevron.lineTo(lx + 3, cy + 6);
        c.drawPath(chevron, stroke);
        float rx = w - 5 - BTN / 2;
        chevron.reset();
        chevron.moveTo(rx - 3, cy - 6);
        chevron.lineTo(rx + 3, cy);
        chevron.lineTo(rx - 3, cy + 6);
        c.drawPath(chevron, stroke);

        int n = pager.pageCount();
        for (int i = 0; i < n; i++) {
            float cx = 5 + BTN + DOT_SLOT * i + DOT_SLOT / 2;
            float on = Math.max(0f, 1f - Math.abs(pos - i));
            float dw = 8 + 20 * on;
            fill.setColor(on > 0.5f ? accent : dotOff);
            r.set(cx - dw / 2, cy - 4, cx + dw / 2, cy + 4);
            c.drawRoundRect(r, 4, 4, fill);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            return true;
        }
        if (e.getActionMasked() != MotionEvent.ACTION_UP) {
            return true;
        }
        float x = e.getX();
        if (x < 5 + BTN) {
            pager.setPage(pager.page() - 1, true);
        } else if (x > getWidth() - 5 - BTN) {
            pager.setPage(pager.page() + 1, true);
        } else {
            int i = (int) ((x - 5 - BTN) / DOT_SLOT);
            pager.setPage(i, true);
        }
        performClick();
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
