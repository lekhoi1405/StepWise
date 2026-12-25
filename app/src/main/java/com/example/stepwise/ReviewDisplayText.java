package com.example.stepwise;

import java.util.Locale;

/** Ẩn câu chỉ báo thiếu số liệu; không thay đổi nội dung nhận xét đã lưu. */
final class ReviewDisplayText {
    static String visible(String text) {
        if (text == null || text.trim().isEmpty()) return "";
        String normalized = text.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("chưa có đủ dữ liệu để nhận xét")) return "";
        StringBuilder result = new StringBuilder();
        for (String sentence : text.trim().split("(?<=[.!?])\\s+")) {
            String lower = sentence.toLowerCase(Locale.ROOT);
            if (lower.contains("chưa có dữ liệu") || lower.contains("chưa đủ dữ liệu")
                    || lower.contains("chưa có đủ dữ liệu")
                    || lower.contains("chưa đủ ngày có số bước")
                    || lower.contains("hãy ghi thêm vài ngày dữ liệu")) continue;
            if (result.length() > 0) result.append(' ');
            result.append(sentence);
        }
        return result.toString().trim();
    }

    private ReviewDisplayText() {}
}
