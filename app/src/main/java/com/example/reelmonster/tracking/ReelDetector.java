package com.example.reelmonster.tracking;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.example.reelmonster.tracking.DetectorRules.Rule;
import com.example.reelmonster.util.DiscoveryLog;

import java.util.Locale;

/**
 * Decides when the user has moved to a new reel. All tunables are in
 * DetectorRules.
 */
public class ReelDetector {

    private final AccessibilityService service;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable evaluateRunnable = this::evaluate;

    // state
    private boolean onSurface = false;
    private int lastFingerprint = 0;
    private boolean pendingGesture = false;
    private long lastCountAt = 0;

    // debounce
    private boolean scheduled = false;
    private long burstStart = 0;

    private long surfaceExitAt = 0;

    public ReelDetector(AccessibilityService service) {
        this.service = service;
    }

    public void stop() {
        handler.removeCallbacks(evaluateRunnable);
        scheduled = false;
    }

    /** Look at the screen once, e.g. right after entering Instagram or YouTube. */
    public void poke() {
        schedule(false);
    }

    /**
     * The user left the app. Forget the surface but keep the last reel, so
     * returning to it does not recount.
     */
    public void reset() {
        stop();
        exitSurface("left app");
    }
    // ----------------------------------------------------------------- events

    public void onEvent(AccessibilityEvent e) {
        CharSequence pkg = e.getPackageName();
        if (pkg == null)
            return;
        Rule rule = DetectorRules.forPackage(pkg.toString());
        if (rule == null)
            return;

        switch (e.getEventType()) {
            case AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED:
                schedule(false);
                break;

            case AccessibilityEvent.TYPE_VIEW_SCROLLED:
            case AccessibilityEvent.TYPE_VIEW_SELECTED:
                if (isPageSized(e)) {
                    pendingGesture = true;
                    schedule(true);
                }
                break;

            case AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED:
                if (rule.contentChangeTriggers) {
                    schedule(false);
                }
                break;

            default:
                break;
        }
    }

    /**
     * restart=true : debounce, push the check back while the swipe is still moving
     * (but never beyond MAX_WAIT_MS after the burst began).
     * restart=false : throttle, keep an existing timer, otherwise start one.
     */
    private void schedule(boolean restart) {
        long now = SystemClock.uptimeMillis();
        if (!scheduled) {
            burstStart = now;
        } else if (!restart || now - burstStart > DetectorRules.MAX_WAIT_MS) {
            return;
        }
        handler.removeCallbacks(evaluateRunnable);
        handler.postDelayed(evaluateRunnable, DetectorRules.SETTLE_MS);
        scheduled = true;
    }

    // --------------------------------------------------------------- evaluate

