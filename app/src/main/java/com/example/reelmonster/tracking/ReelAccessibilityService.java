package com.example.reelmonster.tracking;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.reelmonster.overlay.OverlayLauncher;
import com.example.reelmonster.util.DiscoveryLog;

/**
 * Two modes:
 *  - idle:   only window-change events (cheap). Used to notice when Instagram/YouTube comes to the front.
 *  - active: scroll, select and content events too. Used while one of the two apps is in front.
 * The real foreground app is read from the active window, not from event packages.
 */
public class ReelAccessibilityService extends AccessibilityService {

    private static final String PKG_IG = "com.instagram.android";
    private static final String PKG_YT = "com.google.android.youtube";

    private static final long FG_DEBOUNCE_MS = 250;
    private static final long FG_RETRY_MS = 400;
    private static final int FG_MAX_RETRIES = 3;

    private static final int IDLE_TYPES = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
    private static final int ACTIVE_TYPES = IDLE_TYPES
            | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            | AccessibilityEvent.TYPE_VIEW_SCROLLED
            | AccessibilityEvent.TYPE_VIEW_SELECTED;

    private static final int MAX_NODES = 250;
    private static final int MAX_DEPTH = 30;

    private static volatile ReelAccessibilityService instance;

    public static boolean isConnected() {
        return instance != null;
    }

    /** Dump the current screen's tree now (bubble long-press). Handy after an app update. */
    public static void dumpNow() {
        ReelAccessibilityService s = instance;
        if (s == null) {
            DiscoveryLog.add("dumpNow: accessibility service not connected");
        } else {
            s.dumpTree("MANUAL");
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable foregroundCheck = this::checkForeground;
    private ReelDetector detector;
    private int fgRetries = 0;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        detector = new ReelDetector(this);

        ForegroundTracker.get().set(false);
        setEventMode(false);

        DiscoveryLog.add("=== service connected sdk=" + Build.VERSION.SDK_INT
                + " IG=" + versionOf(PKG_IG) + " YT=" + versionOf(PKG_YT) + " ===");

        ReelCounter.get().refresh();
        OverlayLauncher.startIfWanted(this);
        scheduleForegroundCheck();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        shutdown();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        shutdown();
        super.onDestroy();
    }

    private void shutdown() {
        instance = null;
        handler.removeCallbacksAndMessages(null);
        if (detector != null) {
            detector.stop();
            detector = null;
        }
        // Counting has stopped, so the bubble should go away too.
        ForegroundTracker.get().set(false);
    }

    @Override
    public void onInterrupt() {
    }

    // ------------------------------------------------------------------- events

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        boolean target = isTarget(pkg);

        // A window changed. Re-check who is in front, unless this is just a pop-up
        // inside the app we already know is in front.
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && !(target && ForegroundTracker.get().isInTarget())) {
            scheduleForegroundCheck();
        }

        if (!target) return;

