package com.tslauncher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps TsLauncher in front: when another home launcher (the stock one) is
 * shown, this service opens TsLauncher again. Needs to be enabled once in the
 * TV's accessibility settings; after that it starts with the system.
 */
public class HomeGuardService extends AccessibilityService {

    // Ignore repeated switches closer together than this, so two launchers
    // cannot keep pulling focus from each other.
    private static final long DEBOUNCE_MS = 1500;

    private final Set<String> otherHomes = new HashSet<>();
    private long lastLaunchAt = 0;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        refreshOtherHomes();
        launchSelf();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        String name = pkg.toString();
        if (name.equals(getPackageName())) return;
        if (otherHomes.isEmpty()) refreshOtherHomes();
        if (otherHomes.contains(name)) {
            launchSelf();
        }
    }

    @Override
    public void onInterrupt() {
        // Nothing to interrupt: we do not give spoken or haptic feedback.
    }

    private void refreshOtherHomes() {
        otherHomes.clear();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> list = getPackageManager().queryIntentActivities(home, 0);
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (!pkg.equals(getPackageName())) {
                otherHomes.add(pkg);
            }
        }
    }

    private void launchSelf() {
        long now = SystemClock.uptimeMillis();
        if (now - lastLaunchAt < DEBOUNCE_MS) return;
        lastLaunchAt = now;
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        try {
            startActivity(i);
        } catch (RuntimeException ignored) {
            // The activity could not be started right now; the next event retries.
        }
    }
}
