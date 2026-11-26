package com.example.reelmonster.tracking;

import java.util.concurrent.CopyOnWriteArrayList;

/** Is Instagram or YouTube the app on screen right now? Updated by the accessibility service. */
public final class ForegroundTracker {

    public interface Listener {
        void onTargetChanged(boolean inTarget);
    }

    private static final ForegroundTracker INSTANCE = new ForegroundTracker();

    public static ForegroundTracker get() {
        return INSTANCE;
    }

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile boolean inTarget = false;

    private ForegroundTracker() {}

    public boolean isInTarget() {
        return inTarget;
    }

    public void addListener(Listener l) {
        listeners.addIfAbsent(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Main thread only. */
    public void set(boolean value) {
        if (inTarget == value) return;
        inTarget = value;
        for (Listener l : listeners) {
            l.onTargetChanged(value);
        }
    }
}