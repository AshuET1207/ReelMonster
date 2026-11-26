package com.example.reelmonster.util;

public final class TimeFormat {

    private TimeFormat() {}

    /** 4_320_000 ms -> "1h 12m", 90_000 -> "1m", 20_000 -> "20s", 0 -> "0m". */
    public static String format(long millis) {
        if (millis <= 0) return "0m";
        if (millis < 60_000) return (millis / 1000) + "s";
        long totalMinutes = millis / 60_000;
        long hours = totalMinutes / 60;
        long minutes = totalMinutes % 60;
        return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
    }
}