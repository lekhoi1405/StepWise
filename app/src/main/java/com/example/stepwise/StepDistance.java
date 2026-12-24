package com.example.stepwise;

/** Ước tính riêng từ bước đã quan sát, không cộng với GPS. */
final class StepDistance {
    private StepDistance() {}
    static Double estimate(Double steps, Double strideMeters) {
        if (steps == null || strideMeters == null || !Double.isFinite(steps)
                || !Double.isFinite(strideMeters) || steps < 0 || steps != Math.floor(steps)
                || strideMeters <= 0) return null;
        double meters = steps * strideMeters;
        return Double.isFinite(meters) ? meters : null;
    }
}
