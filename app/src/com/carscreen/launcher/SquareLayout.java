package com.carscreen.launcher;

import android.content.Context;
import android.widget.FrameLayout;

/** A FrameLayout that is always square: the smaller of the width and height it is offered. */
final class SquareLayout extends FrameLayout {
    SquareLayout(Context context) {
        super(context);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        int size;
        if (MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED) {
            size = h;
        } else if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
            size = w;
        } else {
            size = Math.min(w, h);
        }
        int spec = MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY);
        super.onMeasure(spec, spec);
    }
}
