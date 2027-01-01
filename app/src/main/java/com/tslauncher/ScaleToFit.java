package com.tslauncher;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Shows its single child scaled to fill this view: the child grows or shrinks to the available
 * width (and height, when the parent gives one) and is centred in the space that is left.
 */
final class ScaleToFit extends FrameLayout {
    private float scale = 1f;
    private int naturalW;
    private int naturalH;

    ScaleToFit(Context context) {
        super(context);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        if (getChildCount() == 0) {
            setMeasuredDimension(0, 0);
            return;
        }
        View child = getChildAt(0);
        child.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        naturalW = child.getMeasuredWidth();
        naturalH = child.getMeasuredHeight();

        boolean hasW = MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED;
        boolean hasH = MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED;
        int availW = hasW ? MeasureSpec.getSize(widthSpec) : naturalW;
        int availH = hasH ? MeasureSpec.getSize(heightSpec) : naturalH;

        float byWidth = naturalW > 0 ? (float) availW / naturalW : 1f;
        float byHeight = (hasH && naturalH > 0) ? (float) availH / naturalH : Float.MAX_VALUE;
        // Never larger than the natural size, and a little inside the edges; smaller only when the widget is.
        scale = Math.max(0.01f, Math.min(1f, 0.9f * Math.min(byWidth, byHeight)));

        int w = availW;
        int h = hasH ? availH : Math.round(naturalH * scale);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        if (getChildCount() == 0) {
            return;
        }
        View child = getChildAt(0);
        int w = right - left;
        int h = bottom - top;
        child.layout(0, 0, naturalW, naturalH);
        child.setPivotX(0f);
        child.setPivotY(0f);
        child.setScaleX(scale);
        child.setScaleY(scale);
        child.setTranslationX((w - naturalW * scale) / 2f);
        child.setTranslationY((h - naturalH * scale) / 2f);
    }
}
