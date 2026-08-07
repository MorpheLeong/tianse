package com.tianse.skycolor.data

import kotlinx.serialization.Serializable

/**
 * Open-Meteo API 响应结构（仅取需要的字段）。
 * 文档：https://open-meteo.com/en/docs
 */

@Serializable
data class WeatherResponse(
    val current: CurrentWeather? = null,
    val daily: DailyForecast? = null,
    // Open-Meteo 用 timezone=auto 时回传的真实时区（如 "Asia/Shanghai"），
    // 作为 app 的权威时区，避免依赖模拟器/设备的系统时区。
    val timezone: String? = null,
)

@Serializable
data class CurrentWeather(
    val temperature_2m: Double = 0.0,
    val weather_code: Int = 0,
    val wind_speed_10m: Double = 0.0,
)

@Serializable
data class DailyForecast(
    val sunrise: List<String>? = null,
    val sunset: List<String>? = null,
)
