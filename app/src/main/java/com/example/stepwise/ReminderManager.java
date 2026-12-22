package com.example.stepwise;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.core.app.NotificationManagerCompat;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Operation;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;

final class ReminderManager {
    static final String WORK = "stepwise_daily_reminder";
    static final int NOTIFICATION_ID = 7201;
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("stepwise_reminder", Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c, String uid) {
        return uid != null && uid.equals(prefs(c).getString("uid", null));
    }
    static boolean hasConfiguration(Context c) {
        return prefs(c).getString("uid", null) != null;
    }
    static int hour(Context c) { return prefs(c).getInt("hour", 8); }
    static int minute(Context c) { return prefs(c).getInt("minute", 0); }
    static Operation schedule(Context c, String uid, int hour, int minute) {
        Context app = c.getApplicationContext();
        long delay = ReminderSchedule.delayMillis(ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")), hour, minute);
        Data input = new Data.Builder().putString("uid", uid).build();
        PeriodicWorkRequest work = new PeriodicWorkRequest.Builder(
                DailyReminderWorker.class, 24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS).setInputData(input).build();
        prefs(app).edit().putString("uid", uid).putInt("hour", hour).putInt("minute", minute).apply();
        return WorkManager.getInstance(app).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.REPLACE, work);
    }
    static void cancel(Context c) {
        Context app = c.getApplicationContext();
        prefs(app).edit().clear().apply();
        WorkManager.getInstance(app).cancelUniqueWork(WORK);
        NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
    }
    static void cancelIfDifferent(Context c, String uid) {
        String owner = prefs(c).getString("uid", null);
        if (owner != null && !owner.equals(uid)) cancel(c);
    }
}
