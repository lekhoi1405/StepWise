package com.example.stepwise;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Tổng hợp nguồn đã đọc. Không suy ra phạm vi đo hoặc giá trị còn thiếu. */
final class PeriodSummary {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    enum Period { DAY, WEEK, MONTH }
    enum Source { LOADING, READY, ERROR }
    enum Quality { VALUE, PARTIAL, MISSING, ERROR, LOADING }

    static final class Range {
        final LocalDate start;
        final LocalDate end;

        Range(LocalDate date, Period period) {
            if (period == Period.WEEK) {
                start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                end = start.plusWeeks(1);
            } else if (period == Period.MONTH) {
                start = date.withDayOfMonth(1);
                end = start.plusMonths(1);
            } else {
                start = date;
                end = start.plusDays(1);
            }
        }

        boolean contains(LocalDate date) {
            return !date.isBefore(start) && date.isBefore(end);
        }
    }

    static final class Run {
        final String id;
        final String status;
        final Long startedAt;
        final Double seconds;
        final Double meters;
        final Double calories;
        final Double steps;

        Run(String id, String status, Long startedAt, Double seconds,
            Double meters, Double calories, Double steps) {
            this.id = id;
            this.status = status;
            this.startedAt = startedAt;
            this.seconds = seconds;
            this.meters = meters;
            this.calories = calories;
            this.steps = steps;
        }
    }

    static final class Metric {
        final Double value;
        final Quality quality;

        Metric(Double value, Quality quality) {
            this.value = value;
            this.quality = quality;
        }
    }

    final Metric runs;
    final Metric duration;
    final Metric steps;
    final Metric distance;
    final Metric calories;

    private PeriodSummary(Metric runs, Metric duration, Metric steps, Metric distance, Metric calories) {
        this.runs = runs;
        this.duration = duration;
        this.steps = steps;
        this.distance = distance;
        this.calories = calories;
    }

    static PeriodSummary calculate(Range range, Collection<Run> inputRuns,
                                   Map<LocalDate, Double> inputSteps, Source runSource,
                                   Source stepSource, Double strideMeters, boolean sameCoverage) {
        Set<String> seen = new HashSet<>();
        int count = 0;
        int missingDuration = 0;
        int missingDistance = 0;
        int missingCalories = 0;
        int missingRunSteps = 0;
        double seconds = 0;
        double meters = 0;
        double kcal = 0;
        double runSteps = 0;
        boolean hasDuration = false;
        boolean hasDistance = false;
        boolean hasCalories = false;
        boolean unknownRunDate = false;

        for (Run run : inputRuns) {
            if (run == null || !"finished".equals(run.status)) continue;
            if (run.id == null || run.id.isEmpty()) {
                unknownRunDate = true;
                continue;
            }
            if (!seen.add(run.id)) continue;
            if (run.startedAt == null || run.startedAt < 0) {
                unknownRunDate = true;
                continue;
            }
            LocalDate day;
            try {
                day = Instant.ofEpochMilli(run.startedAt).atZone(ZONE).toLocalDate();
            } catch (RuntimeException error) {
                unknownRunDate = true;
                continue;
            }
            if (!range.contains(day)) continue;
            count++;
            if (whole(run.seconds) && Double.isFinite(seconds + run.seconds)) {
                seconds += run.seconds;
                hasDuration = true;
            } else missingDuration++;
            if (valid(run.meters) && Double.isFinite(meters + run.meters)) {
                meters += run.meters;
                hasDistance = true;
            } else missingDistance++;
            if (valid(run.calories) && Double.isFinite(kcal + run.calories)) {
                kcal += run.calories;
                hasCalories = true;
            } else missingCalories++;
            if (whole(run.steps) && Double.isFinite(runSteps + run.steps)) runSteps += run.steps;
            else missingRunSteps++;
        }

        double stepCount = 0;
        boolean hasSteps = false;
        boolean missingStepDay = false;
        for (LocalDate date = range.start; date.isBefore(range.end); date = date.plusDays(1)) {
            Double value = inputSteps.get(date);
            if (whole(value) && Double.isFinite(stepCount + value)) {
                stepCount += value;
                hasSteps = true;
            } else missingStepDay = true;
        }
        Metric countMetric = sourceMetric(runSource, count > 0, (double) count, unknownRunDate);
        Metric durationMetric = sourceMetric(runSource, hasDuration, seconds,
                missingDuration > 0 || unknownRunDate);
        Metric stepMetric = sourceMetric(stepSource, hasSteps, stepCount, true);

        boolean canAddSteps = runSource == Source.READY && stepSource == Source.READY
                && !unknownRunDate && sameCoverage && !missingStepDay && hasSteps
                && missingRunSteps == 0 && missingDistance == 0
                && strideMeters != null && Double.isFinite(strideMeters) && strideMeters > 0;
        if (canAddSteps) {
            double combined = meters + Math.max(0, stepCount - runSteps) * strideMeters;
            canAddSteps = Double.isFinite(combined);
            if (canAddSteps) meters = combined;
        }
        if (canAddSteps) {
            hasDistance = true;
        }
        Metric distanceMetric;
        if (runSource == Source.ERROR || (sameCoverage && stepSource == Source.ERROR)) {
            distanceMetric = new Metric(null, Quality.ERROR);
        } else if (runSource == Source.LOADING || (sameCoverage && stepSource == Source.LOADING)) {
            distanceMetric = new Metric(null, Quality.LOADING);
        } else {
            distanceMetric = new Metric(hasDistance ? meters : null,
                    hasDistance ? (canAddSteps ? Quality.VALUE : Quality.PARTIAL) : Quality.MISSING);
        }
        Metric calorieMetric = sourceMetric(runSource, hasCalories, kcal,
                missingCalories > 0 || unknownRunDate);
        return new PeriodSummary(countMetric, durationMetric, stepMetric, distanceMetric, calorieMetric);
    }

    private static Metric sourceMetric(Source source, boolean present, double value, boolean partial) {
        if (source == Source.ERROR) return new Metric(null, Quality.ERROR);
        if (source == Source.LOADING) return new Metric(null, Quality.LOADING);
        if (!present) return new Metric(null, Quality.MISSING);
        return new Metric(value, partial ? Quality.PARTIAL : Quality.VALUE);
    }

    private static boolean valid(Double value) {
        return value != null && Double.isFinite(value) && value >= 0;
    }

    private static boolean whole(Double value) {
        return valid(value) && value <= Long.MAX_VALUE && value == Math.floor(value);
    }
}

