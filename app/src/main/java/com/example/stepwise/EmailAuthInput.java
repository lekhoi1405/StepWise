package com.example.stepwise;

import android.util.Patterns;

/** Chỉ kiểm tra đầu vào; Firebase vẫn quyết định chính sách mật khẩu cuối cùng. */
final class EmailAuthInput {
    static boolean email(String value) {
        return value != null && Patterns.EMAIL_ADDRESS.matcher(value.trim()).matches();
    }
    static boolean password(String value, boolean registering) {
        return value != null && !value.isEmpty() && (!registering || value.length() >= 6);
    }
    static boolean matches(String value, String confirmation) {
        return confirmation != null && !confirmation.isEmpty() && confirmation.equals(value);
    }
    private EmailAuthInput() {}
}
