package com.tslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Online wallpapers. Pictures come from Wikimedia Commons (free licences): each category is
 * read from the Commons API a page at a time, and every picture is downloaded once and kept
 * in the app cache, keyed by its address.
 */
final class Wallpapers {
    private Wallpapers() {
    }

    /** Categories shown in Settings > Wallpaper: {shown name, Commons category name}. */
    static final String[][] CATEGORIES = {
            // Widescreen (16:9) pictures from Commons: the ones that fit a TV.
            {"Для ТВ", "Commons featured widescreen desktop backgrounds"},
            {"Горы", "Mountains"},
            {"Озёра", "Lakes"},
            {"Море", "Seascapes"},
            {"Закаты", "Sunsets"},
            {"Леса", "Forests"},
            {"Водопады", "Waterfalls"},
            {"Цветы", "Flowers"},
            {"Города", "Cityscapes"},
            {"Ночь", "Night photographs"},
            {"Машины", "Cars"},
            {"Животные", "Cats"},
    };

    /** One picture: a caption and the file name on Wikimedia Commons (without "File:"). */
    static final class Pic {
        final String title;
        final String file;

        Pic(String title, String file) {
            this.title = title;
            this.file = file;
        }
    }

    /** One page of a category. {@code next} is null when there are no more pictures. */
    static final class Page {
        final List<Pic> pics = new ArrayList<>();
        String next;
        boolean failed;
    }

    /** Address of a Commons picture scaled to the given width. Redirects to the real file. */
    static String commonsUrl(String file, int width) {
        try {
            String name = URLEncoder.encode(file, "UTF-8").replace("+", "%20");
            return "https://commons.wikimedia.org/wiki/Special:FilePath/" + name + "?width=" + width;
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * The next page of pictures in a Commons category; pass null for the first page.
     * Must be called from a background thread.
     */
    static Page fetchPage(String category, String continueToken) {
        Page page = new Page();
        try {
            StringBuilder api = new StringBuilder(
                    "https://commons.wikimedia.org/w/api.php?action=query&format=json&list=categorymembers"
                            + "&cmtype=file&cmlimit=40&cmtitle=");
            api.append(URLEncoder.encode("Category:" + category, "UTF-8").replace("+", "%20"));
            if (continueToken != null) {
                api.append("&cmcontinue=").append(URLEncoder.encode(continueToken, "UTF-8"));
            }
            HttpURLConnection conn = (HttpURLConnection) new URL(api.toString()).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "TsLauncher/1.2 (Android TV launcher)");
            String body;
            try (InputStream in = conn.getInputStream()) {
                body = readAll(in);
            } finally {
                conn.disconnect();
            }
            JSONObject root = new JSONObject(body);
            JSONArray members = root.getJSONObject("query").getJSONArray("categorymembers");
            for (int i = 0; i < members.length(); i++) {
                String title = members.getJSONObject(i).getString("title");
                String lower = title.toLowerCase(Locale.ROOT);
                // Only pictures the launcher can show: JPEG and PNG files.
                if (!title.startsWith("File:") || !(lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                        || lower.endsWith(".png"))) {
                    continue;
                }
                String file = title.substring("File:".length());
                page.pics.add(new Pic(prettyTitle(file), file));
            }
            JSONObject cont = root.optJSONObject("continue");
            page.next = cont == null ? null : cont.optString("cmcontinue", null);
        } catch (Exception e) {
            page.failed = true;
        }
        return page;
    }

    private static String prettyTitle(String file) {
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        return base.replace('_', ' ');
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toString("UTF-8");
    }

    private static File cacheFile(Context c, String url) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(url.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                sb.append(String.format("%02x", digest[i]));
            }
            return new File(c.getCacheDir(), "wallpaper_" + sb + ".jpg");
        } catch (Exception e) {
            return new File(c.getCacheDir(), "wallpaper_" + Math.abs(url.hashCode()) + ".jpg");
        }
    }

    /**
     * Returns the picture at this address, downloading it first if it is not saved yet.
     * sampleSize 1 is full size; larger values are smaller and use less memory.
     * Must be called from a background thread. Returns null if the picture is unavailable.
     */
    static Bitmap load(Context c, String url, int sampleSize) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        File file = cacheFile(c, url);
        try {
            if (!file.exists()) {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "TsLauncher/1.2 (Android TV launcher)");
                try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(file)) {
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                    }
                } finally {
                    conn.disconnect();
                }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (bitmap == null) {
                file.delete();
            }
            return bitmap;
        } catch (Exception e) {
            file.delete();
            return null;
        }
    }
}