    private void evaluate() {
        scheduled = false;
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null)
            return;
        try {
            CharSequence pkg = root.getPackageName();
            Rule rule = pkg == null ? null : DetectorRules.forPackage(pkg.toString());
            if (rule == null) {
                exitSurface("not a target window");
                return;
            }

            Scan scan = new Scan();
            DisplayMetrics dm = service.getResources().getDisplayMetrics();
            walk(root, 0, rule, dm, scan, new int[1]);

            boolean nowOnSurface = !scan.excluded
                    && (scan.surfaceHit || (rule.structuralFallback && scan.structuralHit));

            DiscoveryLog.add("EVAL " + rule.label
                    + " surface=" + scan.surfaceHit
                    + " structural=" + scan.structuralHit
                    + " excluded=" + scan.excluded
                    + " identityNodes=" + scan.identityNodes
                    + " fp=" + Integer.toHexString(scan.fingerprint)
                    + " gesture=" + pendingGesture);

            if (!nowOnSurface) {
                exitSurface("surface not visible");
                return;
            }

            boolean entering = !onSurface;
            onSurface = true;
            long now = SystemClock.uptimeMillis();

            if (entering && now - surfaceExitAt > DetectorRules.REENTER_FORGET_MS) {
                lastFingerprint = 0;
            }

            if (scan.fingerprint != 0) {
                // Strategy A: the reel's identity changed.
                if (scan.fingerprint != lastFingerprint) {
                    lastFingerprint = scan.fingerprint;
                    count(rule, entering ? "identity-enter" : "identity", now);
                }
            } else if (entering || pendingGesture) {
                // Strategy B: no identity to compare, trust the swipe.
                if (entering || now - lastCountAt >= DetectorRules.MIN_GAP_MS) {
                    count(rule, entering ? "enter" : "gesture", now);
                } else {
                    DiscoveryLog.add("SKIP gesture inside min gap");
                }
            }
            pendingGesture = false;
        } finally {
            recycleQuietly(root);
        }
    }

    private void count(Rule rule, String via, long now) {
        lastCountAt = now;
        DiscoveryLog.add("COUNT " + rule.label + " via=" + via);
        ReelCounter.get().onNewReel(rule.label);
    }

    private void exitSurface(String why) {
        if (onSurface) {
            DiscoveryLog.add("EXIT reels surface (" + why + ")");
            surfaceExitAt = SystemClock.uptimeMillis();
        }
        onSurface = false;
        pendingGesture = false;
    }

    // ------------------------------------------------------------------- scan

    private static final class Scan {
        boolean surfaceHit;
        boolean structuralHit;
        boolean excluded;
        int identityNodes;
        int fingerprint;
    }

    /**
     * Walks VISIBLE nodes only. Invisible subtrees (off-screen pages) are skipped.
     */
    private void walk(AccessibilityNodeInfo n, int depth, Rule rule, DisplayMetrics dm,
            Scan scan, int[] visited) {
        if (n == null || visited[0]++ >= DetectorRules.MAX_NODES || depth > DetectorRules.MAX_DEPTH) {
            return;
        }
        if (!n.isVisibleToUser())
            return;

        String id = n.getViewIdResourceName();
        if (id != null) {
            String lid = id.toLowerCase(Locale.ROOT);
            if (matchesAny(lid, rule.excludeIds))
                scan.excluded = true;
            if (matchesAny(lid, rule.surfaceIds))
                scan.surfaceHit = true;
            if (matchesAny(lid, rule.identityIds)) {
                scan.identityNodes++;
                // Sum is order-independent. Only hashes are kept, never the text.
                scan.fingerprint += hashOf(n.getText()) + 31 * hashOf(n.getContentDescription());
            }
        }

        if (n.isScrollable() && n.getClassName() != null
                && matchesAny(n.getClassName().toString().toLowerCase(Locale.ROOT), rule.pagerClasses)
                && coverPercent(n, dm) >= DetectorRules.MIN_PAGER_COVER) {
            scan.structuralHit = true;
        }

        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo child = n.getChild(i);
            if (child != null) {
                walk(child, depth + 1, rule, dm, scan, visited);
                recycleQuietly(child);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private boolean isPageSized(AccessibilityEvent e) {
        AccessibilityNodeInfo src = e.getSource();
        if (src == null)
            return true; // cannot tell, give it the benefit of the doubt
        try {
            return coverPercent(src, service.getResources().getDisplayMetrics()) >= DetectorRules.MIN_PAGER_COVER;
        } finally {
            recycleQuietly(src);
        }
    }

    private static int coverPercent(AccessibilityNodeInfo n, DisplayMetrics dm) {
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        long screen = (long) dm.widthPixels * dm.heightPixels;
        if (screen == 0)
            return 0;
        return (int) ((long) Math.max(0, r.width()) * Math.max(0, r.height()) * 100 / screen);
    }

    private static boolean matchesAny(String haystack, String[] hints) {
        for (String h : hints) {
            if (haystack.contains(h))
                return true;
        }
        return false;
    }

    private static int hashOf(CharSequence cs) {
        return (cs == null || cs.length() == 0) ? 0 : cs.toString().hashCode();
    }

    @SuppressWarnings("deprecation")
    private static void recycleQuietly(AccessibilityNodeInfo n) {
        if (n != null && Build.VERSION.SDK_INT < 33) {
            n.recycle();
        }
    }
}