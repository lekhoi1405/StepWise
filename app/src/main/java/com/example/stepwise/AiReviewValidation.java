package com.example.stepwise;

final class AiReviewValidation {
    private AiReviewValidation() {}

    static boolean validSteps(Object value) {
        if (!(value instanceof Number)) return false;
        double n = ((Number) value).doubleValue();
        return Double.isFinite(n) && n >= 0 && n == Math.floor(n);
    }

    static boolean validText(String text) {
        return text != null && !text.trim().isEmpty() && text.trim().length() <= 400
                && !text.matches("(?s).*\\d.*") && !AiGoalSafety.unsafeGoal(false, text);
    }
}
