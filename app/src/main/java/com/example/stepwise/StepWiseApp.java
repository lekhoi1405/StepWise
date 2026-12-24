package com.example.stepwise;

import android.app.Application;
import androidx.appcompat.app.AppCompatDelegate;

public class StepWiseApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(getSharedPreferences("ui", MODE_PRIVATE)
                .getInt("night", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
    }
}