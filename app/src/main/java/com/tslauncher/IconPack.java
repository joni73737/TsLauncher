package com.tslauncher;

import java.util.Locale;

/**
 * Icon pack for popular apps: a white brand glyph on the brand colour, shown instead of the
 * app's own icon. Apps not listed here keep their own icon. Matching is by app name, because
 * package names differ between TV builds.
 * Glyphs: Simple Icons (CC0). Brand marks remain trademarks of their owners.
 */
final class IconPack {
    private IconPack() {
    }

    static final class Entry {
        final String keyword;
        final int glyph;
        final int color;

        Entry(String keyword, int glyph, int color) {
            this.keyword = keyword;
            this.glyph = glyph;
            this.color = color;
        }
    }

    // Order matters: more specific keywords first ("youtube music" before "youtube").
    private static final Entry[] ENTRIES = {
            new Entry("youtube music", R.drawable.pack_youtubemusic, 0xFFFF0000),
            new Entry("youtube", R.drawable.pack_youtube, 0xFFFF0000),
            new Entry("netflix", R.drawable.pack_netflix, 0xFFE50914),
            new Entry("spotify", R.drawable.pack_spotify, 0xFF1DB954),
            new Entry("google play", R.drawable.pack_googleplay, 0xFF414141),
            new Entry("telegram", R.drawable.pack_telegram, 0xFF26A5E4),
            new Entry("twitch", R.drawable.pack_twitch, 0xFF9146FF),
            new Entry("crunchyroll", R.drawable.pack_crunchyroll, 0xFFFF5E00),
            new Entry("jellyfin", R.drawable.pack_jellyfin, 0xFF00A4DC),
            new Entry("plex", R.drawable.pack_plex, 0xFF2A2A2A),
            new Entry("whatsapp", R.drawable.pack_whatsapp, 0xFF25D366),
            new Entry("kinopoisk", R.drawable.pack_kinopoisk, 0xFFFF5500),
            new Entry("hbo", R.drawable.pack_hbo, 0xFF1B1B1B),
            new Entry("vk", R.drawable.pack_vk, 0xFF0077FF),
    };

    /** Returns the pack entry for an app name, or null if the app is not in the pack. */
    static Entry forLabel(String label) {
        String l = label.toLowerCase(Locale.ROOT);
        for (Entry e : ENTRIES) {
            if (l.contains(e.keyword)) {
                return e;
            }
        }
        return null;
    }
}
