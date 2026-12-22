package com.example.stepwise;

import java.math.BigDecimal;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

final class ProfileInput {
    static final int NAME_LIMIT = 60;

    enum Measure {
        AGE(1, 120, false),
        HEIGHT(30, 270, true),
        WEIGHT(2, 500, true),
        STRIDE(20, 200, true);

        final int min;
        final int max;
        final boolean decimal;

        Measure(int min, int max, boolean decimal) {
            this.min = min;
            this.max = max;
            this.decimal = decimal;
        }
    }

    enum Problem { REQUIRED, TOO_LONG, INVALID_NUMBER, OUT_OF_RANGE }

    static final class Invalid extends Exception {
        final Problem problem;

        Invalid(Problem problem) {
            this.problem = problem;
        }
    }

    private ProfileInput() {
    }

    static String name(CharSequence raw) throws Invalid {
        String name = trim(raw);
        if (name.isEmpty()) {
            throw new Invalid(Problem.REQUIRED);
        }
        if (name.codePointCount(0, name.length()) > NAME_LIMIT) {
            throw new Invalid(Problem.TOO_LONG);
        }
        return name;
    }

    static Number measurement(CharSequence raw, Measure measure, Locale locale) throws Invalid {
        String input = trim(raw);
        if (input.isEmpty()) {
            return null;
        }
        char separator = DecimalFormatSymbols.getInstance(locale).getDecimalSeparator();
        StringBuilder normalized = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char character = input.charAt(i);
            int digit = Character.digit(character, 10);
            if (digit >= 0) {
                normalized.append(digit);
            } else if (character == separator && measure.decimal) {
                normalized.append('.');
            } else if (character == '-' && i == 0) {
                normalized.append(character);
            } else {
                throw new Invalid(Problem.INVALID_NUMBER);
            }
        }
        if (!normalized.toString().matches("-?[0-9]+(\\.[0-9]+)?")) {
            throw new Invalid(Problem.INVALID_NUMBER);
        }
        BigDecimal value = new BigDecimal(normalized.toString());
        if (value.compareTo(BigDecimal.valueOf(measure.min)) < 0
                || value.compareTo(BigDecimal.valueOf(measure.max)) > 0) {
            throw new Invalid(Problem.OUT_OF_RANGE);
        }
        if (measure.decimal) {
            return value.doubleValue();
        }
        return value.intValueExact();
    }

    private static String trim(CharSequence input) {
        int start = 0;
        int end = input.length();
        while (start < end && isSpace(input.charAt(start))) {
            start++;
        }
        while (start < end && isSpace(input.charAt(end - 1))) {
            end--;
        }
        return input.subSequence(start, end).toString();
    }

    private static boolean isSpace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character);
    }

    static Double effectiveStrideMeters(com.google.firebase.database.DataSnapshot profile) {
        if (profile == null) return null;
        Object stride = profile.child("strideMeters").getValue();
        if (stride instanceof Number) {
            double value = ((Number) stride).doubleValue();
            if (Double.isFinite(value) && value > 0) return value;
        }
        Object height = profile.child("heightCm").getValue();
        if (height instanceof Number) {
            double cm = ((Number) height).doubleValue();
            if (Double.isFinite(cm) && cm > 0) return (cm / 100.0) * 0.415;
        }
        return null;
    }
}
