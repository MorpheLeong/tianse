package com.tianse.skycolor.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/**
 * 天色 · 天气仓库
 *
 * 调 Open-Meteo 拿当前天气 + 当日日出日落。
 * 失败时抛出异常，由 SkyRepository 保留已有缓存状态。
 */
class WeatherRepository {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val api: WeatherApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(WeatherApi::class.java)

    suspend fun fetchWeather(lat: Double, lng: Double): Weather = withContext(Dispatchers.IO) {
        val resp = api.currentWeather(lat, lng)
        val current = requireNotNull(resp.current) { "Open-Meteo returned no current weather" }
        val timezone = requireNotNull(resp.timezone) { "Open-Meteo returned no timezone" }
        Weather(
            temperature = current.temperature_2m.toInt(),
            weatherCode = current.weather_code,
            windSpeed = current.wind_speed_10m,
            sunrise = resp.daily?.sunrise?.firstOrNull(),
            sunset = resp.daily?.sunset?.firstOrNull(),
            timezone = timezone,
        )
    }
}
