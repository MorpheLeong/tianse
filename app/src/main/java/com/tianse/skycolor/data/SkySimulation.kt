package com.tianse.skycolor.data

import android.content.Context
import com.tianse.skycolor.BuildConfig
import java.time.LocalDate
import java.time.ZoneId

data class SimulationSettings(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
    val date: LocalDate,
    val minuteOfDay: Int,
)

data class SimulationPlace(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
)

val SimulationPlaces = listOf(
    SimulationPlace("上海", 31.2304, 121.4737, "Asia/Shanghai"),
    SimulationPlace("北京", 39.9042, 116.4074, "Asia/Shanghai"),
    SimulationPlace("广州", 23.1291, 113.2644, "Asia/Shanghai"),
    SimulationPlace("成都", 30.5728, 104.0668, "Asia/Shanghai"),
    SimulationPlace("拉萨", 29.6520, 91.1721, "Asia/Shanghai"),
    SimulationPlace("伦敦", 51.5074, -0.1278, "Europe/London"),
    SimulationPlace("纽约", 40.7128, -74.0060, "America/New_York"),
    SimulationPlace("悉尼", -33.8688, 151.2093, "Australia/Sydney"),
)

/** Debug Widget 使用的持久化模拟快照。实验室实时拖动只保存在 ViewModel 内存中。 */
class SkySimulationStore(context: Context) {
    private val prefs = context.getSharedPreferences("sky_simulation", Context.MODE_PRIVATE)

    fun save(settings: SimulationSettings) {
        if (!BuildConfig.DEBUG) return
        prefs.edit()
            .putBoolean("enabled", true)
            .putString("name", settings.name)
            .putString("latitude", settings.latitude.toString())
            .putString("longitude", settings.longitude.toString())
            .putString("zoneId", settings.zoneId)
            .putString("date", settings.date.toString())
            .putInt("minuteOfDay", settings.minuteOfDay.coerceIn(0, 1439))
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    fun load(): SimulationSettings? {
        if (!BuildConfig.DEBUG || !prefs.getBoolean("enabled", false)) return null
        return runCatching {
            SimulationSettings(
                name = prefs.getString("name", "上海") ?: "上海",
                latitude = prefs.getString("latitude", null)!!.toDouble(),
                longitude = prefs.getString("longitude", null)!!.toDouble(),
                zoneId = prefs.getString("zoneId", "Asia/Shanghai") ?: "Asia/Shanghai",
                date = LocalDate.parse(prefs.getString("date", null)),
                minuteOfDay = prefs.getInt("minuteOfDay", 720),
            )
        }.getOrNull()
    }

    fun state(settings: SimulationSettings, base: SkyState): SkyState {
        val zone = runCatching { ZoneId.of(settings.zoneId) }.getOrDefault(ZoneId.systemDefault())
        val now = settings.date.atStartOfDay(zone).plusMinutes(settings.minuteOfDay.toLong())
        val location = GeoLocation(settings.latitude, settings.longitude, settings.name)
        return SkyState(
            location = location,
            sunTimes = SunCalculator.sunTimes(settings.latitude, settings.longitude, settings.date, zone),
            weather = base.weather,
            now = now,
        )
    }
}
