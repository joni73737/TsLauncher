package com.tslauncher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;

/**
 * A rounded card filled with the pearl texture. It extends GradientDrawable so that focus
 * borders (setStroke) keep working everywhere a GradientDrawable is expected.
 */
final class PearlDrawable extends GradientDrawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius;

    PearlDrawable(Bitmap tile, float radius) {
        this.radius = radius;
        fill.setShader(new android.graphics.BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        setColor(0x00000000);          // the super class only draws the border, over the texture
        setCornerRadius(radius);
    }

    @Override
    public void draw(Canvas canvas) {
        rect.set(getBounds());
        canvas.drawRoundRect(rect, radius, radius, fill);
        super.draw(canvas);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        super.setAlpha(alpha);
    }
}
