package com.tslauncher;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Checks GitHub for a newer release of the launcher, downloads its APK and hands it to the system
 * installer. Each release publishes update.json next to the APK (see .github/workflows/build.yml).
 * The new APK must be signed with the same key as the installed one, or Android refuses it.
 */
final class UpdateChecker {
    /**
     * Rolling releases that CI rewrites on every push to main (see .github/workflows/build.yml).
     * Fixed addresses, so they do not depend on which release is "latest". One per app build:
     * the TV build and the Android 8.1 build (package com.tslauncher.android81) each get their own APK.
     */
    static final String MANIFEST_URL_TV =
            "https://github.com/joni73737/TsLauncher/releases/download/latest-build/update.json";
    static final String MANIFEST_URL_ANDROID81 =
            "https://github.com/joni73737/TsLauncher/releases/download/latest-build/update-android81.json";

    /** The manifest that matches the app currently running. */
    static String manifestUrl(Context c) {
        return c.getPackageName().endsWith(".android81") ? MANIFEST_URL_ANDROID81 : MANIFEST_URL_TV;
    }

    /** A newer build: its version code, its name, and where its APK is. */
    static final class Update {
        final int versionCode;
        final String versionName;
        final String apkUrl;

        Update(int versionCode, String versionName, String apkUrl) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.apkUrl = apkUrl;
        }
    }

    private UpdateChecker() {
    }

    /** Reads the manifest and returns the build if it is newer than the installed one, otherwise null. */
    static Update fetchNewer(Context c) throws Exception {
        JSONObject o = new JSONObject(readText(manifestUrl(c)));
        Update u = new Update(o.getInt("versionCode"), o.optString("versionName", "?"), o.getString("apk"));
        PackageInfo installed = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
        return u.versionCode > installed.versionCode ? u : null;
    }

    /** Told how many bytes have arrived out of the total (-1 when the server does not say). */
    interface Progress {
        void onProgress(long done, long total);
    }

    static void download(Update update, File dest, Progress progress) throws IOException {
        File dir = dest.getParentFile();
        if (dir != null) {
            dir.mkdirs();
        }
        HttpURLConnection conn = open(update.apkUrl);
        long total = conn.getContentLength();
        long done = 0;
        try (InputStream in = conn.getInputStream(); OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (progress != null) {
                    progress.onProgress(done, total);
                }
            }
        } finally {
            conn.disconnect();
        }
    }

    /** Gives the APK to the system installer as a session; the user confirms on the TV. */
    static void install(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                session.fsync(out);
            }
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }
            PendingIntent result = PendingIntent.getBroadcast(c, id, new Intent(c, InstallReceiver.class), flags);
            session.commit(result.getIntentSender());
        } catch (IOException | RuntimeException e) {
            session.abandon();
            throw e;
        } finally {
            session.close();
        }
    }

    private static String readText(String url) throws IOException {
        HttpURLConnection conn = open(url);
        try (InputStream in = conn.getInputStream()) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bytes.write(buf, 0, n);
            }
            return bytes.toString("UTF-8");
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(60000);
        conn.setInstanceFollowRedirects(true);
        return conn;
    }
}
