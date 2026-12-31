package com.tslauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;

/**
 * Online wallpapers. Pictures come from Wikimedia Commons (free licences) and are
 * downloaded once, then kept in the app cache, keyed by their address.
 */
final class Wallpapers {
    private Wallpapers() {
    }

    /** One picture: a caption and the file name on Wikimedia Commons. */
    static final class Pic {
        final String title;
        final String file;
        /** Name of a drawable built into the app, or null for a Commons picture. */
        final String local;

        Pic(String title, String file) {
            this(title, file, null);
        }

        Pic(String title, String file, String local) {
            this.title = title;
            this.file = file;
            this.local = local;
        }
    }

    /** A row of pictures under one heading. */
    static final class Category {
        final String title;
        final Pic[] pics;

        Category(String title, Pic[] pics) {
            this.title = title;
            this.pics = pics;
        }
    }

    /** Categories shown in Settings > Wallpaper. File names are Commons titles without "File:". */
    static final Category[] CATEGORIES = {
            new Category("Природа", new Pic[]{
                    new Pic("Озеро Сискию", "Mount Shasta, Lake Siskiyou, SW view.jpg"),
                    new Pic("Ледниковое озеро", "Jokulsarlon lake, Iceland.jpg"),
                    new Pic("Озеро Морейн", "Moraine Lake 17092005.jpg"),
                    new Pic("Закат над озером Хаве", "Sun over Lake Hawea, New Zealand.jpg"),
                    new Pic("Серебряное озеро", "Silver Lake Mammoth September 2016 001.jpg")}),
            new Category("Машины", new Pic[]{
                    new Pic("Porsche 911 GTS", null, "wallpaper_porsche"),
                    new Pic("Audi e-tron GT", "Audi e-tron GT 1X7A0297.jpg"),
                    new Pic("Peugeot 206 WRC", "Peugeot 206 WRC.jpg"),
                    new Pic("Ferrari F40", "F40 Ferrari 20090509.jpg"),
                    new Pic("Toyota FJ Cruiser", "FJ Cruiser 2007.jpg"),
                    new Pic("Гоночный болид", "Formel3 racing car 2 amk.jpg")}),
            new Category("Животные", new Pic[]{
                    new Pic("Кошка на снегу", "Felis catus-cat on snow.jpg"),
                    new Pic("Бенгальский котёнок", "BEN Bengalian kitten (4492540155).jpg"),
                    new Pic("Рысёнок", "Lynx kitten.jpg"),
                    new Pic("Лесная кошка", "Felis silvestris silvestris.jpg"),
                    new Pic("Кошка на соломе", "Felis silvestris catus lying on rice straw.jpg")}),
    };

    /** Address of a Commons picture scaled to the given width. Redirects to the real file. */
    static String commonsUrl(String file, int width) {
        try {
            String name = URLEncoder.encode(file, "UTF-8").replace("+", "%20");
            return "https://commons.wikimedia.org/wiki/Special:FilePath/" + name + "?width=" + width;
        } catch (Exception e) {
            return "";
        }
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
