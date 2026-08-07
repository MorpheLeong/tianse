package com.tianse.skycolor.data

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Open-Meteo 接口（免 key，免费）。
 * 一次调用同时拿 current 天气 + daily 日出日落。
 */
interface WeatherApi {
    @GET("v1/forecast")
    suspend fun currentWeather(
        @Query("latitude") lat: Double,
        @Query("longitude") lng: Double,
        @Query("current") current: String = "temperature_2m,weather_code,wind_speed_10m",
        @Query("daily") daily: String = "sunrise,sunset",
        @Query("timezone") timezone: String = "auto",
    ): WeatherResponse
}
