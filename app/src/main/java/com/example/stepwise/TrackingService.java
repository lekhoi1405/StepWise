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
    static final String ACTION_PAUSE = "com.example.stepwise.action.PAUSE_RUN";
    static final String ACTION_RESUME = "com.example.stepwise.action.RESUME_RUN";
    static final String ACTION_CANCEL = "com.example.stepwise.action.CANCEL_RUN";
    private static final long GPS_LOST_MILLIS = 10_000;
    private static final String CHANNEL_ID = "run_tracking";
    private static final int NOTIFICATION_ID = 1001;

    interface Listener {
        void onSnapshot(Snapshot snapshot);
    }

    static final class Snapshot {
        final boolean running;
        final String runId;
        String ownerUid;
        final long startedAtMillis;
        final long elapsedSeconds;
        final double distanceMeters;
        final double averagePace;
        final double currentPace;
        final double cadence;
        final long steps;
        final boolean hasFix;
        final List<double[]> route;
        final int activity;
        final boolean classified;
        final long stillSeconds;
        final long walkingSeconds;
        final long runningSeconds;
        final boolean paused;
        final boolean gpsLost;
        double runningMeters;

        Snapshot(boolean running, String runId, long startedAtMillis, long elapsedSeconds,
                 double distanceMeters, double averagePace, double currentPace,
                 double cadence, long steps, boolean hasFix, List<double[]> route,
                 int activity, boolean classified, long[] activitySeconds,
                 boolean paused, boolean gpsLost) {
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
            this.activity = activity;
            this.classified = classified;
            this.stillSeconds = activitySeconds[0];
            this.walkingSeconds = activitySeconds[1];
            this.runningSeconds = activitySeconds[2];
            this.paused = paused;
            this.gpsLost = gpsLost;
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
            if (currentActivity >= 0 && !paused) {
                activitySeconds[currentActivity]++;
            }
            stillStreak = currentActivity == 0 && !paused ? stillStreak + 1 : 0;
            boolean blockDrift = getSharedPreferences("run", MODE_PRIVATE)
                    .getBoolean("drift_filter", true);
            if (blockDrift && metrics.distanceMeters() > 0 && stillStreak >= 15) {
                autoPaused = true;
                pauseRun();
            }
            publish();
            handler.postDelayed(this, 1000);
        }
    };

    private FusedLocationProviderClient locationClient;
    private LocationCallback locationCallback;
    private SensorManager sensorManager;
    private RunMetrics metrics = new RunMetrics();
    private ActivityClassifier classifier;
    private final long[] activitySeconds = new long[3];
    private int currentActivity = -1;
    private boolean classified;
    private boolean running;
    private boolean hasFix;
    private boolean paused;
    private int stillStreak;
    private double runningMeters;
    private boolean autoPaused;
    private android.speech.tts.TextToSpeech tts;
    private boolean ttsReady;
    private int lastSpokenKm;
    private long pausedTotalMillis;
    private long pauseStartedElapsed;
    private long lastFixElapsed;
    private String runId;
    private String ownerUid;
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
        } else if (ACTION_PAUSE.equals(action)) {
            pauseRun();
        } else if (ACTION_RESUME.equals(action)) {
            resumeRun();
        } else if (ACTION_CANCEL.equals(action)) {
            cancelRun();
            stopSelf();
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
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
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
        classifier = ActivityClassifier.create(this);
        activitySeconds[0] = 0;
        activitySeconds[1] = 0;
        activitySeconds[2] = 0;
        currentActivity = -1;
        classified = false;
        running = true;
        paused = false;
        pausedTotalMillis = 0;
        hasFix = false;
        stillStreak = 0;
        runningMeters = 0;
        autoPaused = false;
        lastSpokenKm = 0;
        if (tts == null) {
            tts = new android.speech.tts.TextToSpeech(this, status -> {
                if (status == android.speech.tts.TextToSpeech.SUCCESS && tts != null) {
                    int result = tts.setLanguage(new java.util.Locale("vi", "VN"));
                    ttsReady = result >= android.speech.tts.TextToSpeech.LANG_AVAILABLE;
                }
            });
        }
        runId = UUID.randomUUID().toString();
        com.google.firebase.auth.FirebaseUser owner = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        ownerUid = owner == null ? null : owner.getUid();
        startedAtMillis = System.currentTimeMillis();
        startElapsed = SystemClock.elapsedRealtime();
        lastFixElapsed = startElapsed;
        startLocation();
        startSteps();
        startAccelerometer();
        publish();
        handler.postDelayed(ticker, 1000);
    }

    private void pauseRun() {
        if (!running) {
            stopSelf();
            return;
        }
        if (paused) {
            return;
        }
        paused = true;
        pauseStartedElapsed = SystemClock.elapsedRealtime();
        metrics.pause();
        if (locationClient != null && locationCallback != null) {
            locationClient.removeLocationUpdates(locationCallback); // tắt GPS khi dừng để tiết kiệm pin
        }
        publish();
    }

    private void resumeRun() {
        if (!running) {
            stopSelf();
            return;
        }
        if (!paused) {
            return;
        }
        pausedTotalMillis += SystemClock.elapsedRealtime() - pauseStartedElapsed;
        paused = false;
        metrics.resume();
        autoPaused = false;
        lastFixElapsed = SystemClock.elapsedRealtime();
        startLocation();
        publish();
    }

    private void cancelRun() {
        if (!running) {
            return;
        }
        running = false;
        paused = false;
        handler.removeCallbacks(ticker);
        if (locationClient != null && locationCallback != null) {
            locationClient.removeLocationUpdates(locationCallback);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (classifier != null) {
            classifier.close();
            classifier = null;
        }
        lastSnapshot = null; // buổi bị hủy không được lưu
        if (listener != null) {
            listener.onSnapshot(null);
        }
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
    }

    private void finishRun() {
        if (!running) {
            return;
        }
        running = false;
        endElapsed = SystemClock.elapsedRealtime();
        if (paused) {
            pausedTotalMillis += endElapsed - pauseStartedElapsed;
            paused = false;
        }
        handler.removeCallbacks(ticker);
        if (locationClient != null && locationCallback != null) {
            locationClient.removeLocationUpdates(locationCallback);
        }
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (classifier != null) {
            classifier.close();
            classifier = null;
        }
        publish();
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
    }

    private void startAccelerometer() {
        if (classifier == null || sensorManager == null) {
            return;
        }
        Sensor accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) {
            return;
        }
        try {
            sensorManager.registerListener(this, accelerometer, 50_000);
        } catch (SecurityException ignored) {
            // Không đăng ký được gia tốc kế: bỏ qua nhận dạng hoạt động
        }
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
                if (paused) {
                    return;
                }
                for (Location location : result.getLocations()) {
                    long time = location.getElapsedRealtimeNanos() / 1_000_000L;
                    float accuracy = location.hasAccuracy() ? location.getAccuracy() : Float.MAX_VALUE;
                    if (accuracy <= 30f) {
                        lastFixElapsed = SystemClock.elapsedRealtime(); // còn nhận được vị trí đủ chính xác
                    }
                    if (hasFix && stillStreak >= 5 && getSharedPreferences("run", MODE_PRIVATE)
                            .getBoolean("drift_filter", true)) {
                        continue;
                    }
                    double before = metrics.distanceMeters();
                    boolean blockDrift = getSharedPreferences("run", MODE_PRIVATE)
                            .getBoolean("drift_filter", true);
                    if (hasFix && blockDrift && currentActivity == 0 && stillStreak >= 3) {
                        continue;
                    }
                    if (metrics.addPoint(location.getLatitude(), location.getLongitude(), accuracy, time)) {
                        hasFix = true;
                        if (currentActivity == 2) { // 2 = đang chạy
                            runningMeters += metrics.distanceMeters() - before;
                        }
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
        if (event.values == null || event.values.length == 0) {
            return;
        }
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            if (classifier != null && (!paused || autoPaused) && event.values.length >= 3) {
                int label = classifier.addSample(event.timestamp,
                        event.values[0], event.values[1], event.values[2]);
                if (label >= 0) {
                    currentActivity = label;
                    classified = true;
                    if (autoPaused && label != 0) {
                        resumeRun();
                    }
                }
            }
            return;
        }
        metrics.addSteps((long) event.values[0], SystemClock.elapsedRealtime());
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void publish() {
        long now = SystemClock.elapsedRealtime();
        long end = running ? now : endElapsed;
        long currentPause = paused ? end - pauseStartedElapsed : 0;
        long elapsed = Math.max(0, (end - startElapsed - pausedTotalMillis - currentPause) / 1000);
        double distance = metrics.distanceMeters();
        boolean gpsLost = running && !paused && hasFix && now - lastFixElapsed > GPS_LOST_MILLIS;
        Snapshot snapshot = new Snapshot(running, runId, startedAtMillis, elapsed, distance,
                RunMetrics.paceSecPerKm(distance, elapsed), metrics.currentPace(now),
                metrics.cadence(now), metrics.stepsDuringRun(), hasFix,
                running ? null : metrics.route(500),
                currentActivity, classified, activitySeconds, paused, gpsLost);
        snapshot.runningMeters = runningMeters;
        snapshot.ownerUid = ownerUid;
        lastSnapshot = snapshot;
        int km = (int) (distance / 1000);
        if (running && !paused && km > lastSpokenKm) {
            lastSpokenKm = km;
            boolean voiceOn = getSharedPreferences("run", MODE_PRIVATE).getBoolean("voice", true);
            if (voiceOn && ttsReady) {
                long pace = elapsed / km; // số giây cho mỗi km
                tts.speak("Đã chạy " + km + " ki lô mét. Pace trung bình "
                                + (pace / 60) + " phút " + (pace % 60) + " giây",
                        android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "km" + km);
            }
        }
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
