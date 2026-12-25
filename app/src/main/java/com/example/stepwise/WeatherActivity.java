package com.example.stepwise;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.stepwise.databinding.ActivityWeatherBinding;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Màn hình thời tiết hiện tại và gợi ý giờ chạy ít mưa (INT-01, INT-02). */
public final class WeatherActivity extends AppCompatActivity {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String[] CITIES = {
            "TP. Hồ Chí Minh", "Hà Nội", "Đà Nẵng", "Cần Thơ"
    };
    private static final double[][] COORDS = {
            {10.8231, 106.6297},
            {21.0285, 105.8542},
            {16.0544, 108.2022},
            {10.0452, 105.7469}
    };

    private ActivityWeatherBinding binding;
    private SharedPreferences prefs;
    private WeatherApi api;
    private Call<WeatherApi.Forecast> activeCall;
    private int currentCity = -1;
    private int generation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityWeatherBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        MainNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_weather, false, null);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });

        prefs = getSharedPreferences("weather_cache", MODE_PRIVATE);
        api = new Retrofit.Builder()
                .baseUrl("https://api.open-meteo.com/")
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(WeatherApi.class);

        binding.weatherToolbar.setNavigationOnClickListener(v -> finish());
        binding.weatherRefresh.setOnClickListener(v -> {
            if (currentCity >= 0) {
                fetchWeather(currentCity);
            }
        });

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, CITIES);
        binding.weatherCity.setAdapter(adapter);
        int savedCity = prefs.getInt("city", 0);
        if (savedCity < 0 || savedCity >= CITIES.length) {
            savedCity = 0;
        }
        binding.weatherCity.setSelection(savedCity, false);
        binding.weatherCity.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position != currentCity) {
                    selectCity(position);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        selectCity(savedCity);
    }

    @Override
    protected void onDestroy() {
        generation++;
        if (activeCall != null) {
            activeCall.cancel();
            activeCall = null;
        }
        super.onDestroy();
    }

    private void selectCity(int cityIndex) {
        currentCity = cityIndex;
        prefs.edit().putInt("city", cityIndex).apply();
        showCached(cityIndex);
        fetchWeather(cityIndex);
    }

    private void showCached(int cityIndex) {
        String cachedCurrent = prefs.getString("current_" + cityIndex, null);
        String cachedSuggestion = prefs.getString("suggest_" + cityIndex, null);
        long updatedAt = prefs.getLong("updated_" + cityIndex, 0);
        if (cachedCurrent != null && updatedAt > 0) {
            showWeatherData(cachedCurrent, cachedSuggestion);
            binding.weatherStatus.setText("Cập nhật lần cuối: " + formatTimestamp(updatedAt));
        } else {
            showWeatherData(null, null);
            binding.weatherStatus.setText("");
        }
    }

    private void showWeatherData(String current, String suggestion) {
        boolean currentAvailable = current != null && !current.trim().isEmpty()
                && !current.startsWith("Chưa có dữ liệu");
        boolean suggestionAvailable = suggestion != null && !suggestion.trim().isEmpty()
                && !suggestion.startsWith("Chưa có dữ liệu") && !suggestion.startsWith("Chưa tìm thấy khung giờ");
        binding.weatherCurrentCard.setVisibility(currentAvailable ? View.VISIBLE : View.GONE);
        binding.weatherSuggestionCard.setVisibility(suggestionAvailable ? View.VISIBLE : View.GONE);
        binding.weatherCurrent.setText(currentAvailable ? current : "");
        binding.weatherSuggestion.setText(suggestionAvailable ? suggestion : "");
    }

    private void fetchWeather(int cityIndex) {
        if (activeCall != null) {
            activeCall.cancel();
        }
        int reqGen = ++generation;
        binding.weatherRefresh.setEnabled(false);
        binding.weatherStatus.setText("Đang tải dữ liệu từ Open-Meteo...");

        activeCall = api.getForecast(
                COORDS[cityIndex][0],
                COORDS[cityIndex][1],
                "temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code",
                "temperature_2m,precipitation_probability",
                "Asia/Ho_Chi_Minh",
                2
        );
        activeCall.enqueue(new Callback<WeatherApi.Forecast>() {
            @Override
            public void onResponse(@NonNull Call<WeatherApi.Forecast> call,
                                   @NonNull Response<WeatherApi.Forecast> response) {
                if (reqGen != generation || isFinishing() || isDestroyed()) {
                    return;
                }
                binding.weatherRefresh.setEnabled(true);
                WeatherApi.Forecast body = response.body();
                if (!response.isSuccessful() || body == null || body.current == null) {
                    showOfflineFallback(cityIndex);
                    return;
                }
                String currentText = formatCurrent(body.current);
                String suggestionText = bestRunSlot(body.hourly);
                long nowMillis = System.currentTimeMillis();

                prefs.edit()
                        .putString("current_" + cityIndex, currentText)
                        .putString("suggest_" + cityIndex, suggestionText)
                        .putLong("updated_" + cityIndex, nowMillis)
                        .apply();

                showWeatherData(currentText, suggestionText);
                binding.weatherStatus.setText("Cập nhật lúc: " + formatTimestamp(nowMillis)
                        + " (Nguồn: Open-Meteo)");
            }

            @Override
            public void onFailure(@NonNull Call<WeatherApi.Forecast> call, @NonNull Throwable t) {
                if (reqGen != generation || isFinishing() || isDestroyed()) {
                    return;
                }
                binding.weatherRefresh.setEnabled(true);
                showOfflineFallback(cityIndex);
            }
        });
    }

    private void showOfflineFallback(int cityIndex) {
        long updatedAt = prefs.getLong("updated_" + cityIndex, 0);
        if (updatedAt > 0) {
            showCached(cityIndex);
            binding.weatherStatus.setText("Không có mạng — đang dùng dữ liệu cập nhật lúc "
                    + formatTimestamp(updatedAt));
        } else {
            binding.weatherStatus.setText("Không tải được thời tiết. Kiểm tra mạng rồi thử lại.");
        }
    }

    private static String formatCurrent(WeatherApi.Current c) {
        StringBuilder text = new StringBuilder();
        if (c.weatherCode != null) text.append(weatherDescription(c.weatherCode));
        if (c.temperature != null) text.append("\nNhiệt độ: ")
                .append(String.format(Locale.getDefault(), "%.1f°C", c.temperature));
        if (c.humidity != null) text.append("\nĐộ ẩm: ").append(c.humidity).append("%");
        if (c.windSpeed != null) text.append("\nGió: ")
                .append(String.format(Locale.getDefault(), "%.1f km/h", c.windSpeed));
        return text.toString().trim();
    }

    /** Chọn khung giờ ít khả năng mưa nhất trong 24h tới (ưu tiên 05:00 - 21:00). */
    private static String bestRunSlot(WeatherApi.Hourly hourly) {
        if (hourly == null || hourly.time == null || hourly.rainProbability == null) {
            return "";
        }
        int n = Math.min(hourly.time.size(), hourly.rainProbability.size());
        LocalDateTime now = LocalDateTime.now(ZONE).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime limit = now.plusHours(24);

        int bestIdx = -1;
        int bestRain = Integer.MAX_VALUE;
        double bestTempDiff = Double.MAX_VALUE;

        for (int i = 0; i < n; i++) {
            Integer rain = hourly.rainProbability.get(i);
            if (rain == null) continue;
            LocalDateTime slot;
            try {
                slot = LocalDateTime.parse(hourly.time.get(i));
            } catch (RuntimeException ignored) {
                continue;
            }
            if (slot.isBefore(now) || slot.isAfter(limit)) continue;
            int hour = slot.getHour();
            if (hour < 5 || hour > 21) continue; // tránh gợi ý nửa đêm

            double temp = (hourly.temperature != null && i < hourly.temperature.size()
                    && hourly.temperature.get(i) != null) ? hourly.temperature.get(i) : 25.0;
            double tempDiff = Math.abs(temp - 24.0); // ưu tiên mức nhiệt mát quanh 24°C

            if (rain < bestRain || (rain == bestRain && tempDiff < bestTempDiff)) {
                bestRain = rain;
                bestTempDiff = tempDiff;
                bestIdx = i;
            }
        }
        if (bestIdx < 0) {
            return "";
        }
        LocalDateTime chosen = LocalDateTime.parse(hourly.time.get(bestIdx));
        String timeRange = String.format(Locale.getDefault(), "%02d:00 - %02d:00 (%s)",
                chosen.getHour(), (chosen.getHour() + 1) % 24,
                chosen.format(DateTimeFormatter.ofPattern("dd/MM")));
        String text = "Khung giờ tốt nhất: " + timeRange + "\nKhả năng mưa: " + bestRain + "%";
        if (hourly.temperature != null && bestIdx < hourly.temperature.size()
                && hourly.temperature.get(bestIdx) != null)
            text += "\nNhiệt độ dự kiến: " + String.format(Locale.getDefault(), "%.1f°C", hourly.temperature.get(bestIdx));
        return text;
    }

    private static String weatherDescription(int code) {
        if (code == 0) return "Trời quang";
        if (code <= 3) return "Ít mây / có mây";
        if (code == 45 || code == 48) return "Có sương mù";
        if (code >= 51 && code <= 57) return "Mưa phùn";
        if (code >= 61 && code <= 67) return "Có mưa";
        if (code >= 80 && code <= 82) return "Mưa rào";
        if (code >= 95) return "Có giông bão";
        return "Thời tiết ổn định";
    }

    private static String formatTimestamp(long millis) {
        return DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.getDefault())
                .format(Instant.ofEpochMilli(millis).atZone(ZONE));
    }
}
