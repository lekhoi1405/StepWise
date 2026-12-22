package com.example.stepwise;

import java.util.Locale;
import java.util.regex.Pattern;

/** Chưa có dấu xác nhận đủ ngày và trần đã duyệt nên không phát mục tiêu số. */
final class AiGoalSafety {
    private static final Pattern DIGITS = Pattern.compile("\\d");
    private static final Pattern WORD_NUMBERS = Pattern.compile(
            "(?iu)\\b(một|hai|ba|bốn|năm|sáu|bảy|tám|chín|mười|trăm|nghìn|ngàn|triệu)\\b");
    private AiGoalSafety() {}

    static boolean unsafeGoal(boolean proposed, String answer) {
        if (proposed) return true;
        String text = answer.toLowerCase(Locale.ROOT);
        boolean recommendation = text.contains("mục tiêu") || text.contains("đề xuất")
                || text.contains("gợi ý") || text.contains("nên") || text.contains("hãy")
                || text.contains("thử") || text.contains("có thể đặt");
        return recommendation && (DIGITS.matcher(text).find() || WORD_NUMBERS.matcher(text).find());
    }
}
