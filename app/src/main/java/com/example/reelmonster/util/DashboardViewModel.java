package com.example.reelmonster.ui;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.reelmonster.data.AppDatabase;
import com.example.reelmonster.data.DailyStats;
import com.example.reelmonster.data.StatsDao;

import java.time.LocalDate;
import java.util.List;

public class DashboardViewModel extends AndroidViewModel {

    private final MutableLiveData<String> todayDate =
            new MutableLiveData<>(LocalDate.now().toString());

    /** Today's row, or null while there is none yet. */
    public final LiveData<DailyStats> today;

    /** Rows for the last 7 days (today and the 6 days before), oldest first. Days without data are absent. */
    public final LiveData<List<DailyStats>> week;

    public DashboardViewModel(@NonNull Application app) {
        super(app);
        StatsDao dao = AppDatabase.get(app).statsDao();
        today = Transformations.switchMap(todayDate, d -> dao.observeDay(d));
        week = Transformations.switchMap(todayDate,
                d -> dao.observeSince(LocalDate.parse(d).minusDays(6).toString()));
    }

    public String getTodayDate() {
        return todayDate.getValue();
    }

    /** Call when the screen starts or the date/time changes. */
    public void refreshDate() {
        String now = LocalDate.now().toString();
        if (!now.equals(todayDate.getValue())) {
            todayDate.setValue(now);
        }
    }
}