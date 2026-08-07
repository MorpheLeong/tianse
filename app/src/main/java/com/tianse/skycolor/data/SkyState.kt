package com.tianse.skycolor.data

import androidx.annotation.StringRes
import com.tianse.skycolor.R
import kotlinx.serialization.Serializable

/**
 * 天色 · 领域模型
 *
 * 当前模型的核心特点：天空状态除了「时刻」还携带「太阳实时方位/高度」，
 * 渐变方向与辉光位置都由 [sunPosition] 驱动，而非固定的「从上至下」。
 *
 * 当前实现：调色板从 4 档离散切换改为 [PaletteInterpolator] 全天连续插值，
 * 早晨（金桃暖橙）与傍晚（橙红洋红紫红）色相明显分开，正午光斑消失。
 */

/** 地理位置 */
@Serializable
data class GeoLocation(
    val latitude: Double,
    val longitude: Double,
    val name: String = "—",
)

/** 天气描述（Open-Meteo current + daily sunrise/sunset） */
@Serializable
data class Weather(
    val temperature: Int,          // 摄氏度
    val weatherCode: Int,          // WMO code
    val windSpeed: Double,         // km/h
    val sunrise: String? = null,   // ISO 8601 本地时间 (Open-Meteo timezone=auto)
    val sunset: String? = null,    // ISO 8601 本地时间
    val timezone: String? = null,  // Open-Meteo 报告的真实时区（如 "Asia/Shanghai"）
) {
    @get:StringRes
    val descriptionRes: Int
        get() = when (weatherCode) {
            0 -> R.string.weather_clear
            1, 2 -> R.string.weather_partly_cloudy
            3 -> R.string.weather_overcast
            45, 48 -> R.string.weather_fog
            51, 53, 55 -> R.string.weather_drizzle
            56, 57 -> R.string.weather_freezing_drizzle
            61, 63, 65 -> R.string.weather_rain
            66, 67 -> R.string.weather_freezing_rain
            71, 73, 75 -> R.string.weather_snow
            77 -> R.string.weather_snow_grains
            80, 81, 82 -> R.string.weather_showers
            85, 86 -> R.string.weather_snow_showers
            95 -> R.string.weather_thunderstorm
            96, 99 -> R.string.weather_thunderstorm_hail
            else -> R.string.weather_unknown
        }

    @get:StringRes
    val windDescriptionRes: Int
        get() = when {
            windSpeed < 5 -> R.string.wind_calm
            windSpeed < 12 -> R.string.wind_light_air
            windSpeed < 20 -> R.string.wind_light_breeze
            windSpeed < 29 -> R.string.wind_moderate_breeze
            else -> R.string.wind_strong
        }
}

/**
 * 完整的天空状态 —— 驱动 UI 渲染的全部输入。
 */
data class SkyState(
    val location: GeoLocation,
    val sunTimes: SunCalculator.SunTimes,
    val weather: Weather,
    val now: java.time.ZonedDateTime,
) {
    /**
     * 弧线进度 t (0=日出, 0.5=正午, 1=日落)，用于显示判断。
     * coerceIn(0,1)，日生前为 0、日落后为 1。
     */
    val arcProgress: Float
        get() = sunTimes.arcProgress(now)

    /**
     * **连续时间参数**（全天连贯插值用，不限范围）。
     * - now < sunrise → 负值（黎明）
     * - sunrise ≤ now ≤ sunset → 0..1
     * - now > sunset → 大于 1（黄昏→夜晚）
     *
     * 用实际时间偏移除以白天时长，保证全天平滑过渡，无硬跳变。
     */
    val continuousT: Float
        get() {
            val total = sunTimes.sunset.toEpochSecond() - sunTimes.sunrise.toEpochSecond()
            if (total <= 0) return 0.5f
            val passed = now.toEpochSecond() - sunTimes.sunrise.toEpochSecond()
            return (passed.toFloat() / total.toFloat())
        }

    /** 是否白天（太阳在地平线以上） */
    val isDay: Boolean
        get() = sunTimes.isDay(now)

    /** 太阳实时位置（方向性渲染的核心输入） */
    val sunPosition: SunCalculator.SunPosition
        get() = SunCalculator.sunPosition(location.latitude, location.longitude, now)

    /**
     * 当前选用的调色板（全天连续插值）。
     * 早晨金桃暖橙、正午蓝白米（无光斑）、傍晚橙红洋红紫红，色相随时间连贯变化。
     */
    val palette: SkyPaletteProxy
        get() {
            val p = PaletteInterpolator.forSky(now, sunTimes, sunPosition.elevation)
            return SkyPaletteProxy(p.sun, p.halo, p.sky, p.glow, p.glowStrength)
        }
}

