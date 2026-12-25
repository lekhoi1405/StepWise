package com.example.stepwise;

import android.content.Context;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import com.example.stepwise.databinding.ViewTrackDailyGoalsBinding;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Chỉ dùng số liệu ngày đã quan sát và các buổi đã lưu, không cộng trùng buổi đang chạy. */
final class TrackGoalsController {
    private final Context context;
    private final ViewTrackDailyGoalsBinding v;
    private final FirebaseAuth auth;
    private final String uid;
    private DatabaseReference root;
    private ValueEventListener listener;
    private int generation;
    private DataSnapshot latest;
    private TrackingService.Snapshot live;
    private Double distanceGoal, savedDistance;
    private LocalDate renderedDay;
    TrackGoalsController(Context context, ViewTrackDailyGoalsBinding views, FirebaseAuth auth, String uid) {
        this.context = context; this.v = views; this.auth = auth; this.uid = uid;
    }
    void start() {
        stop();
        if (!UserDatabase.ownsProfile(auth, uid)) return;
        int request = generation;
        v.trackGoalSteps.setVisibility(View.VISIBLE);
        v.trackGoalDistance.setVisibility(View.VISIBLE);
        v.trackGoalCalories.setVisibility(View.VISIBLE);
        v.trackGoalSteps.setText(R.string.track_goal_loading);
        v.trackGoalDistance.setText(R.string.track_goal_loading);
        v.trackGoalCalories.setText(R.string.track_goal_loading);
        root = UserDatabase.userRoot(auth, uid);
        listener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot data) {
                if (request != generation || !UserDatabase.ownsProfile(auth, uid)) return;
                latest = data;
                render(data);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (request != generation || !UserDatabase.ownsProfile(auth, uid)) return;
                v.trackGoalSteps.setVisibility(View.VISIBLE); v.trackGoalDistance.setVisibility(View.VISIBLE);
                v.trackGoalCalories.setVisibility(View.VISIBLE);
                v.trackGoalSteps.setText(R.string.track_goal_read_error);
                v.trackGoalDistance.setText(R.string.track_goal_read_error);
                v.trackGoalCalories.setText(R.string.track_goal_read_error);
                v.trackGoalStepsBar.setVisibility(View.GONE); v.trackGoalDistanceBar.setVisibility(View.GONE);
                v.trackGoalCaloriesBar.setVisibility(View.GONE);
            }
        };
        root.addValueEventListener(listener);
    }
    void stop() {
        generation++;
        if (root != null && listener != null) root.removeEventListener(listener);
        root = null; listener = null; latest = null; live = null; distanceGoal = null; savedDistance = null; renderedDay = null;
        v.trackGoalSteps.setText(""); v.trackGoalDistance.setText(""); v.trackGoalCalories.setText("");
        v.trackGoalStepsBar.setVisibility(View.GONE); v.trackGoalDistanceBar.setVisibility(View.GONE);
        v.trackGoalCaloriesBar.setVisibility(View.GONE);
    }
    void updateLive(TrackingService.Snapshot snapshot) {
        live = snapshot;
        if (latest != null && UserDatabase.ownsProfile(auth, uid)) {
            LocalDate day = LocalDate.now(GoalHistory.ZONE);
            if (!day.equals(renderedDay)) render(latest); else renderDistance(latest, day);
        }
    }
    private void render(DataSnapshot data) {
        LocalDate today = LocalDate.now(GoalHistory.ZONE);
        renderedDay = today;
        Map<LocalDate, Double> steps = new HashMap<>();
        Double dailySteps = number(data.child("steps").child(today.toString()).child("stepCount"));
        if (dailySteps != null) steps.put(today, dailySteps);
        List<PeriodSummary.Run> runs = new ArrayList<>();
        for (DataSnapshot run : data.child("runs").getChildren()) {
            Double start = number(run.child("startedAt"));
            runs.add(new PeriodSummary.Run(run.getKey(), run.child("status").getValue(String.class),
                    start == null ? null : start.longValue(), number(run.child("activeSeconds")),
                    number(run.child("distanceMeters")), number(run.child("estimatedCalories")),
                    number(run.child("stepCount"))));
        }
        PeriodSummary summary = PeriodSummary.calculate(new PeriodSummary.Range(today, PeriodSummary.Period.DAY),
                runs, steps, PeriodSummary.Source.READY, PeriodSummary.Source.READY, null, false);
        renderMetric(v.trackGoalSteps, v.trackGoalStepsBar, R.string.track_goal_label_steps,
                goal(data, "steps", today), summary.steps.value, 0);
        distanceGoal = goal(data, "distance", today);
        savedDistance = summary.distance.value;
        renderDistance(data, today);
        renderMetric(v.trackGoalCalories, v.trackGoalCaloriesBar, R.string.track_goal_label_calories,
                goal(data, "calories", today), summary.calories.value, 2);
    }
    private void renderDistance(DataSnapshot data, LocalDate today) {
        Double knownDistance = savedDistance;
        if (live != null && live.running && uid.equals(live.ownerUid) && live.hasFix && live.runId != null
                && !"finished".equals(data.child("runs").child(live.runId).child("status").getValue(String.class))
                && java.time.Instant.ofEpochMilli(live.startedAtMillis).atZone(GoalHistory.ZONE).toLocalDate().equals(today)
                && Double.isFinite(live.distanceMeters) && live.distanceMeters >= 0) {
            double combined = (knownDistance == null ? 0 : knownDistance) + live.distanceMeters;
            if (Double.isFinite(combined)) knownDistance = combined;
        }
        renderMetric(v.trackGoalDistance, v.trackGoalDistanceBar, R.string.track_goal_label_distance,
                distanceGoal, knownDistance, 1);
    }
    private Double goal(DataSnapshot data, String metric, LocalDate day) {
        DataSnapshot best = null; LocalDate bestDay = null;
        for (DataSnapshot e : data.child("goals").child("daily_" + metric).child("history").getChildren()) {
            try {
                LocalDate d = LocalDate.parse(e.getKey());
                if (!d.isAfter(day) && (bestDay == null || d.isAfter(bestDay))) { best = e; bestDay = d; }
            } catch (RuntimeException ignored) { }
        }
        if (best == null || !"active".equals(best.child("state").getValue(String.class))) return null;
        Double n = number(best.child("targetValue"));
        return n != null && n > 0 ? n : null;
    }
    private void renderMetric(TextView text, LinearProgressIndicator bar, int label, Double goal, Double value, int type) {
        String name = context.getString(label);
        if (goal == null) {
            bar.setVisibility(View.GONE);
            text.setVisibility(value == null ? View.GONE : View.VISIBLE);
            text.setText(value == null ? "" : name + ": " + format(value, type));
            return;
        }
        String target = format(goal, type);
        text.setVisibility(View.VISIBLE);
        if (value == null) { bar.setVisibility(View.GONE); text.setText(context.getString(R.string.track_goal_target_only, name, target)); return; }
        double pct = Math.min(1000000, value / goal * 100.0);
        bar.setVisibility(View.VISIBLE); bar.setProgressCompat((int) Math.min(100, pct), false);
        text.setText(context.getString(R.string.track_goal_value, name, format(value, type), target,
                String.format(Locale.getDefault(), "%.0f", pct), format(Math.max(0, goal - value), type)));
    }
    private String format(double value, int type) {
        if (type == 1) return Units.distance(value, Units.isMile(context));
        return String.format(Locale.getDefault(), type == 0 ? "%.0f bước" : "%.1f kcal", value);
    }
    private static Double number(DataSnapshot n) {
        Object v = n.getValue();
        if (!(v instanceof Number)) return null;
        double value = ((Number) v).doubleValue();
        return Double.isFinite(value) && value >= 0 ? value : null;
    }
}
