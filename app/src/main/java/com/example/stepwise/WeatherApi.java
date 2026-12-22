package com.example.stepwise;

import com.google.gson.annotations.SerializedName;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

/** Gọi API thời tiết Open-Meteo (INT-01, INT-02), không cần API key. */
interface WeatherApi {
    @GET("v1/forecast")
    Call<Forecast> getForecast(
            @Query("latitude") double latitude,
            @Query("longitude") double longitude,
            @Query("current") String current,
            @Query("hourly") String hourly,
            @Query("timezone") String timezone,
            @Query("forecast_days") int forecastDays
    );

    final class Forecast {
        @SerializedName("current")
        Current current;

        @SerializedName("hourly")
        Hourly hourly;
    }

    final class Current {
        @SerializedName("temperature_2m")
        Double temperature;

        @SerializedName("relative_humidity_2m")
        Integer humidity;

        @SerializedName("wind_speed_10m")
        Double windSpeed;

        @SerializedName("weather_code")
        Integer weatherCode;
    }

    final class Hourly {
        @SerializedName("time")
        List<String> time;

        @SerializedName("temperature_2m")
        List<Double> temperature;

        @SerializedName("precipitation_probability")
        List<Integer> rainProbability;
    }
}