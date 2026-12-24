package com.example.stepwise;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.stepwise.databinding.ActivityTrackBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TrackActivity extends AppCompatActivity {
    private ActivityTrackBinding binding;
    private static String savedRunId; // chống lưu lặp cùng một buổi
    private static double savedKcal;
    private static String confirmedRunId;

    static boolean hasUnconfirmedResult(TrackingService.Snapshot snapshot) {
        return LogoutGuard.pending(snapshot != null, snapshot != null && snapshot.running,
                snapshot == null ? null : snapshot.runId, confirmedRunId);
    }

    static void clearSessionState() {
        savedRunId = null;
        savedKcal = 0;
        confirmedRunId = null;
    }

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                    startRun();
                } else {
                    binding.trackMessage.setText(R.string.run_permission_denied);
                }
            });

    private void showSummary(TrackingService.Snapshot s) {
        binding.trackSummary.setText(getString(R.string.run_summary, s.steps,
                savedKcal > 0 ? String.valueOf(Math.round(savedKcal)) : "--"));
        binding.trackSummary.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTrackBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.trackToolbar.setNavigationOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        binding.trackToggle.setOnClickListener(view -> onToggle());
        binding.trackPause.setOnClickListener(view -> onPauseToggle());
        binding.trackCancel.setOnClickListener(view -> confirmCancel());
        android.content.SharedPreferences prefs = getSharedPreferences("run", MODE_PRIVATE);
        binding.trackVoice.setChecked(prefs.getBoolean("voice", true));
        binding.trackVoice.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean("voice", checked).apply());
        binding.trackDriftFilter.setChecked(prefs.getBoolean("drift_filter", true));
        binding.trackDriftFilter.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean("drift_filter", checked).apply());
        binding.trackRetrySave.setOnClickListener(v -> {
            TrackingService.Snapshot latest = TrackingService.lastSnapshot();
            if (latest != null && !latest.running) {
                saveIfNeeded(latest);
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        render(TrackingService.lastSnapshot());
        TrackingService.setListener(this::render);
    }

    @Override
    protected void onStop() {
        TrackingService.setListener(null);
        super.onStop();
    }

    private void onToggle() {
        TrackingService.Snapshot snapshot = TrackingService.lastSnapshot();
        if (snapshot != null && snapshot.running) {
            startService(new Intent(this, TrackingService.class).setAction(TrackingService.ACTION_STOP));
            return;
        }
        List<String> missing = new ArrayList<>();
        addIfMissing(missing, Manifest.permission.ACCESS_FINE_LOCATION);
        addIfMissing(missing, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addIfMissing(missing, Manifest.permission.POST_NOTIFICATIONS);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            addIfMissing(missing, Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (missing.isEmpty()) {
            startRun();
        } else {
            new MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.run_permission_reason)
                    .setPositiveButton(android.R.string.ok, (d, w) ->
                            permissionLauncher.launch(missing.toArray(new String[0])))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        }
    }

    private void onPauseToggle() {
        TrackingService.Snapshot snapshot = TrackingService.lastSnapshot();
        if (snapshot == null || !snapshot.running) {
            return;
        }
        startService(new Intent(this, TrackingService.class).setAction(
                snapshot.paused ? TrackingService.ACTION_RESUME : TrackingService.ACTION_PAUSE));
    }

    private void confirmCancel() {
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.run_cancel_message)
                .setPositiveButton(R.string.run_cancel_confirm, (dialog, which) -> {
                    TrackingService.Snapshot snapshot = TrackingService.lastSnapshot();
                    if (snapshot != null && !snapshot.running && snapshot.elapsedSeconds < 10) {
                        TrackingService.clearFinished();
                        render(null);
                    } else {
                        startService(new Intent(this, TrackingService.class)
                                .setAction(TrackingService.ACTION_CANCEL));
                    }
                })
                .setNegativeButton(R.string.run_cancel_keep, null)
                .show();
    }

    private void startRun() {
        TrackingService.clearFinished();
        ContextCompat.startForegroundService(this,
                new Intent(this, TrackingService.class).setAction(TrackingService.ACTION_START));
    }

    private boolean granted(String permission) {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void addIfMissing(List<String> list, String permission) {
        if (!granted(permission)) {
            list.add(permission);
        }
    }

    private void render(TrackingService.Snapshot s) {
        if (s == null || s.running) {
            savedKcal = 0;
            binding.trackSummary.setVisibility(View.GONE);
            binding.trackRoute.setRoute(new ArrayList<>());
            binding.trackRetrySave.setVisibility(View.GONE);
        } else {
            showSummary(s);
            binding.trackRoute.setRoute(s.route == null ? new ArrayList<>() : s.route);
        }
        boolean running = s != null && s.running;
        binding.trackToggle.setText(running ? R.string.run_stop : R.string.run_start);
        if (s == null) {
            binding.trackMessage.setText(R.string.run_hint);
            binding.trackDistance.setText("--");
            binding.trackTime.setText("--");
            binding.trackPaceAvg.setText("--");
            binding.trackPaceNow.setText("--");
            binding.trackCadence.setText("--");
            binding.trackActivity.setText("--");
            binding.trackActivity.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            binding.trackPause.setVisibility(View.GONE);
            binding.trackCancel.setVisibility(View.GONE);
            return;
        }
        if (!running) {
            binding.trackMessage.setText(R.string.run_finished);
        } else if (s.paused) {
            binding.trackMessage.setText(R.string.run_paused);
        } else if (s.gpsLost) {
            binding.trackMessage.setText(R.string.run_gps_lost);
        } else if (!s.hasFix) {
            binding.trackMessage.setText(R.string.run_waiting_gps);
        } else {
            binding.trackMessage.setText("");
        }
        binding.trackPause.setVisibility(running ? View.VISIBLE : View.GONE);
        binding.trackPause.setText(s.paused ? R.string.run_resume : R.string.run_pause);
        binding.trackCancel.setVisibility(running || (!running && s.elapsedSeconds < 10) ? View.VISIBLE : View.GONE);
        boolean mile = Units.isMile(this);
        binding.trackDistance.setText(Units.distance(s.distanceMeters, mile));
        binding.trackTime.setText(formatTime(s.elapsedSeconds));
        binding.trackPaceAvg.setText(paceText(s.averagePace, mile));
        binding.trackPaceNow.setText(paceText(s.currentPace, mile));
        binding.trackCadence.setText(Double.isNaN(s.cadence) ? "--" : String.valueOf(Math.round(s.cadence)));
        updateActivityView(s);
        if (!running) {
            saveIfNeeded(s);
        }
    }

    private static String paceText(double secondsPerKm, boolean mile) {
        String pace = formatPace(Units.paceSeconds(secondsPerKm, mile));
        return "--".equals(pace) ? pace : pace + " " + Units.paceUnit(mile);
    }

    private void updateActivityView(TrackingService.Snapshot s) {
        if (!s.running || s.activity < 0) {
            binding.trackActivity.setText("--");
            binding.trackActivity.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
            return;
        }
        int labelRes;
        int iconRes;
        switch (s.activity) {
            case 0:
                labelRes = R.string.run_activity_still;
                iconRes = R.drawable.ic_activity_still;
                break;
            case 1:
                labelRes = R.string.run_activity_walk;
                iconRes = R.drawable.ic_activity_walk;
                break;
            default:
                labelRes = R.string.run_activity_run;
                iconRes = R.drawable.ic_activity_run;
                break;
        }
        binding.trackActivity.setText(labelRes);
        binding.trackActivity.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0);
        binding.trackActivity.setCompoundDrawablePadding(
                getResources().getDimensionPixelSize(R.dimen.space_8));
    }

    private void saveIfNeeded(TrackingService.Snapshot s) {
        if (s.runId == null || s.runId.equals(savedRunId)) {
            return;
        }
        FirebaseAuth auth = FirebaseAuth.getInstance();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            return;
        }
        savedRunId = s.runId;
        if (s.elapsedSeconds < 10) {
            confirmedRunId = s.runId;
            binding.trackMessage.setText(R.string.run_too_short);
            return;
        }
        Map<String, Object> run = new HashMap<>();
        run.put("startedAt", s.startedAtMillis);
        run.put("activeSeconds", s.elapsedSeconds);
        run.put("status", "finished");
        if (s.hasFix) {
            run.put("distanceMeters", s.distanceMeters);
        }
        if (s.steps > 0) {
            run.put("stepCount", s.steps);
            run.put("averageCadence", s.steps * 60.0 / s.elapsedSeconds);
        }
        if (s.classified) {
            run.put("standingSeconds", s.stillSeconds);
            run.put("walkingSeconds", s.walkingSeconds);
            run.put("runningSeconds", s.runningSeconds);
            if (s.runningMeters > 0) {
                run.put("runningMeters", s.runningMeters);
            }
        }
        if (s.route != null && !s.route.isEmpty()) {
            List<Map<String, Object>> route = new ArrayList<>();
            for (double[] point : s.route) {
                Map<String, Object> p = new HashMap<>();
                p.put("lat", point[0]);
                p.put("lng", point[1]);
                route.add(p);
            }
            run.put("route", route);
        }
        String runId = s.runId;
        binding.trackMessage.setText(R.string.run_saving);
        UserDatabase.userRoot(auth, user.getUid()).child("profile").child("weightKg").get()
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful() && task.getResult().getValue() instanceof Number) {
                        double weightKg = ((Number) task.getResult().getValue()).doubleValue();
                        double kcal = estimateCalories(s, weightKg);
                        savedKcal = kcal;
                        if (TrackingService.lastSnapshot() == s) showSummary(s);
                        if (kcal > 0) {
                            run.put("estimatedCalories", kcal);
                        }
                    }
                    binding.trackRetrySave.setVisibility(View.GONE);
                    UserDatabase.writeRun(auth, user.getUid(), runId, run)
                            .addOnSuccessListener(unused -> {
                                binding.trackRetrySave.setVisibility(View.GONE);
                                confirmedRunId = runId;
                                binding.trackMessage.setText(R.string.run_saved);
                            })
                            .addOnFailureListener(error -> {
                                savedRunId = null;
                                binding.trackMessage.setText(R.string.run_save_failed);
                                binding.trackRetrySave.setVisibility(View.VISIBLE);
                            });
                });
    }

    /** Calo ước tính = MET x cân nặng (kg) x giờ. MET mặc định: đi bộ 3,5 và chạy 9,0. */
    private static double estimateCalories(TrackingService.Snapshot s, double weightKg) {
        if (weightKg <= 0 || s.elapsedSeconds <= 0) {
            return 0;
        }
        double hours;
        double met;
        if (s.classified) {
            // Dùng thời gian từng loại hoạt động, bỏ qua thời gian đứng yên
            double walkHours = s.walkingSeconds / 3600.0;
            double runHours = s.runningSeconds / 3600.0;
            return weightKg * (3.5 * walkHours + 9.0 * runHours);
        }
        hours = s.elapsedSeconds / 3600.0;
        // Không có nhận dạng: nhanh hơn 7:00/km coi là chạy, còn lại coi là đi bộ
        met = !Double.isNaN(s.averagePace) && s.averagePace < 420 ? 9.0 : 3.5;
        return weightKg * met * hours;
    }

    private static String formatTime(long seconds) {
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        return h > 0
                ? String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.US, "%02d:%02d", m, s);
    }

    private static String formatPace(double secondsPerKm) {
        if (Double.isNaN(secondsPerKm) || secondsPerKm <= 0 || secondsPerKm > 3600) {
            return "--";
        }
        long total = Math.round(secondsPerKm);
        return String.format(Locale.US, "%d:%02d", total / 60, total % 60);
    }
}
