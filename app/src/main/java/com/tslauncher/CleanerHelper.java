package com.tslauncher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.io.File;

/**
 * What a normal (non-system) app can really do on Android TV:
 * - read memory usage;
 * - stop background processes of user-installed apps (killBackgroundProcesses);
 * - clear this launcher's own cache.
 * Clearing other apps' caches needs system privileges and is not possible here.
 */
final class CleanerHelper {
    private CleanerHelper() {
    }

    /** Returns {totalBytes, availableBytes}. */
    static long[] memory(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return new long[]{mi.totalMem, mi.availMem};
    }

    /** Stops background processes of user-installed apps and clears the launcher cache. */
    static int clean(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        PackageManager pm = c.getPackageManager();
        int stopped = 0;
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (ai.packageName.equals(c.getPackageName())) {
                continue;
            }
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) {
                continue; // never touch system services
            }
            am.killBackgroundProcesses(ai.packageName);
            stopped++;
        }
        clearDirectory(c.getCacheDir());
        return stopped;
    }

    private static void clearDirectory(File dir) {
        File[] children = dir == null ? null : dir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            deleteRecursive(child);
        }
    }

    private static void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        file.delete();
    }
}
