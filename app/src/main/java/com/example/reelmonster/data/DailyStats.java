package com.example.reelmonster.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "daily_stats")
public class DailyStats {

    /** ISO date, e.g. 2026-11-25 */
    @PrimaryKey
    @NonNull
    public String date = "";

    public int count;

    /** Total time spent on reels that day, in milliseconds. */
    public long millisLost;
}