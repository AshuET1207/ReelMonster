package com.example.reelmonster.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface StatsDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(DailyStats stats);

    @Query("SELECT * FROM daily_stats WHERE date = :date LIMIT 1")
    DailyStats getDay(String date);

    @Query("SELECT * FROM daily_stats WHERE date = :date LIMIT 1")
    LiveData<DailyStats> observeDay(String date);

    /** Rows from fromDate (inclusive, "yyyy-MM-dd") onward, oldest first. Used by the Stage 6 chart. */
    @Query("SELECT * FROM daily_stats WHERE date >= :fromDate ORDER BY date ASC")
    LiveData<List<DailyStats>> observeSince(String fromDate);

    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT 7")
    LiveData<List<DailyStats>> observeLast7();

    @Query("DELETE FROM daily_stats WHERE date = :date")
    void deleteDay(String date);
}