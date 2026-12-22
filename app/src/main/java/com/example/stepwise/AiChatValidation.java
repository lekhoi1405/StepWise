package com.example.stepwise;

final class AiChatValidation {
    private AiChatValidation() {}
    static boolean goal(String metric, Object value) {
        if (!("steps".equals(metric) || "distance".equals(metric) || "calories".equals(metric))
                || !(value instanceof Number)) return false;
        double number = ((Number) value).doubleValue();
        return Double.isFinite(number) && number > 0
                && (!"distance".equals(metric) || Double.isFinite(number * 1000))
                && (!"steps".equals(metric) || (number == Math.floor(number) && number <= Long.MAX_VALUE));
    }
    static boolean question(String text) {
        return text != null && !text.trim().isEmpty() && text.length() <= 500
                && !text.contains("@")
                && !text.matches("(?s).*[A-Za-z0-9_-]{24,}.*");
    }
}
