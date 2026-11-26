package com.example.reelmonster.tracking;

import com.example.reelmonster.data.DailyStats;
import com.example.reelmonster.data.StatsDao;
import com.example.reelmonster.util.DiscoveryLog;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Turns "a new reel appeared" into database rows.
 * Every public method runs on a single background thread, so the callbacks
 * also arrive on that thread. Never call these from a thread that needs the result.
 */
public final class SessionTracker {

    public interface Callback {
        void onStats(int count, long millisLost, boolean increased);
    }

    /** Credit given to a reel the moment it appears. */
    public static final long ESTIMATE_MS = 25_000;
    /** A single reel never counts for more than this, so a paused reel can't inflate the total. */
    public static final long DWELL_CAP_MS = 120_000;
    /** A longer gap than this starts a new session: the previous reel keeps its estimate. */
    public static final long SESSION_GAP_MS = 5 * 60_000L;

    private final StatsDao dao;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    // Only touched on the worker thread.
    private long lastReelElapsed = -1;
    private String lastReelDate = null;

    public SessionTracker(StatsDao dao) {
        this.dao = dao;
    }

    /** Read today's row (or zeros) and report it. */
    public void loadToday(String today, Callback cb) {
        worker.execute(() -> {
            try {
                DailyStats s = loadOrNew(today);
                cb.onStats(s.count, s.millisLost, false);
            } catch (Exception ex) {
                DiscoveryLog.add("STORE load failed: " + ex);
            }
        });
    }

    /**
     * @param elapsedNow SystemClock.elapsedRealtime() taken when the reel was detected
     * @param today      ISO date taken at the same moment ("yyyy-MM-dd")
     */
    public void onNewReel(long elapsedNow, String today, Callback cb) {
        worker.execute(() -> {
            try {
                DailyStats todayRow = loadOrNew(today);

                // Fix the previous reel's provisional credit with the real gap.
                if (lastReelElapsed >= 0 && lastReelDate != null) {
                    long gap = elapsedNow - lastReelElapsed;
                    if (gap <= SESSION_GAP_MS) {
                        long correction = Math.min(gap, DWELL_CAP_MS) - ESTIMATE_MS;
                        if (lastReelDate.equals(today)) {
                            todayRow.millisLost = Math.max(0, todayRow.millisLost + correction);
                        } else {
                            // Midnight passed between the two reels: fix yesterday's row.
                            DailyStats prev = loadOrNew(lastReelDate);
                            prev.millisLost = Math.max(0, prev.millisLost + correction);
                            dao.upsert(prev);
                        }
                    }
                }

                todayRow.count++;
                todayRow.millisLost += ESTIMATE_MS;
                dao.upsert(todayRow);

                lastReelElapsed = elapsedNow;
                lastReelDate = today;

                DiscoveryLog.add("STORE " + today + " count=" + todayRow.count
                        + " lost=" + (todayRow.millisLost / 1000) + "s");
                cb.onStats(todayRow.count, todayRow.millisLost, true);
            } catch (Exception ex) {
                DiscoveryLog.add("STORE write failed: " + ex);
            }
        });
    }

    public void resetToday(String today, Callback cb) {
        worker.execute(() -> {
            try {
                dao.deleteDay(today);
                lastReelElapsed = -1;
                lastReelDate = null;
                cb.onStats(0, 0, false);
            } catch (Exception ex) {
                DiscoveryLog.add("STORE reset failed: " + ex);
            }
        });
    }

    private DailyStats loadOrNew(String date) {
        DailyStats s = dao.getDay(date);
        if (s == null) {
            s = new DailyStats();
            s.date = date;
        }
        return s;
    }
}