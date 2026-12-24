package com.example.stepwise;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Collections;

public class GoalHistoryTest {
    private final LocalDate day = LocalDate.of(2026, 12, 21);
    private final GoalHistory history = new GoalHistory(Collections.emptyMap());

    @Test
    public void firstGoalStartsTodayAndDoesNotInventEarlierHistory() {
        history.set(day, 5000);
        assertNull(history.at(day.minusDays(1)));
        assertEquals(5000, history.at(day).target, 0);
    }

    @Test
    public void sameDayLastEditWinsAndEarlierDaysStayUnchanged() {
        history.set(day.minusDays(1), 5000);
        history.set(day, 7000);
        history.set(day, 8000);
        assertEquals(5000, history.at(day.minusDays(1)).target, 0);
        assertEquals(8000, history.at(day).target, 0);
        assertNull(history.pending(day));
    }

    @Test
    public void deletionAndRecreationTakeEffectImmediately() {
        history.set(day.minusDays(1), 5000);
        history.scheduleDelete(day);
        assertFalse(history.at(day).active);
        assertEquals(5000, history.at(day.minusDays(1)).target, 0);
        history.set(day, 6000);
        assertEquals(6000, history.at(day).target, 0);
    }

    @Test
    public void oldPendingChangeIsKeptUntilExplicitlyCanceled() {
        java.util.Map<LocalDate, GoalHistory.Entry> old = new java.util.HashMap<>();
        old.put(day.minusDays(1), new GoalHistory.Entry(true, 5000));
        old.put(day.plusDays(1), new GoalHistory.Entry(false, 0));
        GoalHistory migrated = new GoalHistory(old);
        migrated.set(day, 7500);
        assertEquals(7500, migrated.at(day).target, 0);
        assertFalse(migrated.at(day.plusDays(1)).active);
        migrated.cancelPending(day);
        assertEquals(7500, migrated.at(day.plusDays(1)).target, 0);
        assertEquals(5000, migrated.at(day.minusDays(1)).target, 0);
        assertThrows(IllegalArgumentException.class, () -> migrated.set(day, Double.NaN));
    }

    @Test
    public void dayUsesVietnamTimezoneAtMidnight() {
        java.time.Instant before = java.time.Instant.parse("2026-12-21T16:59:59Z");
        java.time.Instant after = java.time.Instant.parse("2026-12-21T17:00:00Z");
        assertEquals(day, before.atZone(GoalHistory.ZONE).toLocalDate());
        assertEquals(day.plusDays(1), after.atZone(GoalHistory.ZONE).toLocalDate());
    }
}