/**
 * 调色板代理（连续插值版）。
 *
 * 字段为 4 段方位色 + 辉光强度：
 * - [sun]  渐变起点：太阳投影点附近（暖/亮）
 * - [halo] 渐变中段：晕染过渡色
 * - [sky]  渐变终点：远离太阳方向（冷/深）
 * - [glow] 辉光色：跟随太阳投影点的 radialGradient
 * - [glowStrength] 辉光层透明度系数（正午≈0.03 消除光斑，日出日落≈0.88 最强）
 *
 * 与 ui.theme.SkyPalette.Sky 数值保持同步。
 */
data class SkyPaletteProxy(
    val sun: Int,
    val halo: Int,
    val sky: Int,
    val glow: Int,
    val glowStrength: Float,
) {
    /** Home 与 Widget 共用的单一文字色判断。亮天空统一用深色字，暗天空统一用白字。 */
    val useDarkInk: Boolean
        get() {
            fun luminance(argb: Int): Double {
                fun channel(shift: Int): Double {
                    val value = ((argb shr shift) and 0xff) / 255.0
                    return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
                }
                return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
            }
            val field = luminance(sun) * 0.28 + luminance(halo) * 0.34 + luminance(sky) * 0.38
            return field >= 0.42
        }

    /**
     * 从当前渐变的中间色生成文字色：太阳侧与远空侧各占一半，再融入少量 halo。
     * 亮天空把该中间色适当压深；暗天空则提亮。色相始终来自当前天色，只有明度为可读性校正。
     */
    val readableInk: Int
        get() {
            val mainMid = blendArgb(sun, sky, 0.50f, alpha = 0xFF)
            val gradientMid = blendArgb(mainMid, halo, 0.28f, alpha = 0xFF)
            val target = if (useDarkInk) 0xFF080A10.toInt() else 0xFFFFFCF7.toInt()
            return blendArgb(
                gradientMid,
                target,
                amount = if (useDarkInk) 0.58f else 0.66f,
                alpha = if (useDarkInk) 0xDE else 0xEC,
            )
        }

    companion object {
        /** 全天连续插值（主入口） */
        fun forContinuousT(t: Float): SkyPaletteProxy {
            val p = PaletteInterpolator.interpolate(t)
            return SkyPaletteProxy(p.sun, p.halo, p.sky, p.glow, p.glowStrength)
        }

        // ---- 兼容旧接口（Theme.kt 引用代表性快照） ----
        val Sunrise = forContinuousT(0.06f)
        val Noon = forContinuousT(0.50f)
        val Dusk = forContinuousT(0.94f)
        val Night = forContinuousT(1.25f)

        /** 旧接口兼容（已不用于实际渲染，仅保留以防外部引用） */
        fun forProgress(t: Float, isDay: Boolean): SkyPaletteProxy = when {
            !isDay -> Night
            t < 0.20f -> Sunrise
            t > 0.80f -> Dusk
            else -> Noon
        }
    }
}

private fun blendArgb(from: Int, to: Int, amount: Float, alpha: Int): Int {
    fun component(shift: Int): Int {
        val start = (from shr shift) and 0xff
        val end = (to shr shift) and 0xff
        return (start + (end - start) * amount).toInt().coerceIn(0, 255)
    }
    return ((alpha and 0xff) shl 24) or
        (component(16) shl 16) or
        (component(8) shl 8) or
        component(0)
}
