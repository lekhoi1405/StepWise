package com.example.stepwise;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.util.UUID;
import java.util.List;

/** Foreground Service ghi buổi chạy: GPS, bước, pace, nhịp bước. */
public class TrackingService extends Service implements SensorEventListener {
    static final String ACTION_START = "com.example.stepwise.action.START_RUN";
    static final String ACTION_STOP = "com.example.stepwise.action.STOP_RUN";
    private static final String CHANNEL_ID = "run_tracking";
    private static final int NOTIFICATION_ID = 1001;

    interface Listener {
        void onSnapshot(Snapshot snapshot);
    }

    static final class Snapshot {
        final boolean running;
        final String runId;
        final long startedAtMillis;
        final long elapsedSeconds;
        final double distanceMeters;
        final double averagePace;
        final double currentPace;
        final double cadence;
        final long steps;
        final boolean hasFix;
        final List<double[]> route;

        Snapshot(boolean running, String runId, long startedAtMillis, long elapsedSeconds,
                 double distanceMeters, double averagePace, double currentPace,
                 double cadence, long steps, boolean hasFix, List<double[]> route) {
            this.running = running;
            this.runId = runId;
            this.startedAtMillis = startedAtMillis;
            this.elapsedSeconds = elapsedSeconds;
            this.distanceMeters = distanceMeters;
            this.averagePace = averagePace;
            this.currentPace = currentPace;
            this.cadence = cadence;
            this.steps = steps;
            this.hasFix = hasFix;
            this.route = route;
        }
    }

    private static Listener listener;
    private static Snapshot lastSnapshot;

    static void setListener(Listener value) {
        listener = value;
        if (value != null && lastSnapshot != null) {
            value.onSnapshot(lastSnapshot);
        }
    }

    static Snapshot lastSnapshot() {
        return lastSnapshot;
    }

    /** Xóa kết quả buổi đã kết thúc trước khi bắt đầu buổi mới. */
    static void clearFinished() {
        if (lastSnapshot != null && !lastSnapshot.running) {
            lastSnapshot = null;
        }
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            publish();
            handler.postDelayed(this, 1000);
        }
    };

    private FusedLocationProviderClient locationClient;
    private LocationCallback locationCallback;
    private SensorManager sensorManager;
    private RunMetrics metrics = new RunMetrics();
    private boolean running;
    private boolean hasFix;
    private String runId;
    private long startedAtMillis;
    private long startElapsed;
    private long endElapsed;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            if (!running) {
                beginRun();
            }
        } else {
            finishRun();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        finishRun();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void beginRun() {
        createChannel();
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        metrics = new RunMetrics();
        running = true;
        hasFix = false;
        runId = UUID.randomUUID().toString();
        startedAtMillis = System.currentTimeMillis();
        startElapsed = SystemClock.elapsedRealtime();
        startLocation();
        startSteps();
        publish();
        handler.postDelayed(ticker, 1000);
    }

    private void finishRun() {
        if (!running) {
            return;
        }
        running = false;
        endElapsed = SystemClock.elapsedRealtime();
        handler.removeCallbacks(ticker);
        if (locationClient != null && locationCallback != null) {
            locationClient.removeLocationUpdates(locationCallback);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        publish();
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
    }

    @SuppressLint("MissingPermission") // Activity đã xin quyền trước khi khởi động service
    private void startLocation() {
        locationClient = LocationServices.getFusedLocationProviderClient(this);
        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2000L)
                .setMinUpdateIntervalMillis(1000L)
                .build();
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                for (Location location : result.getLocations()) {
                    long time = location.getElapsedRealtimeNanos() / 1_000_000L;
                    float accuracy = location.hasAccuracy() ? location.getAccuracy() : Float.MAX_VALUE;
                    if (metrics.addPoint(location.getLatitude(), location.getLongitude(), accuracy, time)) {
                        hasFix = true;
                    }
                }
                publish();
            }
        };
        try {
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        } catch (SecurityException ignored) {
            // Không có quyền vị trí: vẫn đếm thời gian và bước
        }
    }

    private void startSteps() {
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor sensor = sensorManager == null
                ? null : sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (sensor == null) {
            return;
        }
        try {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 0);
        } catch (SecurityException ignored) {
            // Không có quyền nhận dạng hoạt động: không có nhịp bước
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.values != null && event.values.length > 0) {
            metrics.addSteps((long) event.values[0], SystemClock.elapsedRealtime());
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void publish() {
        long now = SystemClock.elapsedRealtime();
        long elapsed = ((running ? now : endElapsed) - startElapsed) / 1000;
        double distance = metrics.distanceMeters();
        Snapshot snapshot = new Snapshot(running, runId, startedAtMillis, elapsed, distance,
                RunMetrics.paceSecPerKm(distance, elapsed), metrics.currentPace(now),
                metrics.cadence(now), metrics.stepsDuringRun(), hasFix,
                running ? null : metrics.route(500));
        lastSnapshot = snapshot;
        if (listener != null) {
            listener.onSnapshot(snapshot);
        }
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, getString(R.string.run_channel_name), NotificationManager.IMPORTANCE_LOW));
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, TrackActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(getString(R.string.run_notification_title))
                .setContentText(getString(R.string.run_notification_text))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
}