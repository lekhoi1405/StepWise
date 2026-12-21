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
    public void lastEditWinsAndCanBeCanceled() {
        history.set(day, 5000);
        history.set(day, 7000);
        history.set(day, 8000);
        assertEquals(5000, history.at(day).target, 0);
        assertEquals(8000, history.pending(day).target, 0);
        history.cancelPending(day);
        assertEquals(5000, history.at(day.plusDays(1)).target, 0);
    }

    @Test
    public void deletionIsScheduledAndRecreationStartsOnItsDay() {
        history.set(day, 5000);
        history.scheduleDelete(day);
        assertTrue(history.at(day).active);
        assertFalse(history.at(day.plusDays(1)).active);
        history.set(day.plusDays(1), 6000);
        assertEquals(5000, history.at(day).target, 0);
        assertEquals(6000, history.at(day.plusDays(1)).target, 0);
    }

    @Test
    public void cancelDeleteKeepsGoalAndInvalidTargetsFail() {
        history.set(day, 5000);
        history.scheduleDelete(day);
        history.cancelPending(day);
        assertTrue(history.at(day.plusDays(1)).active);
        assertThrows(IllegalArgumentException.class, () -> history.set(day, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> history.set(day, 0));
    }

    @Test
    public void replacingScheduledDeleteAndLookingUpAfterManyDays() {
        history.set(day, 5000);
        history.scheduleDelete(day);
        history.set(day, 7500);
        assertEquals(5000, history.at(day).target, 0);
        assertEquals(7500, history.at(day.plusDays(14)).target, 0);
        assertEquals(2, history.snapshot().size());
    }

    @Test
    public void dayUsesVietnamTimezoneAtMidnight() {
        java.time.Instant before = java.time.Instant.parse("2026-12-21T16:59:59Z");
        java.time.Instant after = java.time.Instant.parse("2026-12-21T17:00:00Z");
        assertEquals(day, before.atZone(GoalHistory.ZONE).toLocalDate());
        assertEquals(day.plusDays(1), after.atZone(GoalHistory.ZONE).toLocalDate());
    }
}
