package com.tslauncher;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** Colour schemes: dark, light, transparent, glass, gradient and a colourful theme. */
final class Theme {
    static final String DARK = "dark";
    static final String LIGHT = "light";
    static final String TRANSPARENT = "transparent";
    static final String GLASS = "glass";
    static final String GRADIENT = "gradient";
    static final String COLORFUL = "colorful";

    final int background;
    final int[] gradient;       // null for a flat background
    final int card;
    final int text;
    final int textSecondary;
    final int accent;
    final boolean glass;        // cards get a thin light border
    final boolean translucent;  // the wallpaper shows behind the launcher

    private Theme(int background, int[] gradient, int card, int text, int textSecondary,
                  int accent, boolean glass, boolean translucent) {
        this.background = background;
        this.gradient = gradient;
        this.card = card;
        this.text = text;
        this.textSecondary = textSecondary;
        this.accent = accent;
        this.glass = glass;
        this.translucent = translucent;
    }

    static Theme of(String name) {
        if (LIGHT.equals(name)) {
            return new Theme(0xFFF2F2F7, null, 0xFFFFFFFF, 0xFF1C1C1E, 0xFF6E6E73,
                    0xFF0A84FF, false, false);
        }
        if (TRANSPARENT.equals(name)) {
            // Fully transparent background, so the wallpaper shows; cards are semi-transparent.
            return new Theme(0x00000000, null, 0x66000000, 0xFFFFFFFF, 0xCCFFFFFF,
                    0xFF0A84FF, false, true);
        }
        if (GLASS.equals(name)) {
            // Frosted cards with a light border over the wallpaper.
            return new Theme(0x00000000, null, 0x40FFFFFF, 0xFFFFFFFF, 0xCCFFFFFF,
                    0xFF0A84FF, true, true);
        }
        if (GRADIENT.equals(name)) {
            return new Theme(0xFF000000, new int[]{0xFF3A0CA3, 0xFF7B2CBF, 0xFFE85D75},
                    0x33000000, 0xFFFFFFFF, 0xCCFFFFFF, 0xFFFF5C8A, false, false);
        }
        if (COLORFUL.equals(name)) {
            return new Theme(0xFF0B1F3A, null, 0xFF16315A, 0xFFFFFFFF, 0xFF9FB7D6,
                    0xFF1AA89A, false, false);
        }
        return new Theme(0xFF000000, null, 0xFF1C1C1E, 0xFFFFFFFF, 0xFF8E8E93,
                0xFF0A84FF, false, false);
    }

    /** Background of the whole screen. */
    Drawable backdrop() {
        if (gradient != null) {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradient);
        }
        return new ColorDrawable(background);
    }

    /** Background of a card or a focusable tile. */
    GradientDrawable surface(Context c, float radiusDp) {
        GradientDrawable g = Ui.box(c, card, radiusDp);
        if (glass) {
            g.setStroke(Ui.dp(c, 1), 0x66FFFFFF);
        }
        return g;
    }
}
