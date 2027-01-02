package com.tslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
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
    private final RectF outer = new RectF();
    private final RectF item = new RectF();
    private final Path path = new Path();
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
        // The item's own area is left out, so only the light around its edge shows. This matters for
        // transparent items such as the header icons, where a filled ring would show as a white square.
        float w = getWidth();
        float h = getHeight();
        item.set(spread, spread, w - spread, h - spread);
        float itemRadius = Math.max(0f, radius - spread);
        // Outer rings are faint, inner ones brighter.
        for (int i = 0; i < ALPHAS.length; i++) {
            float inset = spread * i / ALPHAS.length;
            outer.set(inset, inset, w - inset, h - inset);
            float r = Math.max(0f, radius - inset);
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addRoundRect(outer, r, r, Path.Direction.CW);
            path.addRoundRect(item, itemRadius, itemRadius, Path.Direction.CW);
            paint.setAlpha(ALPHAS[i]);
            canvas.drawPath(path, paint);
        }
    }
}
