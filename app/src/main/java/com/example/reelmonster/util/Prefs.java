package com.example.reelmonster.util;

import android.content.Context;
import android.content.SharedPreferences;

public final class Prefs {

    public static final String KEY_MONSTER = "monster_enabled";
    public static final String KEY_ALWAYS = "always_show";
    private static final String KEY_RIGHT = "anchor_right";
    private static final String KEY_Y = "anchor_y";

    private static Prefs instance;
    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("reelmonster", Context.MODE_PRIVATE);
    }

    public static synchronized Prefs get(Context c) {
        if (instance == null) instance = new Prefs(c);
        return instance;
    }

    /** User wants the bubble. Counting works either way. */
    public boolean isMonsterEnabled() {
        return sp.getBoolean(KEY_MONSTER, true);
    }

    public void setMonsterEnabled(boolean v) {
        sp.edit().putBoolean(KEY_MONSTER, v).apply();
    }

    /** true = show over every app, not just Instagram and YouTube. */
    public boolean isAlwaysShow() {
        return sp.getBoolean(KEY_ALWAYS, false);
    }

    public void setAlwaysShow(boolean v) {
        sp.edit().putBoolean(KEY_ALWAYS, v).apply();
    }

    public boolean isAnchorRight() {
        return sp.getBoolean(KEY_RIGHT, true);
    }

    /** Vertical position as 0..1 of the available height. */
    public float getAnchorY() {
        return sp.getFloat(KEY_Y, 0.33f);
    }

    public void saveAnchor(boolean right, float y) {
        sp.edit().putBoolean(KEY_RIGHT, right).putFloat(KEY_Y, y).apply();
    }

    public void registerChangeListener(SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp.registerOnSharedPreferenceChangeListener(l);
    }

    public void unregisterChangeListener(SharedPreferences.OnSharedPreferenceChangeListener l) {
        sp.unregisterOnSharedPreferenceChangeListener(l);
    }
}