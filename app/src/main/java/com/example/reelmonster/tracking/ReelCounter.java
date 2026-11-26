package com.example.reelmonster.tracking;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.example.reelmonster.data.AppDatabase;
import com.example.reelmonster.util.DiscoveryLog;

import java.time.LocalDate;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Today's count, shared with the bubble. The database is the source of truth.
 * Listeners are always called on the main thread.
 */
public final class ReelCounter {

    public interface Listener {
        void onCountChanged(int count, boolean increased);
    }

    private static final ReelCounter INSTANCE = new ReelCounter();

    public static ReelCounter get() {
        return INSTANCE;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile int count = 0;
    private volatile SessionTracker tracker;

    private ReelCounter() {}

    /** Call once from App.onCreate(). */
    public synchronized void init(Context context) {
        if (tracker != null) return;
        tracker = new SessionTracker(AppDatabase.get(context).statsDao());
        refresh();
    }

    public void addListener(Listener l) {
        listeners.addIfAbsent(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public int getCount() {
        return count;
    }

    /** Re-read today's row. Use after midnight or a clock change. */
    public void refresh() {
        SessionTracker t = tracker;
        if (t == null) return;
        t.loadToday(today(), this::publish);
    }

    /** Called by ReelDetector, on the main thread. */
    public void onNewReel(String source) {
        SessionTracker t = tracker;
        if (t == null) {
            DiscoveryLog.add("COUNT dropped, ReelCounter not initialised");
            return;
        }
        // Take both timestamps now so a slow database never skews them.
        t.onNewReel(SystemClock.elapsedRealtime(), today(), this::publish);
    }

    /** Wipes today's stats. Handy while testing. A proper setting comes in Stage 8. */
    public void resetToday() {
        SessionTracker t = tracker;
        if (t == null) return;
        t.resetToday(today(), this::publish);
    }

    // Runs on the tracker's worker thread.
    private void publish(int newCount, long millisLost, boolean increased) {
        count = newCount;
        main.post(() -> {
            for (Listener l : listeners) {
                l.onCountChanged(newCount, increased);
            }
        });
    }

    private static String today() {
        return LocalDate.now().toString(); // "yyyy-MM-dd", device time zone
    }
}