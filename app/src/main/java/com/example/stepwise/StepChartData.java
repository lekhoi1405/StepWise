package com.example.stepwise;

import java.time.LocalDate;
import java.util.Map;

final class StepChartData {
    private StepChartData() {}
    static Double[] recent(LocalDate today, Map<LocalDate, Double> observed) {
        Double[] result = new Double[7];
        for (int i = 0; i < result.length; i++) {
            Double value = observed.get(today.minusDays(6 - i));
            result[i] = value != null && Double.isFinite(value) && value >= 0 ? value : null;
        }
        return result;
    }
    static int percent(Double value, double maximum) {
        if (value == null || maximum <= 0) return 0;
        return (int) Math.round(value * 100 / maximum);
    }
}
