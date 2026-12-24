package com.example.stepwise;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public final class DailyReminderWorker extends Worker {
    public DailyReminderWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull @Override public Result doWork() {
        Context c = getApplicationContext();
        String expected = getInputData().getString("uid");
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || expected == null || !expected.equals(user.getUid())
                || !ReminderManager.enabled(c, expected)) return Result.success();
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return Result.success();
        NotificationManagerCompat manager = NotificationManagerCompat.from(c);
        if (!manager.areNotificationsEnabled()) return Result.success();
        String channel = "stepwise_daily_activity";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager system = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            system.createNotificationChannel(new NotificationChannel(channel,
                    c.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT));
        }
        PendingIntent open = PendingIntent.getActivity(c, 0, LoginActivity.newTask(c),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            manager.notify(ReminderManager.NOTIFICATION_ID, new NotificationCompat.Builder(c, channel)
                    .setSmallIcon(R.drawable.ic_stepwise_activity)
                    .setContentTitle(c.getString(R.string.reminder_title))
                    .setContentText(c.getString(R.string.reminder_body))
                    .setContentIntent(open).setAutoCancel(true).build());
        } catch (SecurityException ignored) {
            // Quyền có thể bị thu hồi sau khi kiểm tra.
        }
        return Result.success();
    }
}
