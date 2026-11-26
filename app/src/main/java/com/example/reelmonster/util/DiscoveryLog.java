package com.example.reelmonster.util;

import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** Ring buffer of discovery lines, mirrored to Logcat (tag "ReelMonster"). */
public final class DiscoveryLog {

    private static final String TAG = "ReelMonster";
    private static final int MAX_LINES = 1500;

    private static final ArrayDeque<String> LINES = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    private DiscoveryLog() {}

    public static synchronized void add(String message) {
        Log.d(TAG, message);
        if (LINES.size() >= MAX_LINES) {
            LINES.removeFirst();
        }
        LINES.addLast(TIME.format(new Date()) + " " + message);
    }

    public static synchronized String dump() {
        StringBuilder sb = new StringBuilder();
        for (String line : LINES) {
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    public static synchronized void clear() {
        LINES.clear();
    }
}