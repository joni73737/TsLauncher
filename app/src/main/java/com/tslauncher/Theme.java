package com.tslauncher;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import java.util.Random;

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
    boolean pearl;              // mother-of-pearl: textured background, shimmering cards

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
            Theme t = new Theme(0xFFF4F1EA, null, 0xFFFFFFFF,
                    0xFF2B2A2E, 0xFF77726A, 0xFF9C8460, false, false);
            t.pearl = true;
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
        if (pearl) {
            BitmapDrawable tile = new BitmapDrawable(Resources.getSystem(), pearlTile());
            tile.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            return tile;
        }
        if (gradient != null) {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradient);
        }
        return new ColorDrawable(background);
    }

    private static Bitmap pearlBitmap;

    /**
     * A seamless mother-of-pearl texture like the switch plate: soft white marbling with cream,
     * grey and faint lilac or mint sheen, plus tiny glints. Generated once and reused.
     */
    static synchronized Bitmap pearlTile() {
        if (pearlBitmap != null) {
            return pearlBitmap;
        }
        final int n = 512;
        // Warm white, cream, a cool grey shadow, lilac and mint sheen, and a bright highlight.
        final int[] palette = {0xFFFDFCF8, 0xFFF2EFE7, 0xFFE4E3E0, 0xFFF3EEF6, 0xFFEAF6F1, 0xFFFFFFFF, 0xFFF0ECE4};
        Random rnd = new Random(2027);
        float[][] warp = {randomGrid(rnd, 4), randomGrid(rnd, 8), randomGrid(rnd, 4), randomGrid(rnd, 8)};
        float[][] main = {randomGrid(rnd, 4), randomGrid(rnd, 8), randomGrid(rnd, 16), randomGrid(rnd, 32)};
        float[] glint = randomGrid(rnd, 64);
        int[] px = new int[n * n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                float u = x / (float) n;
                float v = y / (float) n;
                // Domain warp: push the noise sideways so the veins curl like real nacre.
                float wu = u + 0.35f * fbm(warp[0], warp[1], u, v, 0);
                float wv = v + 0.35f * fbm(warp[2], warp[3], u, v, 7);
                float m = fbm(main[0], main[1], main[2], main[3], wu, wv);
                float vein = 0.5f + 0.5f * (float) Math.sin((m * 9f + u * 0.7f) * Math.PI * 2);
                float t = 0.65f * m + 0.35f * vein;
                float glow = sample(glint, 64, u, v);
                int c = paletteAt(palette, t);
                if (glow > 0.86f) {
                    c = paletteAt(palette, 0.97f);
                }
                px[y * n + x] = c;
            }
        }
        pearlBitmap = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888);
        return pearlBitmap;
    }

    /** Sums octaves of value noise; each grid is one octave, from coarse to fine. */
    private static float fbm(float[] g0, float[] g1, float u, float v, int offset) {
        return 0.6f * sample(g0, 4, u + offset * 0.013f, v) + 0.4f * sample(g1, 8, u, v + offset * 0.021f);
    }

    private static float fbm(float[] g0, float[] g1, float[] g2, float[] g3, float u, float v) {
        return 0.4f * sample(g0, 4, u, v) + 0.3f * sample(g1, 8, u, v)
                + 0.2f * sample(g2, 16, u, v) + 0.1f * sample(g3, 32, u, v);
    }

    private static float[] randomGrid(Random rnd, int size) {
        float[] g = new float[size * size];
        for (int i = 0; i < g.length; i++) {
            g[i] = rnd.nextFloat();
        }
        return g;
    }

    /** Bilinear value noise on a grid that wraps around, so the texture tiles without seams. */
    private static float sample(float[] g, int size, float u, float v) {
        u = u - (float) Math.floor(u);
        v = v - (float) Math.floor(v);
        float fx = u * size;
        float fy = v * size;
        int x0 = (int) Math.floor(fx);
        int y0 = (int) Math.floor(fy);
        float tx = fx - x0;
        float ty = fy - y0;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        int x1 = (x0 + 1) % size;
        int y1 = (y0 + 1) % size;
        x0 = ((x0 % size) + size) % size;
        y0 = ((y0 % size) + size) % size;
        float a = g[y0 * size + x0];
        float b = g[y0 * size + x1];
        float c = g[y1 * size + x0];
        float d = g[y1 * size + x1];
        float top = a + (b - a) * tx;
        float bottom = c + (d - c) * tx;
        return top + (bottom - top) * ty;
    }

    /** Blends between palette colours by t in [0, 1]. */
    private static int paletteAt(int[] palette, float t) {
        float pos = Math.max(0f, Math.min(0.999f, t)) * (palette.length - 1);
        int i = (int) pos;
        float f = pos - i;
        int c0 = palette[i];
        int c1 = palette[i + 1];
        int r = (int) (((c0 >> 16) & 0xFF) + (((c1 >> 16) & 0xFF) - ((c0 >> 16) & 0xFF)) * f);
        int g = (int) (((c0 >> 8) & 0xFF) + (((c1 >> 8) & 0xFF) - ((c0 >> 8) & 0xFF)) * f);
        int b = (int) ((c0 & 0xFF) + ((c1 & 0xFF) - (c0 & 0xFF)) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Background of a card or a focusable tile. */
    GradientDrawable surface(Context c, float radiusDp) {
        if (pearl) {
            PearlDrawable p = new PearlDrawable(pearlTile(), Ui.dp(c, radiusDp));
            if (glass) {
                p.setStroke(Ui.dp(c, 1), 0x66FFFFFF);
            }
            return p;
        }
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
