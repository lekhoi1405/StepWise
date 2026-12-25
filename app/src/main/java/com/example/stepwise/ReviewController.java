package com.example.stepwise;

import android.view.View;
import android.widget.TextView;

import com.example.stepwise.databinding.ViewStepwiseReviewBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.Map;

/** Nhận xét ngày và tuần theo luật (07A, AIR-03), lưu ở users/{uid}/reviews/{kỳ}. */
final class ReviewController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ViewStepwiseReviewBinding views;
    private int generation;
    private AiReviewController ai;

    ReviewController(ViewStepwiseReviewBinding views) {
        this.views = views;
    }

    void start(FirebaseAuth auth, String uid) {
        stop();
        ai = new AiReviewController(views, auth, uid);
        ai.start();
        int requestGeneration = generation;
        views.getRoot().setVisibility(View.VISIBLE);
        views.reviewText.setVisibility(View.VISIBLE);
        views.reviewText.setText(R.string.review_loading);
        views.reviewWeekText.setText("");
        views.reviewNote.setText("");
        DatabaseReference userRoot = UserDatabase.userRoot(auth, uid);
        userRoot.get().addOnCompleteListener(task -> {
            if (requestGeneration != generation) {
                return; // đã đổi tài khoản hoặc đã dừng
            }
            if (!task.isSuccessful()) {
                views.reviewText.setText(R.string.review_failed);
                return;
            }
            DataSnapshot data = task.getResult();
            LocalDate today = LocalDate.now(ZONE);
            boolean mile = Units.isMile(views.getRoot().getContext());
            publish(userRoot, data, "day_" + today,
                    ReviewLogic.review(readInput(data, today), mile), views.reviewText);
            LocalDate weekStart = lastWeekStart(today);
            publish(userRoot, data, "week_" + weekStart,
                    ReviewLogic.reviewWeek(readWeekInput(data, weekStart), mile), views.reviewWeekText);
            views.reviewNote.setText(R.string.review_source_rule);
            views.reviewNote.setVisibility(views.reviewText.getVisibility() == View.GONE
                    && views.reviewWeekText.getVisibility() == View.GONE ? View.GONE : View.VISIBLE);
        });
    }

    void stop() {
        generation++;
        if (ai != null) {
            ai.stop();
            ai = null;
        }
        views.getRoot().setVisibility(View.GONE);
    }

    /** Hiện nhận xét đã lưu nếu số liệu không đổi, ngược lại hiện và lưu bản mới. */
    private void publish(DatabaseReference userRoot, DataSnapshot data, String key,
                         ReviewLogic.Result result, TextView target) {
        DataSnapshot existing = data.child("reviews").child(key);
        String savedText = existing.child("text").getValue(String.class);
        String savedHash = existing.child("inputHash").getValue(String.class);
        if (savedText != null && result.inputHash.equals(savedHash)) {
            showReview(target, savedText);
            return;
        }
        showReview(target, result.text);
        Map<String, Object> review = new HashMap<>();
        review.put("text", result.text);
        review.put("source", "rule");
        review.put("createdAt", System.currentTimeMillis());
        review.put("inputHash", result.inputHash);
        userRoot.child("reviews").child(key).setValue(review);
    }

    private void showReview(TextView target, String value) {
        String visible = ReviewDisplayText.visible(value);
        target.setText(visible);
        target.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Thứ Hai của tuần đã kết thúc gần nhất. */
    private static LocalDate lastWeekStart(LocalDate today) {
        return today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
    }

    private static ReviewLogic.Input readInput(DataSnapshot data, LocalDate today) {
        LocalDate yesterday = today.minusDays(1);
        Double yesterdaySteps = steps(data, yesterday);
        double sum = 0;
        int days = 0;
        for (int i = 2; i <= 8; i++) { // 7 ngày trước hôm qua: D-8 đến D-2
            Double value = steps(data, today.minusDays(i));
            if (value != null) {
                sum += value;
                days++;
            }
        }
        Double average = days >= ReviewLogic.MIN_DAYS ? sum / days : null;

        int runCount = 0;
        double longest = -1;
        for (DataSnapshot run : data.child("runs").getChildren()) { // 7 ngày gần nhất: D-7 đến D-1
            LocalDate day = finishedRunDay(run);
            if (day == null || day.isBefore(today.minusDays(7)) || !day.isBefore(today)) continue;
            runCount++;
            Object meters = run.child("distanceMeters").getValue();
            if (meters instanceof Number && ((Number) meters).doubleValue() > longest) {
                longest = ((Number) meters).doubleValue();
            }
        }
        String level = data.child("profile").child("activityLevel").getValue(String.class);
        return new ReviewLogic.Input(today, yesterdaySteps, average, days, stepGoal(data, yesterday),
                longest >= 0 ? longest : null, runCount, level);
    }

    private static ReviewLogic.WeekInput readWeekInput(DataSnapshot data, LocalDate weekStart) {
        double sum = 0;
        int days = 0;
        double previousSum = 0;
        int previousDays = 0;
        LocalDate previousStart = weekStart.minusWeeks(1);
        for (int i = 0; i < 7; i++) {
            Double value = steps(data, weekStart.plusDays(i));
            if (value != null) {
                sum += value;
                days++;
            }
            Double previous = steps(data, previousStart.plusDays(i));
            if (previous != null) {
                previousSum += previous;
                previousDays++;
            }
        }
        LocalDate weekEnd = weekStart.plusWeeks(1);
        int runCount = 0;
        int runsWithDistance = 0;
        double meters = 0;
        for (DataSnapshot run : data.child("runs").getChildren()) {
            LocalDate day = finishedRunDay(run);
            if (day == null || day.isBefore(weekStart) || !day.isBefore(weekEnd)) continue;
            runCount++;
            Object distance = run.child("distanceMeters").getValue();
            if (distance instanceof Number && ((Number) distance).doubleValue() >= 0) {
                meters += ((Number) distance).doubleValue();
                runsWithDistance++;
            }
        }
        return new ReviewLogic.WeekInput(weekStart,
                days >= ReviewLogic.MIN_DAYS ? sum / days : null, days,
                previousDays >= ReviewLogic.MIN_DAYS ? previousSum / previousDays : null,
                runCount, runsWithDistance, runsWithDistance > 0 ? meters : null);
    }

    /** Ngày bắt đầu của buổi chạy đã chốt, null nếu buổi chưa chốt hoặc thiếu mốc thời gian. */
    private static LocalDate finishedRunDay(DataSnapshot run) {
        if (!"finished".equals(run.child("status").getValue(String.class))) return null;
        Object start = run.child("startedAt").getValue();
        if (!(start instanceof Number)) return null;
        return Instant.ofEpochMilli(((Number) start).longValue()).atZone(ZONE).toLocalDate();
    }

    private static Double steps(DataSnapshot data, LocalDate day) {
        Object value = data.child("steps").child(day.toString()).child("stepCount").getValue();
        return value instanceof Number && ((Number) value).doubleValue() >= 0
                ? ((Number) value).doubleValue() : null;
    }

    /** Mục tiêu bước áp dụng cho ngày đó: bản ghi gần nhất có ngày hiệu lực không sau ngày cần tra. */
    static Double stepGoal(DataSnapshot data, LocalDate day) {
        String bestKey = null;
        DataSnapshot best = null;
        for (DataSnapshot entry : data.child("goals").child("daily_steps").child("history").getChildren()) {
            String key = entry.getKey();
            if (key == null || key.compareTo(day.toString()) > 0) continue;
            if (bestKey == null || key.compareTo(bestKey) > 0) {
                bestKey = key;
                best = entry;
            }
        }
        if (best == null || !"active".equals(best.child("state").getValue(String.class))) {
            return null;
        }
        Object target = best.child("targetValue").getValue();
        return target instanceof Number && ((Number) target).doubleValue() > 0
                ? ((Number) target).doubleValue() : null;
    }
}
