package com.example.stepwise;

import static org.junit.Assert.*;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import org.junit.Test;

public class DistanceSuggestionTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

    private static PeriodSummary.Run run(String id, String status, LocalDate day, Double meters) {
        Long start = day == null ? null : day.atTime(12, 0).atZone(PeriodSummary.ZONE)
                .toInstant().toEpochMilli();
        return new PeriodSummary.Run(id, status, start, null, meters, null, null);
    }

    @Test public void profileAndMissingProfileFallback() {
        assertEquals(1.5, DistanceSuggestion.calculate(Collections.emptyList(), TODAY, "low").km, 0.001);
        assertEquals(3, DistanceSuggestion.calculate(Collections.emptyList(), TODAY, "moderate").km, 0.001);
        assertEquals(4, DistanceSuggestion.calculate(Collections.emptyList(), TODAY, "high").km, 0.001);
        DistanceSuggestion.Result missing = DistanceSuggestion.calculate(Collections.emptyList(), TODAY, null);
        assertFalse(missing.fromRuns);
        assertEquals(1.5, missing.km, 0.001);
    }

    @Test public void oneDayIncludesTodayAndBothRuns() {
        DistanceSuggestion.Result result = DistanceSuggestion.calculate(Arrays.asList(
                run("a", "finished", TODAY, 1200d), run("b", "finished", TODAY, 800d)), TODAY, null);
        assertTrue(result.fromRuns);
        assertEquals(2, result.km, 0.001);
    }

    @Test public void twoDaysUseMeanOfRecordedDaysNotMissingDays() {
        DistanceSuggestion.Result result = DistanceSuggestion.calculate(Arrays.asList(
                run("a", "finished", TODAY.minusDays(6), 1000d),
                run("b", "finished", TODAY, 3000d)), TODAY, "high");
        assertEquals(2, result.km, 0.001);
    }

    @Test public void threeDaysUseMeanAndTenPercent() {
        DistanceSuggestion.Result result = DistanceSuggestion.calculate(Arrays.asList(
                run("a", "finished", TODAY.minusDays(4), 1000d),
                run("b", "finished", TODAY.minusDays(1), 2000d),
                run("c", "finished", TODAY, 3000d)), TODAY, "low");
        assertEquals(2.2, result.km, 0.001);
    }

    @Test public void skipsDraftBadMissingShortDuplicateAndOutOfRange() {
        PeriodSummary.Run good = run("good", "finished", TODAY, 1200d);
        DistanceSuggestion.Result result = DistanceSuggestion.calculate(Arrays.asList(
                null, good, good, run("draft", "draft", TODAY, 100000d),
                run("missing", "finished", null, 5000d), run("no-distance", "finished", TODAY, null),
                new PeriodSummary.Run("negative-time", "finished", -1L, null, 1000d, null, null),
                run("negative", "finished", TODAY, -100d), run("short", "finished", TODAY, 99d),
                run("nan", "finished", TODAY, Double.NaN), run("inf", "finished", TODAY, Double.POSITIVE_INFINITY),
                run("old", "finished", TODAY.minusDays(7), 9000d),
                run("future", "finished", TODAY.plusDays(1), 9000d)), TODAY, null);
        assertTrue(result.fromRuns);
        assertEquals(1.2, result.km, 0.001);
        assertFalse(DistanceSuggestion.calculate(Collections.singletonList(
                run("short", "finished", TODAY, 99d)), TODAY, null).fromRuns);
    }

    @Test public void formatsKmAndMilesFromSameMeters() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            assertEquals("1.00 km", Units.distance(1000, false));
            assertEquals("1.00 mi", Units.distance(1609.344, true));
            assertEquals(1609.344, Units.toMeters(1, true), 0.0001);
        } finally {
            Locale.setDefault(previous);
        }
    }
}
