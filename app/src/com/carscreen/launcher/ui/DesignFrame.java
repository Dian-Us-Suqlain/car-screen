package com.carscreen.launcher.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/**
 * Hosts one child laid out in fixed design pixels (1280×720, the approved design) and scales it
 * uniformly to fit whatever space the window gives us, centred. On this unit with the status bar
 * hidden the scale is exactly 1; with the 72 px status bar it is 0.9 with thin side margins. Touch
 * coordinates are transformed by the framework, so children work in design pixels throughout.
 */
public final class DesignFrame extends ViewGroup {

    public static final int DESIGN_W = 1280;
    public static final int DESIGN_H = 720;

    private float scale = 1f;

    public DesignFrame(Context context) {
        super(context);
    }

    public float scale() {
        return scale;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        int exactW = MeasureSpec.makeMeasureSpec(DESIGN_W, MeasureSpec.EXACTLY);
        int exactH = MeasureSpec.makeMeasureSpec(DESIGN_H, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(exactW, exactH);
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        scale = Math.min(w / (float) DESIGN_W, h / (float) DESIGN_H);
        float dx = (w - DESIGN_W * scale) / 2f;
        float dy = (h - DESIGN_H * scale) / 2f;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            c.layout(0, 0, DESIGN_W, DESIGN_H);
            c.setPivotX(0);
            c.setPivotY(0);
            c.setScaleX(scale);
            c.setScaleY(scale);
            c.setTranslationX(dx);
            c.setTranslationY(dy);
        }
    }

    @Override
    public boolean shouldDelayChildPressedState() {
        return false;
    }
}
