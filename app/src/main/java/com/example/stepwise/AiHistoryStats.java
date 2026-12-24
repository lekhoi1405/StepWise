package com.example.stepwise;

import java.time.LocalDate;
import org.json.JSONException;
import org.json.JSONObject;

/** Tổng hợp bản ghi hợp lệ, không biến ngày thiếu thành 0. */
final class AiHistoryStats {
    private final LocalDate today;
    private final Bucket all = new Bucket(), recent = new Bucket(), previous = new Bucket();
    private LocalDate first, last;
    private static final class Bucket {
        int days, runs, distances, durations, calories;
        double steps, meters, seconds, kcal;
    }
    AiHistoryStats(LocalDate today) { this.today = today; }
    private Bucket window(LocalDate day) {
        if (!day.isBefore(today.minusDays(29))) return recent;
        if (!day.isBefore(today.minusDays(59))) return previous;
        return null;
    }
    private void includeDate(LocalDate day) {
        if (first == null || day.isBefore(first)) first = day;
        if (last == null || day.isAfter(last)) last = day;
    }
    private static Double nonnegative(Object value) {
        if (!(value instanceof Number)) return null;
        double n = ((Number) value).doubleValue();
        return Double.isFinite(n) && n >= 0 ? n : null;
    }
    void addSteps(LocalDate day, Object value) {
        Double n = nonnegative(value);
        if (day == null || day.isAfter(today) || n == null || n != Math.floor(n)) return;
        if (!Double.isFinite(all.steps + n)) return;
        includeDate(day); recordSteps(all, n); Bucket b = window(day); if (b != null) recordSteps(b, n);
    }
    private void recordSteps(Bucket b, double n) { b.days++; b.steps += n; }
    void addRun(LocalDate day, Object distance, Object duration, Object calories) {
        if (day == null || day.isAfter(today)) return;
        includeDate(day); recordRun(all, distance, duration, calories);
        Bucket b = window(day); if (b != null) recordRun(b, distance, duration, calories);
    }
    private void recordRun(Bucket b, Object distance, Object duration, Object calories) {
        b.runs++;
        Double d = nonnegative(distance), t = nonnegative(duration), c = nonnegative(calories);
        if (d != null && Double.isFinite(b.meters + d)) { b.distances++; b.meters += d; }
        if (t != null && t == Math.floor(t) && Double.isFinite(b.seconds + t)) { b.durations++; b.seconds += t; }
        if (c != null && Double.isFinite(b.kcal + c)) { b.calories++; b.kcal += c; }
    }
    private JSONObject bucket(Bucket b) throws JSONException {
        JSONObject j = new JSONObject();
        j.put("observed_step_days", b.days);
        if (b.days > 0) j.put("observed_steps", b.steps);
        j.put("finished_runs", b.runs);
        j.put("runs_with_distance", b.distances);
        j.put("runs_with_duration", b.durations);
        j.put("runs_with_calories", b.calories);
        if (b.distances > 0) j.put("known_distance_meters", b.meters);
        if (b.durations > 0) j.put("known_active_seconds", b.seconds);
        if (b.calories > 0) j.put("known_calories_kcal", b.kcal);
        return j;
    }
    JSONObject toJson() throws JSONException {
        JSONObject j = new JSONObject();
        if (first != null) j.put("first_observed_date", first.toString());
        if (last != null) j.put("last_observed_date", last.toString());
        j.put("all_recorded", bucket(all));
        j.put("last_30_calendar_days", bucket(recent));
        j.put("previous_30_calendar_days", bucket(previous));
        j.put("limitations", "Chỉ bản ghi có sẵn; ngày thiếu không là 0; bước có thể chưa đủ ngày; các tổng buổi thiếu trường là chưa đầy đủ. Không suy ra số ngày không tập.");
        return j;
    }
}
