package com.example.stepwise;

/** Giá trị đã kiểm tra cấu trúc, quãng đường được chuyển về mét. */
final class GoalProposal {
    final String metric;
    final String period;
    final double target;

    private GoalProposal(String metric, String period, double target) {
        this.metric = metric; this.period = period; this.target = target;
    }

    static GoalProposal fromAi(String metric, String period, Object value) {
        if (!("daily".equals(period) || "weekly".equals(period))
                || !AiChatValidation.goal(metric, value)) return null;
        double number = ((Number) value).doubleValue();
        double target = "distance".equals(metric) ? number * 1000.0 : number;
        return Double.isFinite(target) && target > 0 ? new GoalProposal(metric, period, target) : null;
    }

    static GoalProposal fromAi(String metric, String period, String unit, Object value) {
        String expected = "steps".equals(metric) ? "steps"
                : "distance".equals(metric) ? "km"
                : "calories".equals(metric) ? "kcal" : null;
        if (expected == null || !expected.equals(unit)) return null;
        return fromAi(metric, period, value);
    }

    static GoalProposal fromStoredUnits(String metric, String period, double target) {
        if (!("daily".equals(period) || "weekly".equals(period))
                || !AiChatValidation.goal(metric, target)) return null;
        return new GoalProposal(metric, period, target);
    }

    double displayValue(boolean miles) {
        return "distance".equals(metric) ? target / (miles ? Units.METERS_PER_MILE : 1000.0) : target;
    }
}
