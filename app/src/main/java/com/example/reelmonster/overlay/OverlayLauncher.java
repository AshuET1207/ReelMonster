package com.example.reelmonster.overlay;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.reelmonster.util.DiscoveryLog;
import com.example.reelmonster.util.Prefs;

/** One place that decides whether the bubble service should run, and starts or stops it. */
public final class OverlayLauncher {

    private OverlayLauncher() {}

    /** Starts the bubble service if the user wants it and nothing is missing. Safe to call often. */
    public static void startIfWanted(Context c) {
        if (!Prefs.get(c).isMonsterEnabled()) return;
        if (!Settings.canDrawOverlays(c)) return;
        if (OverlayService.isRunning()) return;
        try {
            ContextCompat.startForegroundService(c,
                    new Intent(c, OverlayService.class).setAction(OverlayService.ACTION_START));
        } catch (RuntimeException ex) {
            // Android 12+ can refuse a foreground service start from the background.
            DiscoveryLog.add("Overlay start refused: " + ex);
        }
    }

    /** The user's on/off choice. Remembered, and used by every automatic restart. */
    public static void setEnabled(Context c, boolean enabled) {
        Prefs.get(c).setMonsterEnabled(enabled);
        if (enabled) {
            startIfWanted(c);
        } else {
            c.stopService(new Intent(c, OverlayService.class));
        }
    }
}