package com.tianse.skycolor.widget

import android.content.Context
import com.tianse.skycolor.data.GeoLocation
import com.tianse.skycolor.data.CityStore
import com.tianse.skycolor.data.localizedShanghaiName
import com.tianse.skycolor.data.SkyRepository
import com.tianse.skycolor.data.SkyClock
import com.tianse.skycolor.data.SkyState
import com.tianse.skycolor.data.SunCalculator
import com.tianse.skycolor.data.Weather
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Widget 共享：加载天空状态。
 * 在 provideGlance 的 suspend 上下文里调用。
 *
 * 走完整 fetchSkyState（含 Open-Meteo API 取日出日落），保证 sunrise/sunset 准确。
 * 当前的 sunPosition（azimuth/elevation）由 SkyState 按需计算，驱动方向性渐变。
 *
 * 任何异常都捕获并返回兜底状态，避免 Glance 降级成 "Can't show content"。
 */
object WidgetData {

    fun loadState(context: Context, appWidgetId: Int): SkyState {
        return try {
            val repository = SkyRepository(context)
            val cities = CityStore(context).load()
            val city = WidgetCityStore(context).city(appWidgetId, cities)
            android.util.Log.i(
                "WidgetData",
                "widget=$appWidgetId city=${city.id}/${city.displayName()} current=${city.isCurrent}",
            )
            val realState = if (city.isCurrent) {
                repository.currentCachedState()
            } else {
                repository.localState(city)
            }
            // A widget instance always renders its own configured city. Debug previews must not
            // globally override that binding.
            WidgetTransitionController.stateForCurrentFrame(context, realState)
        } catch (e: Exception) {
            android.util.Log.e("WidgetData", "loadState failed, using fallback", e)
            fallbackState(context)
        }
    }

    /** 兜底状态：上海默认位置 + 当前系统时间 + 默认天气。 */
    private fun fallbackState(context: Context): SkyState {
        val location = GeoLocation(31.2304, 121.4737, localizedShanghaiName())
        val zone = ZoneId.systemDefault()
        val now = SkyClock.now(zone)
        val today = LocalDate.now(zone)
        val sunTimes = SunCalculator.sunTimes(location.latitude, location.longitude, today, zone)
        return SkyState(
            location = location,
            sunTimes = sunTimes,
            weather = Weather(26, 0, 8.0),
            now = now,
        )
    }
}
