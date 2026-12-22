package com.example.stepwise;

import static org.junit.Assert.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class WeeklyGoalHistoryTest {
    @Test public void editsAndDeletesApplyTodayAndPreservePreviousDays() {
        LocalDate monday = LocalDate.of(2026, 12, 28);
        Map<LocalDate, GoalHistory.Entry> existing = new HashMap<>();
        WeeklyGoalHistory history = new WeeklyGoalHistory(existing);
        assertNull(history.at(monday.minusDays(1)));
        history.set(monday, 30000);
        history.set(monday.plusDays(2), 35000);
        assertEquals(30000, history.at(monday.plusDays(1)).target, 0);
        assertEquals(35000, history.at(monday.plusDays(2)).target, 0);
        history.delete(monday.plusDays(3));
        assertTrue(history.at(monday.plusDays(2)).active);
        assertFalse(history.at(monday.plusDays(3)).active);
        history.set(monday.plusDays(4), 40000);
        assertFalse(history.at(monday.plusDays(3)).active);
        assertEquals(40000, history.at(monday.plusDays(4)).target, 0);
        assertEquals(40000, history.at(monday.plusWeeks(1)).target, 0);
    }

    @Test public void rejectsInvalidOrDeletingAbsent() {
        WeeklyGoalHistory history = new WeeklyGoalHistory(new HashMap<>());
        LocalDate day = LocalDate.of(2027, 1, 1);
        assertThrows(IllegalStateException.class, () -> history.delete(day));
        assertThrows(IllegalArgumentException.class, () -> history.set(day, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> history.set(day, 0));
    }

    @Test public void mondayStartsWeekAcrossYearBoundary() {
        PeriodSummary.Range week = new PeriodSummary.Range(LocalDate.of(2027, 1, 1),
                PeriodSummary.Period.WEEK);
        assertEquals(LocalDate.of(2026, 12, 28), week.start);
        assertEquals(LocalDate.of(2027, 1, 4), week.end);
    }
}
