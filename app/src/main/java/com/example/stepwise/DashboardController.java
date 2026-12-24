package com.example.stepwise;

import android.content.Context;
import android.view.View;

import androidx.annotation.NonNull;
import android.content.Intent;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.SharedPreferences;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.stepwise.databinding.ViewStepwiseDashboardBinding;
import com.example.stepwise.databinding.ViewStepwiseDashboardDayBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Thẻ tổng quan hôm nay trên trang chủ (06B): lời chào, tiến độ bước, quãng đường, calo. */
final class DashboardController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final Context context;
    private final ViewStepwiseDashboardBinding views;
    private DatabaseReference root;
    private ValueEventListener listener;
    private int generation;
    private String uid;

    DashboardController(Context context, ViewStepwiseDashboardBinding views) {
        this.context = context;
        this.views = views;
    }

    void start(FirebaseAuth auth, String uid) {
        stop();
        this.uid = uid;
        int requestGeneration = generation;
        views.getRoot().setVisibility(View.VISIBLE);
        views.dashGreeting.setText(greeting(null));
        views.dashProgressText.setText(R.string.dash_loading);
        views.dashProgressNote.setText("");
        views.dashRing.setVisibility(View.GONE);
        views.dashDistance.setText(R.string.history_loading);
        views.dashCalories.setText(R.string.history_loading);
        views.dashStepDistance.setText(R.string.stride_distance_missing);
        views.dashWeekRows.removeAllViews();
        root = UserDatabase.userRoot(auth, uid);
        listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot data) {
                if (requestGeneration == generation) {
                    render(data);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (requestGeneration == generation) {
                    views.dashProgressText.setText(R.string.dash_error);
                    views.dashRing.setVisibility(View.GONE);
                }
            }
        };
        root.addValueEventListener(listener);
    }

    void stop() {
        generation++;
        if (root != null && listener != null) {
            root.removeEventListener(listener);
        }
        root = null;
        listener = null;
        views.dashWeekRows.removeAllViews();
        views.getRoot().setVisibility(View.GONE);
    }

    private void render(DataSnapshot data) {
        LocalDate today = LocalDate.now(ZONE);
        String savedUnit = data.child("profile").child("displayUnit").getValue(String.class);
        if (savedUnit != null) {
            Units.save(context, savedUnit);
        }
        views.dashGreeting.setText(greeting(data.child("profile").child("displayName").getValue(String.class)));

        List<PeriodSummary.Run> runs = new ArrayList<>();
        for (DataSnapshot run : data.child("runs").getChildren()) {
            if (!"finished".equals(run.child("status").getValue(String.class))) continue;
            Double started = number(run.child("startedAt"));
            runs.add(new PeriodSummary.Run(run.getKey(), "finished",
                    started == null ? null : Long.valueOf(started.longValue()),
                    number(run.child("activeSeconds")), number(run.child("distanceMeters")),
                    number(run.child("estimatedCalories")), number(run.child("stepCount"))));
        }
        Double todaySteps = number(data.child("steps").child(today.toString()).child("stepCount"));
        Double stride = number(data.child("profile").child("strideMeters"));
        Double height = number(data.child("profile").child("heightCm"));
        if (stride == null && height != null) stride = height * 0.415 / 100; // mét
        Double estimate = StepDistance.estimate(todaySteps, stride);
        views.dashStepDistance.setText(estimate == null ? context.getString(R.string.stride_distance_missing)
                : context.getString(R.string.stride_distance_observed, Units.distance(estimate, Units.isMile(context))));
        Map<LocalDate, Double> steps = new HashMap<>();
        if (todaySteps != null) {
            steps.put(today, todaySteps);
        }
        PeriodSummary summary = PeriodSummary.calculate(
                new PeriodSummary.Range(today, PeriodSummary.Period.DAY), runs, steps,
                PeriodSummary.Source.READY, PeriodSummary.Source.READY, stride, true);
        views.dashDistance.setText(metricText(summary.distance, false));
        views.dashCalories.setText(metricText(summary.calories, true));
        renderGoal(todaySteps, ReviewController.stepGoal(data, today));
        renderWeek(data, today);
        int streak = 0;
        for (int i = 0; i <= 365; i++) {
            LocalDate day = today.minusDays(i);
            Double count = number(data.child("steps").child(day.toString()).child("stepCount"));
            Double goal = ReviewController.stepGoal(data, day);
            if (count != null && goal != null && count >= goal) streak++;
            else if (i > 0) break;
        }
        views.dashStreak.setText("Chuỗi đạt mục tiêu: " + streak + " ngày");
        Double todayGoal = ReviewController.stepGoal(data, today);
        SharedPreferences prefs = context.getSharedPreferences("goal_notice", Context.MODE_PRIVATE);
        NotificationManagerCompat notifier = NotificationManagerCompat.from(context);
        if (todaySteps != null && todayGoal != null && todaySteps >= todayGoal
                && !today.toString().equals(prefs.getString(uid, ""))
                && notifier.areNotificationsEnabled()) {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                notifier.createNotificationChannel(new NotificationChannel(
                        "goal", "Đạt mục tiêu", NotificationManager.IMPORTANCE_DEFAULT));
            }
            try {
                notifier.notify(2001, new NotificationCompat.Builder(context, "goal")
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("Bạn đã đạt mục tiêu hôm nay")
                        .setContentText("Số bước đã đạt mức bạn đặt ra.")
                        .setAutoCancel(true)
                        .build());
                prefs.edit().putString(uid, today.toString()).apply();
            } catch (SecurityException ignored) {
                // Người dùng chưa cấp quyền thông báo
            }
        }
        double ruleKm = DistanceSuggestion.km(runs, today,
                data.child("profile").child("activityLevel").getValue(String.class));
        Object aiKm = data.child("reviews").child("ai_day_" + today).child("distanceKm").getValue();
        double km = aiKm instanceof Number
                ? Math.min(((Number) aiKm).doubleValue(), ruleKm) : ruleKm;
        views.dashSuggestion.setText((aiKm instanceof Number ? "Gợi ý hôm nay (AI): "
                : "Gợi ý hôm nay (theo luật): ")
                + Units.distance(km * 1000, Units.isMile(context)));
        views.dashSetGoal.setOnClickListener(v -> {
            GoalProposal p = GoalProposal.fromAi("distance", "daily", "km", km);
            if (p != null) context.startActivity(GoalActivity.proposalIntent(context, uid, p));
        });
    }

    private void renderWeek(DataSnapshot data, LocalDate today) {
        Map<LocalDate, Double> observed = new HashMap<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = today.minusDays(6 - i);
            observed.put(day, number(data.child("steps").child(day.toString()).child("stepCount")));
        }
        Double[] counts = StepChartData.recent(today, observed);
        double maximum = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] != null) maximum = Math.max(maximum, counts[i]);
        }
        views.dashWeekRows.removeAllViews();
        NumberFormat format = NumberFormat.getIntegerInstance(new Locale("vi", "VN"));
        java.time.format.DateTimeFormatter dates = java.time.format.DateTimeFormatter.ofPattern("dd/MM");
        for (int i = 0; i < counts.length; i++) {
            ViewStepwiseDashboardDayBinding row = ViewStepwiseDashboardDayBinding.inflate(
                    android.view.LayoutInflater.from(context), views.dashWeekRows, true);
            row.dayLabel.setText(today.minusDays(6 - i).format(dates));
            if (counts[i] == null) {
                row.dayValue.setText(R.string.dash_week_missing);
                row.dayBar.setVisibility(View.INVISIBLE);
            } else {
                row.dayValue.setText(context.getString(R.string.dash_week_value, format.format(counts[i])));
                row.dayBar.setVisibility(View.VISIBLE);
                row.dayBar.setProgress(StepChartData.percent(counts[i], maximum));
            }
        }
    }

    private void renderGoal(Double steps, Double target) {
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("vi", "VN"));
        if (target == null) {
            views.dashRing.setVisibility(View.GONE);
            views.dashProgressText.setText(R.string.dash_goal_none);
            views.dashProgressNote.setText("");
            return;
        }
        views.dashRing.setVisibility(View.VISIBLE);
        views.dashProgressNote.setText(R.string.steps_note);
        if (steps == null) {
            views.dashRing.setProgressCompat(0, false);
            views.dashProgressText.setText(context.getString(R.string.dash_goal_nodata,
                    nf.format(Math.round(target))));
            return;
        }
        long percent = Math.round(steps / target * 100);
        views.dashRing.setProgressCompat((int) Math.min(100, percent), true); // vòng tối đa 100%, chữ giữ số thật
        views.dashProgressNote.setText(percent >= 100 ? R.string.dashboard_threshold_partial : R.string.steps_note);
        views.dashProgressText.setText(context.getString(R.string.dash_goal_progress,
                nf.format(Math.round(steps)), nf.format(Math.round(target)), percent));
    }

    private String metricText(PeriodSummary.Metric metric, boolean calories) {
        if (metric.quality == PeriodSummary.Quality.ERROR) {
            return context.getString(R.string.summary_source_error);
        }
        if (metric.quality == PeriodSummary.Quality.LOADING) {
            return context.getString(R.string.history_loading);
        }
        if (metric.value == null) {
            return context.getString(R.string.history_unavailable);
        }
        String value = calories
                ? context.getString(R.string.summary_calories_value,
                String.format(Locale.getDefault(), "%.2f", metric.value))
                : Units.distance(metric.value, Units.isMile(context));
        return metric.quality == PeriodSummary.Quality.PARTIAL
                ? context.getString(R.string.summary_partial, value) : value;
    }

    private String greeting(String name) {
        int hour = LocalTime.now(ZONE).getHour();
        String prefix = context.getString(hour < 12 ? R.string.dash_greeting_morning
                : hour < 18 ? R.string.dash_greeting_afternoon : R.string.dash_greeting_evening);
        return name == null || name.trim().isEmpty() ? prefix : prefix + ", " + name.trim();
    }

    private static Double number(DataSnapshot node) {
        Object value = node.getValue();
        if (!(value instanceof Number)) return null;
        double number = ((Number) value).doubleValue();
        return Double.isFinite(number) ? number : null;
    }
}
