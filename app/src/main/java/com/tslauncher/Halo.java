package com.tslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * A white glow drawn around a focused item: soft rings just outside its edge. It does not depend
 * on the theme or on elevation shadows, so it shows on every icon, whatever its background.
 */
final class Halo extends View {
    private static final int[] ALPHAS = {0x10, 0x1C, 0x30, 0x55};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;
    private final float spread;
    private boolean on;

    /** @param radiusPx corner radius of the outermost ring; @param spreadPx how far the glow reaches */
    Halo(Context context, float radiusPx, float spreadPx) {
        super(context);
        this.radius = radiusPx;
        this.spread = spreadPx;
        paint.setColor(0xFFFFFFFF);
    }

    void setOn(boolean on) {
        if (this.on != on) {
            this.on = on;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!on) {
            return;
        }
        // Outer rings are faint, inner ones brighter; the item itself covers the centre.
        for (int i = 0; i < ALPHAS.length; i++) {
            float inset = spread * i / ALPHAS.length;
            rect.set(inset, inset, getWidth() - inset, getHeight() - inset);
            paint.setAlpha(ALPHAS[i]);
            float r = Math.max(0f, radius - inset);
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}
