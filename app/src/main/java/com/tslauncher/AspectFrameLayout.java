package com.tslauncher;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * A frame that is always 16:9 of its width, so every tile has the same shape.
 * Children tagged "icon" are drawn as a square in the middle (60% of the height);
 * other children fill the whole frame.
 */
final class AspectFrameLayout extends FrameLayout {
    static final String ICON_TAG = "icon";

    AspectFrameLayout(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(w * 9 / 16, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        int h = b - t;
        int side = Math.round(h * 0.6f);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (ICON_TAG.equals(child.getTag())) {
                int left = (w - side) / 2;
                int top = (h - side) / 2;
                child.layout(left, top, left + side, top + side);
            } else {
                child.layout(0, 0, w, h);
            }
        }
    }
}
