package com.tslauncher;

import android.graphics.drawable.Drawable;

final class AppInfo {
    final String pkg;
    final String label;
    final Drawable icon;
    /** The wide TV banner the app provides, or null. */
    Drawable banner;

    AppInfo(String pkg, String label, Drawable icon) {
        this.pkg = pkg;
        this.label = label;
        this.icon = icon;
    }
}
