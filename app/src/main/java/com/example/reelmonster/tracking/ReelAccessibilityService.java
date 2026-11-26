package com.example.reelmonster.tracking;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import main.java.com.example.reelmonster.tracking.DetectorRules;
import main.java.com.example.reelmonster.tracking.ReelDetector;

import com.example.reelmonster.util.DiscoveryLog;

/**
 * Note: AccessibilityNodeInfo.recycle() is skipped on purpose to keep the spike
 * short. On Android 12 and older that only adds a little GC churn.
 */
public class ReelAccessibilityService extends AccessibilityService {

    private static final String PKG_IG = "com.instagram.android";
    private static final String PKG_YT = "com.google.android.youtube";

    private static final long SETTLE_DELAY_MS = 600;
    private static final int MAX_NODES = 250;
    private static final int MAX_DEPTH = 30;

    private static volatile ReelAccessibilityService instance;

    private ReelDetector detector;

    public static boolean isConnected() {
        return instance != null;
    }

    /** Dump the current screen's tree now (called from the bubble long-press). */
    public static void dumpNow() {
        ReelAccessibilityService s = instance;
        if (s == null) {
            DiscoveryLog.add("dumpNow: accessibility service not connected");
        } else {
            s.dumpTree("MANUAL");
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable settledDump = () -> dumpTree("SETTLED");

    private String lastContentKey = "";
    private int contentRepeats = 0;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        DiscoveryLog.add("=== service connected (sdk " + Build.VERSION.SDK_INT + ") ===");
        detector = new ReelDetector(this);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        if (detector != null) {
            detector.stop();
            detector = null;
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        handler.removeCallbacks(settledDump);
        if (detector != null) {
            detector.stop();
            detector = null;
        }
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
    }

    // ----------------------------------------------------------------- events

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null)
            return;
        String pkg = e.getPackageName().toString();
        if (!isTarget(pkg))
            return;
        if (detector != null) {
            detector.onEvent(e);
        }
        if (!DetectorRules.DISCOVERY_LOGGING) {
            return; // skip the verbose Stage 3 logging and tree dumps
        }

        int type = e.getEventType();
        String name = AccessibilityEvent.eventTypeToString(type).replace("TYPE_", "");
        String src = describeSource(e);
        String cls = shortClass(e.getClassName());

        // Content-changed events fire constantly (progress bars etc.).
        // Collapse identical consecutive ones into a single line.
        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            String key = cls + "|" + src + "|" + e.getContentChangeTypes();
            if (key.equals(lastContentKey)) {
                contentRepeats++;
                return;
            }
            lastContentKey = key;
            String dup = contentRepeats > 0 ? "  [previous line repeated +" + contentRepeats + "]" : "";
            contentRepeats = 0;
            DiscoveryLog.add(name + " " + shortPkg(pkg) + " cls=" + cls + " " + src
                    + " changeTypes=" + e.getContentChangeTypes() + dup);
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append(name).append(' ').append(shortPkg(pkg))
                .append(" cls=").append(cls).append(' ').append(src);

        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            sb.append(" scrollY=").append(e.getScrollY());
            if (Build.VERSION.SDK_INT >= 28) {
                sb.append(" dY=").append(e.getScrollDeltaY());
            }
            sb.append(" idx=").append(e.getFromIndex()).append('-').append(e.getToIndex())
                    .append(" of=").append(e.getItemCount());
        } else if (type == AccessibilityEvent.TYPE_VIEW_SELECTED) {
            sb.append(" idx=").append(e.getCurrentItemIndex())
                    .append(" of=").append(e.getItemCount());
        }
        DiscoveryLog.add(sb.toString());

        // A swipe usually shows up as one of these. Dump the tree once things settle.
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED
                || type == AccessibilityEvent.TYPE_VIEW_SELECTED
                || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            handler.removeCallbacks(settledDump);
            handler.postDelayed(settledDump, SETTLE_DELAY_MS);
        }
    }

    // ------------------------------------------------------------- tree dump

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
        int[] count = { 0 };
        walk(root, 0, dm, count);
        DiscoveryLog.add("TREE end, visited " + count[0] + " nodes");
    }

    /**
     * Prints only nodes that carry an ID, are scrollable, or are selected, and are
     * visible.
     */
    private void walk(AccessibilityNodeInfo n, int depth, DisplayMetrics dm, int[] count) {
        if (n == null || count[0] >= MAX_NODES || depth > MAX_DEPTH)
            return;
        count[0]++;

        String id = n.getViewIdResourceName();
        boolean interesting = id != null || n.isScrollable() || n.isSelected();

        if (interesting && n.isVisibleToUser()) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            long screenArea = (long) dm.widthPixels * dm.heightPixels;
            long cover = screenArea == 0 ? 0 : (long) r.width() * r.height() * 100 / screenArea;

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(depth, 10); i++)
                sb.append("  ");
            sb.append('d').append(depth).append(' ')
                    .append(shortClass(n.getClassName()))
                    .append(" id=").append(shortId(id));
            if (n.isScrollable())
                sb.append(" [scrollable]");
            if (n.isSelected())
                sb.append(" [selected]");
            sb.append(' ').append(r.flattenToString()).append(" cover=").append(cover).append('%');
            appendSig(sb, " text", n.getText());
            appendSig(sb, " desc", n.getContentDescription());
            DiscoveryLog.add(sb.toString());
        }

        for (int i = 0; i < n.getChildCount(); i++) {
            walk(n.getChild(i), depth + 1, dm, count);
        }
    }

    /** Logs length and hash only, never the text itself. Same hash = same text. */
    private static void appendSig(StringBuilder sb, String label, CharSequence value) {
        if (value == null || value.length() == 0)
            return;
        sb.append(label).append("=len").append(value.length())
                .append("#").append(Integer.toHexString(value.toString().hashCode()));
    }

    // ---------------------------------------------------------------- helpers

    private static String describeSource(AccessibilityEvent e) {
        AccessibilityNodeInfo n = e.getSource();
        if (n == null)
            return "src=none";
        return "src=" + shortId(n.getViewIdResourceName()) + "/" + shortClass(n.getClassName());
    }

    private static boolean isTarget(String pkg) {
        return PKG_IG.equals(pkg) || PKG_YT.equals(pkg);
    }

    private static String shortPkg(String pkg) {
        if (PKG_IG.equals(pkg))
            return "IG";
        if (PKG_YT.equals(pkg))
            return "YT";
        return pkg;
    }

    private static String shortClass(CharSequence cls) {
        if (cls == null)
            return "-";
        String s = cls.toString();
        int dot = s.lastIndexOf('.');
        return dot >= 0 ? s.substring(dot + 1) : s;
    }

    private static String shortId(String id) {
        if (id == null)
            return "-";
        int slash = id.indexOf(":id/");
        return slash >= 0 ? id.substring(slash + 4) : id;
    }
}