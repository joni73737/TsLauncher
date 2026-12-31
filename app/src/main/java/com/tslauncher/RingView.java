package com.tslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A circular progress ring: a faint track and an arc for the percentage (0 to 100). */
final class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private int progress;

    RingView(Context c, int trackColor, int arcColor, float strokePx) {
        super(c);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(strokePx);
        track.setColor(trackColor);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(strokePx);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(arcColor);
    }

    void setProgress(int percent) {
        progress = Math.max(0, Math.min(100, percent));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float inset = arc.getStrokeWidth() / 2f;
        rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        canvas.drawArc(rect, 0, 360, false, track);
        canvas.drawArc(rect, -90, 360f * progress / 100f, false, arc);
    }
}
