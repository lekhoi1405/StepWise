package com.example.stepwise;

import java.time.*;
import java.util.List;

final class DistanceSuggestion {
    static double km(List<PeriodSummary.Run> runs, LocalDate today, String level) {
        double total = 0, longest = 0;
        int count = 0;
        for (PeriodSummary.Run r : runs) {
            if (r.startedAt == null || r.meters == null || r.meters < 100) continue;
            LocalDate d = Instant.ofEpochMilli(r.startedAt).atZone(PeriodSummary.ZONE).toLocalDate();
            if (d.isBefore(today.minusDays(7)) || !d.isBefore(today)) continue;
            total += r.meters;
            longest = Math.max(longest, r.meters);
            count++;
        }
        if (count == 0) return "high".equals(level) ? 4 : "moderate".equals(level) ? 3 : 1.5;
        double meters = Math.min(total / count * 1.1, longest * 1.2);
        return Math.max(0.1, Math.floor(meters / 100) / 10);
    }
}