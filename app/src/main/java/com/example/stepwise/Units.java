package com.example.stepwise;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** Đơn vị hiển thị quãng đường (km hoặc mile). Dữ liệu luôn lưu theo mét. */
final class Units {
    static final double METERS_PER_MILE = 1609.344;
    private static final String PREFS = "stepwise_settings";
    private static final String KEY = "display_unit";

    private Units() {
    }

    static boolean isMile(Context context) {
        return "mile".equals(prefs(context).getString(KEY, "km"));
    }

    static void save(Context context, String unit) {
        prefs(context).edit().putString(KEY, "mile".equals(unit) ? "mile" : "km").apply();
    }

    static double toMeters(double value, boolean mile) {
        return mile ? value * METERS_PER_MILE : value * 1000.0;
    }

    static String label(boolean mile) {
        return mile ? "mi" : "km";
    }

    static String distance(double meters, boolean mile) {
        double value = mile ? meters / METERS_PER_MILE : meters / 1000.0;
        return String.format(Locale.getDefault(), "%.2f %s", value, label(mile));
    }

    /** Đổi pace từ giây trên km sang giây trên đơn vị đang chọn. */
    static double paceSeconds(double secondsPerKm, boolean mile) {
        return mile ? secondsPerKm * METERS_PER_MILE / 1000.0 : secondsPerKm;
    }

    static String paceUnit(boolean mile) {
        return mile ? "phút/mile" : "phút/km";
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}