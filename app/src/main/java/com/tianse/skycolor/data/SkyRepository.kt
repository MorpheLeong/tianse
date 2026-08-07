package com.tianse.skycolor.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * 天色 · 天空状态仓库
 *
 * 组合 定位 + 天气(含日出日落) + 太阳计算 → SkyState。
 * 主屏与 Widget 共用。
 *
 * 日出日落优先用 Open-Meteo API 返回（与天气同一次请求），失败回退 SunCalculator。
 * 当前的 sunPosition（azimuth/elevation）由 SkyState 按需计算，不在仓库里固化。
 */
class SkyRepository(private val context: Context) {

    private val locationProvider = LocationProvider(context)
    private val weatherRepo = WeatherRepository()
    private val prefs = context.getSharedPreferences("sky_cache", Context.MODE_PRIVATE)

    /**
     * 无 I/O 的即时状态。应用启动、回到前台和 Widget 更新首先走这里，绝不等待定位或网络。
     */
    fun currentCachedState(): SkyState {
        val latitude = prefs.getString("latitude", null)?.toDoubleOrNull() ?: 31.2304
        val longitude = prefs.getString("longitude", null)?.toDoubleOrNull() ?: 121.4737
        val displayLanguage = CityDisplayLocale.language()
        val cachedLanguage = prefs.getString("nameLanguage", null)
        val isShanghaiFallback =
            kotlin.math.abs(latitude - 31.2304) < 0.0001 && kotlin.math.abs(longitude - 121.4737) < 0.0001
        val cachedName = when {
            cachedLanguage == displayLanguage.name -> prefs.getString("name", null)
                ?.takeUnless { it.isBlank() }
                ?: localizedCurrentLocationLabel()
            isShanghaiFallback -> localizedShanghaiName()
            else -> localizedCurrentLocationLabel()
        }
        val location = GeoLocation(latitude, longitude, cachedName)
        val cachedZone = prefs.getString("zone", null)
            ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
        val isInChina = latitude in 18.0..54.0 && longitude in 73.0..135.0
        val zone = when {
            // 迁移旧版本曾写入的 UTC/模拟器时区；中国境内统一采用北京时间。
            isInChina -> ZoneId.of("Asia/Shanghai")
            cachedZone != null -> cachedZone
            else -> ZoneId.systemDefault()
        }
        val now = SkyClock.now(zone)
        val weather = Weather(
            temperature = prefs.getInt("temperature", 26),
            weatherCode = prefs.getInt("weatherCode", 0),
            windSpeed = prefs.getString("windSpeed", null)?.toDoubleOrNull() ?: 8.0,
        )
        return SkyState(
            location = location,
            sunTimes = SunCalculator.sunTimes(latitude, longitude, now.toLocalDate(), zone),
            weather = weather,
            now = now,
        )
    }

    suspend fun fetchSkyState(): SkyState = withContext(Dispatchers.IO) {
        // stale-while-revalidate：任何定位/网络失败都返回“当前时刻的旧数据”，
        // 永远不把上海默认值、错误时区或假天气覆盖到正在显示的正确状态。
        runCatching { fetchSkyStateInternal() }.getOrElse { error ->
            android.util.Log.w("SkyRepository", "Remote refresh failed; keeping cache", error)
            currentCachedState()
        }
    }

    /** 保存城市的首帧完全本地计算，不等待定位或网络。 */
    fun localState(city: SavedCity, fallbackWeather: Weather = currentCachedState().weather): SkyState {
        val zone = runCatching { ZoneId.of(city.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = SkyClock.now(zone)
        return SkyState(
            location = GeoLocation(city.latitude, city.longitude, city.displayName()),
            sunTimes = SunCalculator.sunTimes(city.latitude, city.longitude, now.toLocalDate(), zone),
            weather = fallbackWeather,
            now = now,
        )
    }

    /** 后台补充指定城市的天气与 Open-Meteo 时区；失败由调用方保留本地首帧。 */
    suspend fun fetchCityState(city: SavedCity): SkyState = withContext(Dispatchers.IO) {
        val weather = weatherRepo.fetchWeather(city.latitude, city.longitude)
        val zone = weather.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: runCatching { ZoneId.of(city.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = SkyClock.now(zone)
        val sunTimes = buildSunTimes(weather, now.toLocalDate(), zone)
            ?: SunCalculator.sunTimes(city.latitude, city.longitude, now.toLocalDate(), zone)
        SkyState(GeoLocation(city.latitude, city.longitude, city.displayName()), sunTimes, weather, now)
    }

    fun isCacheFresh(maxAgeMillis: Long = 30 * 60_000L): Boolean {
        val updatedAt = prefs.getLong("updatedAt", 0L)
        return updatedAt > 0L && System.currentTimeMillis() - updatedAt < maxAgeMillis
    }

    private suspend fun fetchSkyStateInternal(): SkyState {
        val cached = currentCachedState()
        val location = locationProvider.currentLocation(cached.location)
        val weather = weatherRepo.fetchWeather(location.latitude, location.longitude)

        // Open-Meteo 决定地点所属时区；SkyClock 用同一个系统 Instant 换算当地时间。
        // 即使模拟器状态栏采用 UTC，也不会把 UTC 的墙上小时误当成上海本地小时。
        val zone = weather.timezone
            ?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: cached.now.zone
        val now = SkyClock.now(zone)
        val today = LocalDate.now(zone)

        val sunTimes = buildSunTimes(weather, today, zone)
            ?: SunCalculator.sunTimes(location.latitude, location.longitude, today, zone)

        val state = SkyState(
            location = location,
            sunTimes = sunTimes,
            weather = weather,
            now = now,
        )
        cache(state, zone)
        return state
    }

    /** 给 Widget 用的轻量版本：不请求网络，只算太阳 + 用缓存定位 */
    suspend fun fetchSkyStateLite(): SkyState = withContext(Dispatchers.IO) {
        currentCachedState()
    }

    private fun cache(state: SkyState, zone: ZoneId) {
        prefs.edit()
            .putString("latitude", state.location.latitude.toString())
            .putString("longitude", state.location.longitude.toString())
            .putString("name", state.location.name)
            .putString("nameLanguage", CityDisplayLocale.language().name)
            .putString("zone", zone.id)
            .putInt("temperature", state.weather.temperature)
            .putInt("weatherCode", state.weather.weatherCode)
            .putString("windSpeed", state.weather.windSpeed.toString())
            .putLong("updatedAt", System.currentTimeMillis())
            .apply()
    }

    private fun buildSunTimes(
        weather: Weather,
        date: LocalDate,
        zone: ZoneId,
    ): SunCalculator.SunTimes? {
        val sunriseStr = weather.sunrise ?: return null
        val sunsetStr = weather.sunset ?: return null
        return try {
            val sunrise = LocalDateTime.parse(sunriseStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                .atZone(zone)
            val sunset = LocalDateTime.parse(sunsetStr, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                .atZone(zone)
            val noon = sunrise.plusSeconds((sunset.toEpochSecond() - sunrise.toEpochSecond()) / 2)
            SunCalculator.SunTimes(sunrise, sunset, noon)
        } catch (_: Exception) {
            null
        }
    }
}
