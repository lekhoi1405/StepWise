package com.example.stepwise;

import android.view.View;

import com.example.stepwise.databinding.ViewStepwiseReviewBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

/** Tạo và hiển thị nhận xét hằng ngày theo luật, lưu ở users/{uid}/reviews/day_{ngày}. */
final class ReviewController {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ViewStepwiseReviewBinding views;
    private int generation;

    ReviewController(ViewStepwiseReviewBinding views) {
        this.views = views;
    }

    void start(FirebaseAuth auth, String uid) {
        stop();
        int requestGeneration = generation;
        views.getRoot().setVisibility(View.VISIBLE);
        views.reviewText.setText(R.string.review_loading);
        views.reviewNote.setText("");
        UserDatabase.userRoot(auth, uid).get().addOnCompleteListener(task -> {
            if (requestGeneration != generation) {
                return; // đã đổi tài khoản hoặc đã dừng
            }
            if (!task.isSuccessful()) {
                views.reviewText.setText(R.string.review_failed);
                return;
            }
            DataSnapshot data = task.getResult();
            LocalDate today = LocalDate.now(ZONE);
            ReviewLogic.Result result = ReviewLogic.review(readInput(data, today));
            String key = "day_" + today;
            DataSnapshot existing = data.child("reviews").child(key);
            String savedText = existing.child("text").getValue(String.class);
            String savedHash = existing.child("inputHash").getValue(String.class);
            if (savedText != null && result.inputHash.equals(savedHash)) {
                views.reviewText.setText(savedText); // số liệu không đổi, dùng lại bản đã lưu
            } else {
                views.reviewText.setText(result.text);
                Map<String, Object> review = new HashMap<>();
                review.put("text", result.text);
                review.put("source", "rule");
                review.put("createdAt", System.currentTimeMillis());
                review.put("inputHash", result.inputHash);
                UserDatabase.userRoot(auth, uid).child("reviews").child(key).setValue(review);
            }
            views.reviewNote.setText(R.string.review_source_rule);
        });
    }

    void stop() {
        generation++;
        views.getRoot().setVisibility(View.GONE);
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
            if (!"finished".equals(run.child("status").getValue(String.class))) continue;
            Object start = run.child("startedAt").getValue();
            if (!(start instanceof Number)) continue;
            LocalDate day = Instant.ofEpochMilli(((Number) start).longValue()).atZone(ZONE).toLocalDate();
            if (day.isBefore(today.minusDays(7)) || !day.isBefore(today)) continue;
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