        if (detector != null) {
            detector.onEvent(e);
        }
        if (DetectorRules.DISCOVERY_LOGGING) {
            logEvent(e, pkg);
        }
    }

    // --------------------------------------------------------------- foreground

    private void scheduleForegroundCheck() {
        fgRetries = 0;
        handler.removeCallbacks(foregroundCheck);
        handler.postDelayed(foregroundCheck, FG_DEBOUNCE_MS);
    }

    private void checkForeground() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            // Mid-transition. Try again shortly.
            if (fgRetries++ < FG_MAX_RETRIES) {
                handler.postDelayed(foregroundCheck, FG_RETRY_MS);
            }
            return;
        }
        CharSequence pkg = root.getPackageName();
        applyForeground(pkg != null && isTarget(pkg.toString()));
    }

    private void applyForeground(boolean inTarget) {
        if (inTarget == ForegroundTracker.get().isInTarget()) return;

        DiscoveryLog.add("FOREGROUND " + (inTarget ? "target app" : "other app"));
        ForegroundTracker.get().set(inTarget);
        setEventMode(inTarget);

        if (inTarget) {
            OverlayLauncher.startIfWanted(this);   // revives the bubble if it was killed
            if (detector != null) detector.poke();
        } else if (detector != null) {
            detector.reset();
        }
    }

    private void setEventMode(boolean active) {
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) return;
        int types = active ? ACTIVE_TYPES : IDLE_TYPES;
        if (info.eventTypes == types) return;
        info.eventTypes = types;
        setServiceInfo(info);
    }

    // ------------------------------------------------------------------ logging

    private void logEvent(AccessibilityEvent e, String pkg) {
        AccessibilityNodeInfo n = e.getSource();
        String src = n == null ? "-"
                : shortId(n.getViewIdResourceName()) + "/" + shortClass(n.getClassName());
        DiscoveryLog.add(AccessibilityEvent.eventTypeToString(e.getEventType()).replace("TYPE_", "")
                + " " + shortPkg(pkg) + " cls=" + shortClass(e.getClassName()) + " src=" + src);
    }

    private void dumpTree(String reason) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            DiscoveryLog.add("TREE(" + reason + ") no active window");
            return;
        }
        String pkg = String.valueOf(root.getPackageName());
        if (!isTarget(pkg)) {
            DiscoveryLog.add("TREE(" + reason + ") skipped, active window is " + pkg);
            return;
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        DiscoveryLog.add("TREE(" + reason + ") " + shortPkg(pkg)
                + " screen=" + dm.widthPixels + "x" + dm.heightPixels);
        int[] count = {0};
        walk(root, 0, dm, count);
        DiscoveryLog.add("TREE end, visited " + count[0] + " nodes");
    }

    /** Prints only visible nodes that have an ID, scroll, or are selected. Text is logged as hash only. */
    private void walk(AccessibilityNodeInfo n, int depth, DisplayMetrics dm, int[] count) {
        if (n == null || count[0] >= MAX_NODES || depth > MAX_DEPTH) return;
        count[0]++;

        String id = n.getViewIdResourceName();
        if ((id != null || n.isScrollable() || n.isSelected()) && n.isVisibleToUser()) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            long screen = (long) dm.widthPixels * dm.heightPixels;
            long cover = screen == 0 ? 0 : (long) r.width() * r.height() * 100 / screen;

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(depth, 10); i++) sb.append("  ");
            sb.append('d').append(depth).append(' ').append(shortClass(n.getClassName()))
                    .append(" id=").append(shortId(id));
            if (n.isScrollable()) sb.append(" [scrollable]");
            if (n.isSelected()) sb.append(" [selected]");
            sb.append(' ').append(r.flattenToString()).append(" cover=").append(cover).append('%');
            appendSig(sb, " text", n.getText());
            appendSig(sb, " desc", n.getContentDescription());
            DiscoveryLog.add(sb.toString());
        }

        for (int i = 0; i < n.getChildCount(); i++) {
            walk(n.getChild(i), depth + 1, dm, count);
        }
    }

    private static void appendSig(StringBuilder sb, String label, CharSequence value) {
        if (value == null || value.length() == 0) return;
        sb.append(label).append("=len").append(value.length())
                .append('#').append(Integer.toHexString(value.toString().hashCode()));
    }

    // ------------------------------------------------------------------ helpers

    private String versionOf(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException ex) {
            return "not installed";
        }
    }

    private static boolean isTarget(String pkg) {
        return PKG_IG.equals(pkg) || PKG_YT.equals(pkg);
    }

    private static String shortPkg(String pkg) {
        if (PKG_IG.equals(pkg)) return "IG";
        if (PKG_YT.equals(pkg)) return "YT";
        return pkg;
    }

    private static String shortClass(CharSequence cls) {
        if (cls == null) return "-";
        String s = cls.toString();
        int dot = s.lastIndexOf('.');
        return dot >= 0 ? s.substring(dot + 1) : s;
    }

    private static String shortId(String id) {
        if (id == null) return "-";
        int slash = id.indexOf(":id/");
        return slash >= 0 ? id.substring(slash + 4) : id;
    }
}