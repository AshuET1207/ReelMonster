package com.example.reelmonster;

import android.app.Application;

import com.example.reelmonster.tracking.ReelCounter;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        // Opens the database and loads today's count.
        ReelCounter.get().init(this);
    }
}