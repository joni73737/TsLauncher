package com.tslauncher;

/** Colour scheme for the three launcher themes: dark, light and transparent. */
final class Theme {
    static final String DARK = "dark";
    static final String LIGHT = "light";
    static final String TRANSPARENT = "transparent";

    final int background;
    final int card;
    final int text;
    final int textSecondary;
    final int accent;

    private Theme(int background, int card, int text, int textSecondary, int accent) {
        this.background = background;
        this.card = card;
        this.text = text;
        this.textSecondary = textSecondary;
        this.accent = accent;
    }

    static Theme of(String name) {
        if (LIGHT.equals(name)) {
            return new Theme(0xFFF2F2F7, 0xFFFFFFFF, 0xFF1C1C1E, 0xFF6E6E73, 0xFF0A84FF);
        }
        if (TRANSPARENT.equals(name)) {
            // Background is fully transparent so the wallpaper shows; cards stay semi-transparent.
            return new Theme(0x00000000, 0x66000000, 0xFFFFFFFF, 0xCCFFFFFF, 0xFF0A84FF);
        }
        return new Theme(0xFF000000, 0xFF1C1C1E, 0xFFFFFFFF, 0xFF8E8E93, 0xFF0A84FF);
    }
}
