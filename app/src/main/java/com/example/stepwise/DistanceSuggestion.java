package com.example.stepwise;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Gợi ý tham khảo từ các ngày có buổi đã hoàn thành trong bảy ngày gần nhất. */
final class DistanceSuggestion {
    static final class Result {
        final double km;
        final boolean fromRuns;

        Result(double km, boolean fromRuns) {
            this.km = km;
            this.fromRuns = fromRuns;
        }
    }

    static Result calculate(List<PeriodSummary.Run> runs, LocalDate today, String level) {
        Map<LocalDate, Double> byDay = new HashMap<>();
        Set<String> seen = new HashSet<>();
        for (PeriodSummary.Run run : runs) {
            if (run == null || !"finished".equals(run.status) || run.id == null || run.id.isEmpty()
                    || run.startedAt == null || run.startedAt < 0 || run.meters == null
                    || !Double.isFinite(run.meters) || run.meters < 100) continue;
            LocalDate day;
            try {
                day = Instant.ofEpochMilli(run.startedAt).atZone(PeriodSummary.ZONE).toLocalDate();
            } catch (DateTimeException invalid) {
                continue;
            }
            if (day.isBefore(today.minusDays(6)) || day.isAfter(today) || !seen.add(run.id)) continue;
            double sum = byDay.getOrDefault(day, 0d) + run.meters;
            if (Double.isFinite(sum)) byDay.put(day, sum);
        }
        if (byDay.isEmpty()) return profile(level);

        double meanMeters = 0;
        int count = 0;
        for (double meters : byDay.values()) {
            count++;
            meanMeters += (meters - meanMeters) / count;
        }
        // Một hoặc hai ngày: giữ mức đã ghi nhận; từ ba ngày: tăng 10% như quy tắc cũ.
        double km = (meanMeters / 1000d) * (count >= 3 ? 1.1d : 1d);
        if (!Double.isFinite(km) || !Double.isFinite(km * 1000d)) return profile(level);
        return new Result(Math.max(0.1d, Math.floor(km * 10d) / 10d), true);
    }

    private static Result profile(String level) {
        return new Result("high".equals(level) ? 4d : "moderate".equals(level) ? 3d : 1.5d, false);
    }
}
