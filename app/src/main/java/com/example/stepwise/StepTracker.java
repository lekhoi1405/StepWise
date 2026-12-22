package com.example.stepwise;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import androidx.core.content.ContextCompat;

import com.example.stepwise.databinding.ViewStepwiseStepsBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;

import java.text.NumberFormat;

/**
 * Đọc cảm biến bước khi màn hình chính đang hiện, tính bước trong ngày và lưu vào
 * users/{uid}/steps/{ngày}. Bộ đếm của máy vẫn chạy khi app đóng, nên lần mở sau
 * vẫn tính đúng từ mốc đã lưu. Mọi callback trễ bị bỏ qua khi đổi tài khoản (generation).
 */
final class StepTracker implements SensorEventListener {
    private static final long WRITE_DELAY_MILLIS = 10_000;
    private static final long READ_RETRY_MILLIS = 10_000;

    private final Context context;
    private final ViewStepwiseStepsBinding views;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable writeTask = () -> {
        writeScheduled = false;
        flushNow();
    };
    private final Runnable retryTask = this::process;

    private SensorManager sensorManager;
    private FirebaseAuth auth;
    private String uid;
    private int generation;

    private String day;
    private StepCounterLogic.Record record;
    private boolean loaded;
    private boolean loading;
    private boolean dirty;
    private boolean writeScheduled;
    private long latestSensor = -1;
    private long detectorSteps;
    private long readBlockedUntil;
    private Double strideMeters;

    StepTracker(Context context, ViewStepwiseStepsBinding views, Runnable onAllowClicked) {
        this.context = context;
        this.views = views;
        views.stepsAllow.setOnClickListener(view -> onAllowClicked.run());
    }

    static boolean hasPermission(Context context) {
        // Dưới Android 10 không cần quyền nhận dạng hoạt động để đọc cảm biến bước.
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Bắt đầu đọc cho đúng một tài khoản. Gọi khi hồ sơ đã có. */
    void start(FirebaseAuth auth, String uid) {
        stop();
        this.auth = auth;
        this.uid = uid;
        int reqGen = generation;
        UserDatabase.userRoot(auth, uid).child("profile").get().addOnSuccessListener(snap -> {
            if (reqGen == generation) {
                strideMeters = ProfileInput.effectiveStrideMeters(snap);
                if (record != null) showCount();
            }
        });
        views.getRoot().setVisibility(View.VISIBLE);
        if (!hasPermission(context)) {
            showMessage(R.string.steps_permission_needed, true);
            return;
        }
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        Sensor sensor = sensorManager == null
                ? null : sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (sensor == null) {
            sensorManager = null;
            showMessage(R.string.steps_no_sensor, false);
            return;
        }
        showMessage(R.string.steps_loading, false);
        views.stepsProgress.setVisibility(View.VISIBLE);
        try {
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 0);
            Sensor detector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
            if (detector != null) {
                sensorManager.registerListener(this, detector, SensorManager.SENSOR_DELAY_NORMAL, 0);
            }
        } catch (SecurityException error) {
            sensorManager.unregisterListener(this);
            sensorManager = null;
            showMessage(R.string.steps_no_sensor, false);
        }
    }

    /** Người dùng từ chối quyền: ẩn thẻ bước, phần còn lại của app vẫn dùng. */
    void denied() {
        stop();
    }

    /** Ghi nốt số liệu, gỡ cảm biến và ẩn thẻ. An toàn khi gọi nhiều lần. */
    void stop() {
        flushNow();
        generation++;
        handler.removeCallbacks(writeTask);
        handler.removeCallbacks(retryTask);
        writeScheduled = false;
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
            sensorManager = null;
        }
        uid = null;
        auth = null;
        day = null;
        record = null;
        loaded = false;
        loading = false;
        dirty = false;
        latestSensor = -1;
        detectorSteps = 0;
        strideMeters = null;
        views.stepsValue.setText(null);
        views.getRoot().setVisibility(View.GONE);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_STEP_DETECTOR) {
            if (record != null) {
                detectorSteps++;
                showCount();
            }
            return;
        }
        if (event.values == null || event.values.length == 0) {
            return;
        }
        detectorSteps = 0;
        latestSensor = (long) event.values[0];
        process();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void process() {
        if (uid == null || latestSensor < 0) {
            return;
        }
        String today = StepCounterLogic.dayKey(System.currentTimeMillis());
        if (!today.equals(day)) {
            flushNow();
            day = today;
            record = null;
            loaded = false;
        }
        if (!loaded) {
            loadRecord();
            return;
        }
        StepCounterLogic.Record updated = StepCounterLogic.next(record, latestSensor);
        if (updated != record) {
            record = updated;
            dirty = true;
            scheduleWrite();
        }
        showCount();
    }

    private void loadRecord() {
        if (loading || SystemClock.elapsedRealtime() < readBlockedUntil) {
            return;
        }
        loading = true;
        int requestGeneration = generation;
        String requestDay = day;
        UserDatabase.readSteps(auth, uid, requestDay).addOnCompleteListener(task -> {
            if (requestGeneration != generation) {
                return; // đã đổi tài khoản hoặc đã dừng
            }
            loading = false;
            if (!requestDay.equals(day)) {
                process(); // sang ngày mới trong lúc đọc
                return;
            }
            if (!task.isSuccessful()) {
                readBlockedUntil = SystemClock.elapsedRealtime() + READ_RETRY_MILLIS;
                showMessage(R.string.steps_read_failed, false);
                handler.postDelayed(retryTask, READ_RETRY_MILLIS);
                return;
            }
            DataSnapshot snapshot = task.getResult();
            Long count = snapshot.child("stepCount").getValue(Long.class);
            Long baseline = snapshot.child("sensorBaseline").getValue(Long.class);
            record = count != null && baseline != null
                    ? new StepCounterLogic.Record(count, baseline) : null;
            loaded = true;
            process();
        });
    }

    private void scheduleWrite() {
        if (!writeScheduled) {
            writeScheduled = true;
            handler.postDelayed(writeTask, WRITE_DELAY_MILLIS);
        }
    }

    private void flushNow() {
        handler.removeCallbacks(writeTask);
        writeScheduled = false;
        if (!dirty || record == null || uid == null || auth == null || day == null) {
            return;
        }
        dirty = false;
        int requestGeneration = generation;
        UserDatabase.writeSteps(auth, uid, day, record.stepCount, record.baseline)
                .addOnFailureListener(error -> {
                    if (requestGeneration == generation) {
                        dirty = true; // thử ghi lại ở lần đổi kế tiếp
                    }
                });
    }

    private void showCount() {
        views.stepsProgress.setVisibility(View.GONE);
        views.stepsAllow.setVisibility(View.GONE);
        views.stepsValue.setVisibility(View.VISIBLE);
        long totalSteps = record.stepCount + detectorSteps;
        views.stepsValue.setText(NumberFormat.getIntegerInstance().format(totalSteps));
        if (strideMeters != null) {
            double estMeters = totalSteps * strideMeters;
            String estDist = Units.distance(estMeters, Units.isMile(context));
            views.stepsNote.setText(context.getString(R.string.steps_note)
                    + "\nQuãng đường ước tính từ bước: ~" + estDist);
        } else {
            views.stepsNote.setText(R.string.steps_note);
        }
    }

    private void showMessage(int message, boolean allowButton) {
        views.stepsProgress.setVisibility(View.GONE);
        views.stepsValue.setVisibility(View.GONE);
        views.stepsNote.setText(message);
        views.stepsAllow.setVisibility(allowButton ? View.VISIBLE : View.GONE);
    }
}
