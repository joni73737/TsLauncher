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
    static final String AURORA = "aurora";
    static final String PEARL = "pearl";

    final int background;
    final int[] gradient;       // null for a flat background
    final int card;
    final int text;
    final int textSecondary;
    final int accent;
    final boolean glass;        // cards get a thin light border
    final boolean translucent;  // the wallpaper shows behind the launcher
    int[] cardGradient;         // optional gradient for cards; null means a flat card colour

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

    /** The default theme: deep blue glass cards over a lake at sunset. */
    static Theme aurora() {
        Theme t = new Theme(0xFF061A3D, new int[]{0xFF061A3D, 0xFF0B3C8C, 0xFF1F6FD0}, 0x552B6BE0,
                0xFFFFFFFF, 0xFFB8D4FF, 0xFF3DA9FF, true, true);
        t.cardGradient = new int[]{0x994C8DFF, 0x66173F9A};
        return t;
    }

    static Theme of(String name) {
        if (name == null || AURORA.equals(name)) {
            return aurora();
        }
        if (PEARL.equals(name)) {
            // Mother-of-pearl: a soft off-white sheen with dark text and a warm metal accent.
            Theme t = new Theme(0xFFF4F1EA, new int[]{0xFFFBFAF6, 0xFFE9E5DC, 0xFFF7F5F0}, 0xFFFFFFFF,
                    0xFF2B2A2E, 0xFF77726A, 0xFF9C8460, false, false);
            t.cardGradient = new int[]{0xFFFFFFFF, 0xFFEDEAE2};
            return t;
        }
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
        GradientDrawable g;
        if (cardGradient != null) {
            g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, cardGradient);
            g.setCornerRadius(Ui.dp(c, radiusDp));
        } else {
            g = Ui.box(c, card, radiusDp);
        }
        if (glass) {
            g.setStroke(Ui.dp(c, 1), 0x66FFFFFF);
        }
        return g;
    }
}
