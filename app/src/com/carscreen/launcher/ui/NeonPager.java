package com.carscreen.launcher.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

import java.util.ArrayList;
import java.util.List;

/**
 * Pages laid side by side and moved with scrollX. Drag past 110 design px or fling to change page;
 * dragging beyond the first or last page rubber-bands at 30%. Children that want horizontal drags
 * themselves (sliders) call requestDisallowInterceptTouchEvent(true).
 */
public final class NeonPager extends ViewGroup {

    /** Pages that animate implement this so they can stop when off-screen. */
    public interface PageAware {
        void onPageVisible(boolean visible);

        /**
         * True while pages slide (drag or settle). Pages are drawn from cached GPU layers then, and any
         * redraw re-renders the whole layer, so animations should skip drawing until this is false.
         */
        void onPagesMoving(boolean moving);
    }

    public interface Listener {
        void onPageChanged(int page);
    }

    private static final int SWIPE_PX = 110;
    private static final int FLING_PX_PER_S = 900;
    private static final long SETTLE_MS = 500;

    private final int touchSlop;
    private final List<Listener> listeners = new ArrayList<>();
    private int page;
    private float downX;
    private float downY;
    private int downScroll;
    private boolean dragging;
    private VelocityTracker velocity;
    private ValueAnimator settle;
    private boolean layersOn;

    public NeonPager(Context context) {
        super(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setLayerType(LAYER_TYPE_NONE, null);
    }

    public void addPage(View v) {
        addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public int page() {
        return page;
    }

    public int pageCount() {
        return getChildCount();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        int cw = MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY);
        int ch = MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(cw, ch);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).layout(i * w, 0, i * w + w, b - t);
        }
        if (settle == null || !settle.isRunning()) {
            scrollTo(page * w, 0);
        }
    }

    /** Go to a page, animated or immediately. */
    public void setPage(int target, boolean animate) {
        target = Math.max(0, Math.min(getChildCount() - 1, target));
        boolean changed = target != page;
        page = target;
        int dest = page * getWidth();
        if (settle != null) {
            settle.cancel();
        }
        if (!animate || getWidth() == 0) {
            scrollTo(dest, 0);
            layers(false);
            visibility();
        } else {
            settle = ValueAnimator.ofInt(getScrollX(), dest);
            settle.setDuration(SETTLE_MS);
            settle.setInterpolator(new PathInterpolator(0.2f, 0.8f, 0.2f, 1f));
            settle.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) {
                    scrollTo((Integer) a.getAnimatedValue(), 0);
                }
            });
            settle.addListener(new android.animation.AnimatorListenerAdapter() {
                private boolean cancelled;

                @Override
                public void onAnimationCancel(android.animation.Animator a) {
                    cancelled = true;
                }

                @Override
                public void onAnimationEnd(android.animation.Animator a) {
                    if (!cancelled && !dragging) {
                        layers(false);
                    }
                }
            });
            layers(true);
            settle.start();
            visibility();
        }
        if (changed) {
            for (Listener l : listeners) {
                l.onPageChanged(page);
            }
        }
    }

    /**
     * While pages move, each one is drawn from a GPU layer (a cached texture) so sliding only moves
     * textures instead of redrawing maps and text every frame; layers are dropped once settled so
     * live content (clock, animations) isn't stuck in a stale texture.
     */
    private void layers(boolean on) {
        if (on == layersOn) {
            return;
        }
        layersOn = on;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            c.setLayerType(on ? LAYER_TYPE_HARDWARE : LAYER_TYPE_NONE, null);
            if (c instanceof PageAware) {
                ((PageAware) c).onPagesMoving(on); // a redraw mid-slide would re-render the layer
            }
        }
    }

    private void visibility() {
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c instanceof PageAware) {
                ((PageAware) c).onPageVisible(i == page);
            }
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                downScroll = getScrollX();
                dragging = false;
                track(e, true);
                if (settle != null && settle.isRunning()) {
                    settle.cancel();
                    dragging = true; // catch a page mid-flight
                }
                return dragging;
            case MotionEvent.ACTION_MOVE:
                track(e, false);
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    dragging = true;
                    layers(true);
                    downX = e.getX();
                    downScroll = getScrollX();
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                return dragging;
            default:
                return dragging;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e, false);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!dragging) {
                    if (Math.abs(e.getX() - downX) <= touchSlop) {
                        return true;
                    }
                    dragging = true;
                    layers(true);
                    downX = e.getX();
                    downScroll = getScrollX();
                }
                int w = getWidth();
                float x = downScroll - (e.getX() - downX);
                float max = (getChildCount() - 1) * w;
                if (x < 0) {
                    x *= 0.3f;
                } else if (x > max) {
                    x = max + (x - max) * 0.3f;
                }
                scrollTo(Math.round(x), 0);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float vx = 0;
                if (velocity != null) {
                    velocity.computeCurrentVelocity(1000);
                    vx = velocity.getXVelocity();
                    velocity.recycle();
                    velocity = null;
                }
                int moved = getScrollX() - page * getWidth();
                int target = page;
                if (moved > SWIPE_PX || vx < -FLING_PX_PER_S) {
                    target = page + 1;
                } else if (moved < -SWIPE_PX || vx > FLING_PX_PER_S) {
                    target = page - 1;
                }
                dragging = false;
                setPage(target, true);
                return true;
            }
            default:
                return true;
        }
    }

    private void track(MotionEvent e, boolean reset) {
        if (velocity == null || reset) {
            if (velocity != null) {
                velocity.recycle();
            }
            velocity = VelocityTracker.obtain();
        }
        velocity.addMovement(e);
    }
}
