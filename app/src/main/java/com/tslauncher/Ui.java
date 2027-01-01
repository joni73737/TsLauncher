package com.tslauncher;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.TextView;

import java.util.function.Supplier;

/** Small helpers for building views in code. */
final class Ui {
    private Ui() {
    }

    static int dp(Context c, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable box(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(null, Typeface.BOLD);
        }
        return t;
    }

    static TextView heading(Context c, String s, int color) {
        TextView t = text(c, s, 18, color, true);
        t.setPadding(0, dp(c, 28), 0, dp(c, 8));
        return t;
    }

    /** Clips a view to a rounded rectangle, so an image fills a rounded tile. */
    static void roundClip(View v, final float radiusPx) {
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
    }

    /**
     * Makes a view reachable with the D-pad: it shows a coloured border and zooms slightly
     * when focused. {@code resting} builds the normal background (called again on each focus change).
     */
    static void makeFocusable(final View v, final Context c,
                              final Supplier<GradientDrawable> resting, final int stroke) {
        v.setFocusable(true);
        v.setBackground(resting.get());
        v.setOnFocusChangeListener((view, hasFocus) -> {
            GradientDrawable g = resting.get();
            if (hasFocus) {
                g.setStroke(dp(c, 3), stroke);
            }
            view.setBackground(g);
            glow(view, hasFocus, c, stroke);
        });
    }

    /** Focused views lift and cast a glow in the accent colour, so they show on a dark or busy wallpaper. */
    static void glow(View view, boolean on, Context c, int color) {
        view.setElevation(on ? dp(c, 14) : 0);
        if (on && android.os.Build.VERSION.SDK_INT >= 28) {
            view.setOutlineAmbientShadowColor(color);
            view.setOutlineSpotShadowColor(color);
        }
    }

    /**
     * Like {@link #makeFocusable}, but the focused view's border is also grown:
     * {@code grow} is scaled up slightly while the view has focus, so the tile stands out on any wallpaper.
     */
    static void makeFocusable(final View v, final Context c,
                              final Supplier<GradientDrawable> resting, final int stroke, final View grow) {
        makeFocusable(v, c, resting, stroke);
        v.setOnFocusChangeListener((view, hasFocus) -> {
            GradientDrawable g = resting.get();
            if (hasFocus) {
                g.setStroke(dp(c, 3), stroke);
            }
            view.setBackground(g);
            float s = hasFocus ? 1.06f : 1f;
            // Lift the grown view with Z instead of bringToFront(): bringToFront reorders the grid's
            // children, and the remote's up/down moves follow that order, which made focus jump around.
            grow.setTranslationZ(hasFocus ? dp(c, 8) : 0f);
            grow.animate().scaleX(s).scaleY(s).setDuration(120).start();
        });
    }
}
