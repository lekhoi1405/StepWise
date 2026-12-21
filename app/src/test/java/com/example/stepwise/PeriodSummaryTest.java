package com.example.stepwise;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class PeriodSummaryTest {
    private static final PeriodSummary.Source READY = PeriodSummary.Source.READY;
    private static final LocalDate DAY = LocalDate.of(2026, 12, 21);

    private static PeriodSummary.Run run(String id, String status, String time,
                                        Double meters, Double seconds, Double steps, Double kcal) {
        return new PeriodSummary.Run(id, status, Instant.parse(time).toEpochMilli(),
                seconds, meters, kcal, steps);
    }

    @Test
    public void rangesAreHalfOpenVietnamDaysWeeksAndMonths() {
        PeriodSummary.Range week = new PeriodSummary.Range(LocalDate.of(2027, 1, 3), PeriodSummary.Period.WEEK);
        assertEquals(LocalDate.of(2026, 12, 28), week.start);
        assertEquals(LocalDate.of(2027, 1, 4), week.end);
        assertTrue(week.contains(LocalDate.of(2027, 1, 3)));
        assertFalse(week.contains(week.end));
        PeriodSummary.Range month = new PeriodSummary.Range(LocalDate.of(2026, 12, 31), PeriodSummary.Period.MONTH);
        assertEquals(LocalDate.of(2027, 1, 1), month.end);
        assertEquals(LocalDate.of(2027, 1, 1), new PeriodSummary.Range(
                month.end, PeriodSummary.Period.DAY).start);
    }

    @Test
    public void completeCoverageCombinesOnlyOutsideStepsAndDeduplicates() {
        PeriodSummary.Run item = run("one", "finished", "2026-12-21T16:55:00Z",
                2000d, 1200d, 2000d, 50d);
        PeriodSummary.Run draft = run("draft", "draft", "2026-12-21T16:55:00Z",
                9000d, 100d, 1000d, 99d);
        Map<LocalDate, Double> steps = Collections.singletonMap(DAY, 6000d);
        PeriodSummary result = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Arrays.asList(item, item, draft), steps, READY, READY, 0.7, true);
        assertEquals(1, result.runs.value, 0);
        assertEquals(4800, result.distance.value, 0.001);
        assertEquals(PeriodSummary.Quality.VALUE, result.distance.quality);
        assertEquals(50, result.calories.value, 0);
        assertEquals(PeriodSummary.Quality.PARTIAL, result.steps.quality);
    }

    @Test
    public void runCrossingMidnightBelongsOnlyToStartDay() {
        PeriodSummary.Run item = run("night", "finished", "2026-12-21T16:55:00Z",
                1000d, 1200d, null, null);
        PeriodSummary before = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.singletonList(item), Collections.emptyMap(), READY, READY, null, false);
        PeriodSummary after = PeriodSummary.calculate(new PeriodSummary.Range(DAY.plusDays(1), PeriodSummary.Period.DAY),
                Collections.singletonList(item), Collections.emptyMap(), READY, READY, null, false);
        assertEquals(1000, before.distance.value, 0);
        assertEquals(PeriodSummary.Quality.PARTIAL, before.distance.quality);
        assertNull(after.runs.value);
    }

    @Test
    public void missingAndZeroAreDistinctAndMetricsAreIndependent() {
        PeriodSummary.Run item = run("one", "finished", "2026-12-21T04:00:00Z",
                0d, null, null, null);
        Map<LocalDate, Double> steps = new HashMap<>();
        steps.put(DAY, 0d);
        PeriodSummary result = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.singletonList(item), steps, READY, READY, null, false);
        assertEquals(0, result.distance.value, 0);
        assertEquals(0, result.steps.value, 0);
        assertEquals(PeriodSummary.Quality.MISSING, result.duration.quality);
        assertEquals(PeriodSummary.Quality.MISSING, result.calories.quality);
        PeriodSummary none = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.emptyList(), Collections.emptyMap(), READY, READY, null, false);
        assertNull(none.steps.value);
        assertNull(none.distance.value);
    }

    @Test
    public void separateSourceErrorsDoNotHideOtherValues() {
        PeriodSummary.Run item = run("one", "finished", "2026-12-21T04:00:00Z",
                1000d, 300d, null, null);
        PeriodSummary stepError = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.singletonList(item), Collections.emptyMap(), READY, PeriodSummary.Source.ERROR, null, false);
        assertEquals(PeriodSummary.Quality.ERROR, stepError.steps.quality);
        assertEquals(1000, stepError.distance.value, 0);
        PeriodSummary runError = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.emptyList(), Collections.singletonMap(DAY, 50d), PeriodSummary.Source.ERROR, READY, null, false);
        assertEquals(PeriodSummary.Quality.ERROR, runError.runs.quality);
        assertEquals(50, runError.steps.value, 0);
    }

    @Test
    public void missingRunFieldsAndUnknownDateMarkKnownTotalsPartial() {
        PeriodSummary.Run known = run("one", "finished", "2026-12-21T04:00:00Z",
                1000d, 300d, null, null);
        PeriodSummary.Run unknown = new PeriodSummary.Run("two", "finished", null, 20d, 30d, 10d, null);
        PeriodSummary result = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Arrays.asList(known, unknown), Collections.emptyMap(), READY, READY, null, false);
        assertEquals(PeriodSummary.Quality.PARTIAL, result.runs.quality);
        assertEquals(PeriodSummary.Quality.PARTIAL, result.duration.quality);
        assertEquals(PeriodSummary.Quality.MISSING, result.calories.quality);
    }

    @Test
    public void malformedValuesDoNotBecomeZeroOrCompleteCoverage() {
        PeriodSummary.Run bad = run("bad", "finished", "2026-12-21T04:00:00Z",
                Double.NaN, 1.5, -1d, Double.POSITIVE_INFINITY);
        PeriodSummary result = PeriodSummary.calculate(new PeriodSummary.Range(DAY, PeriodSummary.Period.DAY),
                Collections.singletonList(bad), Collections.singletonMap(DAY, 1.5), READY, READY, .7, true);
        assertEquals(PeriodSummary.Quality.MISSING, result.duration.quality);
        assertEquals(PeriodSummary.Quality.MISSING, result.distance.quality);
        assertEquals(PeriodSummary.Quality.MISSING, result.steps.quality);
        assertEquals(PeriodSummary.Quality.MISSING, result.calories.quality);
    }
}

