package com.example.stepwise;

import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Mục tiêu lặp theo tuần, thay đổi có hiệu lực ngày thao tác. */
final class WeeklyGoalHistory {
    private final NavigableMap<LocalDate, GoalHistory.Entry> entries;

    WeeklyGoalHistory(Map<LocalDate, GoalHistory.Entry> existing) {
        entries = new TreeMap<>(existing);
    }
    GoalHistory.Entry at(LocalDate day) {
        Map.Entry<LocalDate, GoalHistory.Entry> entry = entries.floorEntry(day);
        return entry == null ? null : entry.getValue();
    }
    void set(LocalDate day, double target) {
        entries.put(day, new GoalHistory.Entry(true, target));
    }
    void delete(LocalDate day) {
        GoalHistory.Entry current = at(day);
        if (current == null || !current.active) throw new IllegalStateException("No active goal");
        entries.put(day, new GoalHistory.Entry(false, 0));
    }
}
