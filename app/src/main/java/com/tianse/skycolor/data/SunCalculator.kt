package com.tianse.skycolor.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * 天色 · 太阳位置计算
 *
 * 基于 NOAA Solar Position Algorithm 实现。给定经纬度与时区，计算：
 * - 日出 / 日落 / 太阳正午 时刻（用于显示）
 * - 太阳弧线进度 t (0=日出, 0.5=正午, 1=日落)（用于时段切换）
 * - **实时太阳方位角 azimuth**（0=北, 90=东, 180=南, 270=西，顺时针）
 * - **实时太阳高度角 elevation**（-90..90，正值为地平线以上）
 *
 * azimuth/elevation 驱动 当前的「方向性天色」渲染：渐变方向与辉光位置都跟随太阳实时位置。
 *
 * 精度足以驱动可视化（±2 分钟以内），不做天文级精确，不含大气折射修正。
 */
object SunCalculator {

    data class SunTimes(
        val sunrise: ZonedDateTime,
        val sunset: ZonedDateTime,
        val solarNoon: ZonedDateTime,
    ) {
        /** 太阳是否在地平线以上 */
        fun isDay(now: ZonedDateTime): Boolean = now in sunrise..sunset

        /**
         * 弧线进度参数 t（时段切换用）。
         * - 日出前 → 0
         * - 日出→正午→日落 → 0..1
         * - 日落后 → 1
         */
        fun arcProgress(now: ZonedDateTime): Float {
            val total = sunset.toEpochSecond() - sunrise.toEpochSecond()
            if (total <= 0) return 0.5f
            val passed = now.toEpochSecond() - sunrise.toEpochSecond()
            return (passed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
    }

    /**
     * 实时太阳位置（核心）。
     *
     * - [azimuth] 方位角（度）：0=北, 90=东, 180=南, 270=西，顺时针测量。
     *   北半球中纬度地区，白天太阳方位始终在 90°(东)..270°(西) 之间经过 180°(南)。
     * - [elevation] 高度角（度）：-90..90，正值表示太阳在地平线以上。
     *   日出/日落时 ≈ 0°，正午时最高（北回归线以北夏至可达 70°+）。
     */
    data class SunPosition(
        val azimuth: Double,
        val elevation: Double,
    ) {
        /** 太阳是否在地平线以上（含接近地平线的微光时段） */
        val isAboveHorizon: Boolean get() = elevation > -0.833
    }

    /**
     * 计算给定日期的日出日落时间（用于显示）。
     */
    fun sunTimes(latitude: Double, longitude: Double, date: LocalDate, zone: ZoneId): SunTimes {
        val rad = PI / 180.0
        val latRad = latitude * rad

        val jd = julianDay(date)

        // 二次逼近提升精度
        var solarNoonUTC = 720 - 4.0 * longitude - equationOfTime(jCentury(jd))
        val jd2 = jd + (solarNoonUTC / 1440.0 - 0.5)
        val t = jCentury(jd2)
        solarNoonUTC = 720 - 4.0 * longitude - equationOfTime(t)
        val ha = hourAngleSunrise(latRad, t)
        val sunriseUTC = solarNoonUTC - ha * 4.0
        val sunsetUTC = solarNoonUTC + ha * 4.0

        val noonLocal = minutesToLocalDateTime(solarNoonUTC, date, zone)
        val sunriseLocal = minutesToLocalDateTime(sunriseUTC, date, zone)
        val sunsetLocal = minutesToLocalDateTime(sunsetUTC, date, zone)

        return SunTimes(sunriseLocal, sunsetLocal, noonLocal)
    }

    /**
     * 计算给定时刻的太阳实时方位角和高度角（方向性渲染的输入）。
     *
     * @param latitude  纬度 (度)
     * @param longitude 经度 (度，东正西负)
     * @param now       时刻（带时区）
     */
    fun sunPosition(latitude: Double, longitude: Double, now: ZonedDateTime): SunPosition {
        val rad = PI / 180.0
        val latRad = latitude * rad

        // 含时刻的儒略日（实时位置必须用精确时刻，不能用日历日）
        val jd = julianDay(now.toLocalDate()) + fractionOfDayUTC(now)
        val t = jCentury(jd)

        // 太阳视黄经、视赤纬
        val sunAppLong = geomMeanLongSun(t) +
            sunEquationOfCenter(t, geomMeanAnomalySun(t)) - 0.00569
        val obliqCorr = meanObliquityOfEcliptic(t) +
            0.00256 * cos((125.04 - 1934.136 * t) * rad)
        val decl = sunDeclination(sunAppLong, obliqCorr)
        val declRad = decl * rad
        val eqTime = equationOfTime(t)

        // 时角（度, -180..180, 正午=0, 上午<0, 下午>0）
        val minutesUTC = (now.hour * 60.0 + now.minute + now.second / 60.0) -
            zoneOffsetHours(now) * 60.0
        val tst = (minutesUTC + eqTime + 4.0 * longitude) % 1440.0
        val tstNorm = if (tst < 0) tst + 1440 else tst
        val ha = if (tstNorm / 4.0 < 0) tstNorm / 4.0 + 180 else tstNorm / 4.0 - 180
        val haRad = ha * rad

        // 高度角
        val sinElev = sin(latRad) * sin(declRad) + cos(latRad) * cos(declRad) * cos(haRad)
        val elevation = asin(sinElev.coerceIn(-1.0, 1.0)) / rad

        // 方位角（NOAA 约定：0=北，顺时针）
        val elevRad = elevation * rad
        val cosLat = cos(latRad)
        val denom = cosLat * cos(elevRad)
        val azimuth = if (abs(denom) > 1e-9) {
            val cosAz = ((sin(declRad) - sin(latRad) * sin(elevRad)) / denom)
                .coerceIn(-1.0, 1.0)
            val az = acos(cosAz) / rad
            if (ha > 0) 360.0 - az else az
        } else {
            180.0
        }

        return SunPosition(azimuth, elevation)
    }

    // ---- 内部计算 ----

    private fun julianDay(date: LocalDate): Double {
        val y = if (date.monthValue <= 2) date.year - 1 else date.year
        val m = if (date.monthValue <= 2) date.monthValue + 12 else date.monthValue
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    /** 当天 UTC 时刻占全天的小数比（0..1），用于把日历儒略日补成精确时刻儒略日。 */
    private fun fractionOfDayUTC(zdt: ZonedDateTime): Double =
        ((zdt.hour + zdt.minute / 60.0 + zdt.second / 3600.0) - zoneOffsetHours(zdt)) / 24.0

    private fun zoneOffsetHours(zdt: ZonedDateTime): Double =
        zdt.offset.totalSeconds.toDouble() / 3600.0

    private fun jCentury(jd: Double): Double = (jd - 2451545.0) / 36525.0

    private fun geomMeanLongSun(t: Double): Double {
        var l = (280.46646 + t * (36000.76983 + 0.0003032 * t)) % 360.0
        if (l < 0) l += 360.0
        return l
    }

    private fun geomMeanAnomalySun(t: Double): Double =
        357.52911 + t * (35999.05029 - 0.0001537 * t)

    private fun eccentEarthOrbit(t: Double): Double =
        0.016708634 - t * (0.000042037 + 0.0000001267 * t)

    private fun sunEquationOfCenter(t: Double, m: Double): Double {
        val rad = PI / 180.0
        val mr = m * rad
        return sin(mr) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
               sin(2 * mr) * (0.019993 - 0.000101 * t) +
               sin(3 * mr) * 0.000289
    }

    private fun meanObliquityOfEcliptic(t: Double): Double {
        val seconds = 21.448 - t * (46.8150 + t * (0.00059 - t * 0.001813))
        return 23.0 + (26.0 + seconds / 60.0) / 60.0
    }

    private fun sunDeclination(sunAppLong: Double, obliqCorr: Double): Double {
        val rad = PI / 180.0
        // asin 的输入必须是无量纲的 sin(ε)·sin(λ)，结果再从弧度转换为角度。
        // 旧实现错误地在 asin 之前除以 sin(1°)，使输入远超 [-1, 1] 并产生 NaN，
        // 继而令本地日出日落变成 00:00、太阳投影永远走回退方向。
        val sinDeclination = sin(obliqCorr * rad) * sin(sunAppLong * rad)
        return asin(sinDeclination.coerceIn(-1.0, 1.0)) / rad
    }

    private fun equationOfTime(t: Double): Double {
        val rad = PI / 180.0
        val eps = meanObliquityOfEcliptic(t) + 0.00256 * cos((125.04 - 1934.136 * t) * rad)
        val l0 = geomMeanLongSun(t) * rad
        val e = eccentEarthOrbit(t)
        val m = geomMeanAnomalySun(t) * rad
        val y = tan(eps * rad / 2.0).let { it * it }
        return (y * sin(2 * l0) - 2 * e * sin(m) + 4 * e * y * sin(m) * cos(2 * l0)
                - 0.5 * y * y * sin(4 * l0) - 1.25 * e * e * sin(2 * m)) / rad * 4.0
    }

    /** 返回日出/日落时角的绝对值（度，正值）。 */
    private fun hourAngleSunrise(latRad: Double, t: Double): Double {
        val rad = PI / 180.0
        val sunAppLong = geomMeanLongSun(t) + sunEquationOfCenter(t, geomMeanAnomalySun(t)) - 0.00569
        val obliqCorr = meanObliquityOfEcliptic(t) + 0.00256 * cos((125.04 - 1934.136 * t) * rad)
        val sunDecl = sunDeclination(sunAppLong, obliqCorr)
        val sunDeclRad = sunDecl * rad
        val cosH = (cos(90.833 * rad) / (cos(latRad) * cos(sunDeclRad)) - tan(latRad) * tan(sunDeclRad))
            .coerceIn(-1.0, 1.0)
        return acos(cosH) / rad
    }

    private fun minutesToLocalDateTime(minutesUTC: Double, date: LocalDate, zone: ZoneId): ZonedDateTime {
        val offsetMinutes = zone.rules.getOffset(date.atStartOfDay(zone).toInstant()).totalSeconds / 60
        val minutesLocal = minutesUTC + offsetMinutes
        val daysOffset = (minutesLocal.toLong() / 1440)
        val dayRem = ((minutesLocal % 1440.0) + 1440.0) % 1440.0
        val hour = (dayRem / 60.0).toInt()
        val minute = (dayRem % 60.0).toInt()
        val second = ((dayRem * 60.0) % 60.0).toInt()
        return date.plusDays(daysOffset).atTime(hour, minute, second).atZone(zone)
    }
}
