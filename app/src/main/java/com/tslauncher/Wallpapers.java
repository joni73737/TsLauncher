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

/** Online wallpaper presets: each picture is downloaded once and kept on the device. */
final class Wallpapers {
    private Wallpapers() {
    }

    private static File cacheFile(Context c, String id) {
        return new File(c.getCacheDir(), "wallpaper_" + id + ".jpg");
    }

    /**
     * Returns the picture for a preset, downloading it first if it is not saved yet.
     * sampleSize 1 is full size; larger values are smaller and use less memory.
     * Must be called from a background thread. Returns null if the picture is unavailable.
     */
    static Bitmap load(Context c, String id, int sampleSize) {
        File file = cacheFile(c, id);
        try {
            if (!file.exists()) {
                HttpURLConnection conn = (HttpURLConnection) new URL(Prefs.onlineWallpaperUrl(id)).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(15000);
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
