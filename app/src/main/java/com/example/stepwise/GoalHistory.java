package com.example.stepwise;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Quy tắc ngày hiệu lực của một mục tiêu; dữ liệu cũ phải được xử lý riêng. */
final class GoalHistory {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static final class Entry {
        final boolean active;
        final double target;

        Entry(boolean active, double target) {
            if (active && (!Double.isFinite(target) || target <= 0)) {
                throw new IllegalArgumentException("Target must be finite and positive");
            }
            this.active = active;
            this.target = target;
        }
    }

    private final NavigableMap<LocalDate, Entry> entries;

    GoalHistory(Map<LocalDate, Entry> entries) {
        this.entries = new TreeMap<>(entries);
    }

    Entry at(LocalDate day) {
        Map.Entry<LocalDate, Entry> entry = entries.floorEntry(day);
        return entry == null ? null : entry.getValue();
    }

    Entry pending(LocalDate today) {
        return entries.get(today.plusDays(1));
    }

    void set(LocalDate today, double target) {
        Entry current = at(today);
        LocalDate effective = current == null || !current.active ? today : today.plusDays(1);
        entries.put(effective, new Entry(true, target));
    }

    void scheduleDelete(LocalDate today) {
        Entry current = at(today);
        if (current == null || !current.active) {
            throw new IllegalStateException("No active goal");
        }
        entries.put(today.plusDays(1), new Entry(false, 0));
    }

    void cancelPending(LocalDate today) {
        entries.remove(today.plusDays(1));
    }

    Map<LocalDate, Entry> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(entries));
    }
}
