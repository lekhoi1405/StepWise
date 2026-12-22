package com.example.stepwise;

import java.math.BigDecimal;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

final class StrideInput {
    private StrideInput() {}
    static Double parse(CharSequence raw, Locale locale) {
        String input = raw == null ? "" : raw.toString().trim();
        if (input.isEmpty()) return null;
        char separator = DecimalFormatSymbols.getInstance(locale).getDecimalSeparator();
        StringBuilder normalized = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            int digit = Character.digit(c, 10);
            if (digit >= 0) normalized.append(digit);
            else if (c == separator) normalized.append('.');
            else throw new IllegalArgumentException("Invalid stride");
        }
        if (!normalized.toString().matches("[0-9]+(\\.[0-9]+)?"))
            throw new IllegalArgumentException("Invalid stride");
        double result = new BigDecimal(normalized.toString()).doubleValue();
        if (!Double.isFinite(result) || result <= 0) throw new IllegalArgumentException("Invalid stride");
        return result;
    }
    static double estimateMeters(double heightCm) {
        if (!Double.isFinite(heightCm) || heightCm < 30 || heightCm > 270)
            throw new IllegalArgumentException("Invalid height");
        return heightCm * 0.415 / 100.0;
    }
}
