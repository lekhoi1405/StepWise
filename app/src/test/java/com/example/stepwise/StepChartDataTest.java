package com.example.stepwise;

import static org.junit.Assert.*;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class StepChartDataTest {
    @Test public void preservesMissingAndZeroAcrossYearBoundary() {
        LocalDate today = LocalDate.of(2027, 1, 2);
        Map<LocalDate, Double> steps = new HashMap<>();
        steps.put(LocalDate.of(2026, 12, 27), 0d);
        steps.put(LocalDate.of(2027, 1, 1), 500d);
        steps.put(today, Double.NaN);
        Double[] result = StepChartData.recent(today, steps);
        assertEquals(Double.valueOf(0), result[0]);
        assertNull(result[1]);
        assertEquals(Double.valueOf(500), result[5]);
        assertNull(result[6]);
        assertEquals(0, StepChartData.percent(0d, 0));
        assertEquals(100, StepChartData.percent(500d, 500));
        assertEquals(50, StepChartData.percent(250d, 500));
    }
}
