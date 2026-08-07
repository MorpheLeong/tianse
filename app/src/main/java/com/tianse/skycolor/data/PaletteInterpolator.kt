package com.tianse.skycolor.data

import java.time.ZonedDateTime

/**
 * 基于太阳事件的非线性艺术天空模型。
 *
 * 色彩变化不再平均铺满整个白天：晨色集中在日出前后，日间保持稳定青蓝平台，
 * 晚色只在落日前约 90 分钟启动。太阳高度只用于日间亮度和青绿反光的细微变化。
 */
object PaletteInterpolator {

    data class InterpolatedPalette(
        val sun: Int,
        val halo: Int,
        val sky: Int,
        val glow: Int,
        val glowStrength: Float,
    )

    private data class Frame(
        val minute: Float,
        val palette: InterpolatedPalette,
    )

    private fun p(sun: Long, halo: Long, sky: Long, glow: Long, strength: Float) =
        InterpolatedPalette(sun.toInt(), halo.toInt(), sky.toInt(), glow.toInt(), strength)

    private val night = p(0xFF111936, 0xFF0C1230, 0xFF050A20, 0xFF35446D, 0.06f)

    // 日出：冷雾紫蓝 → 樱粉散射 → 香槟金 → 雾青。明亮、轻盈、有希望。
    private val dawn = listOf(
        Frame(-90f, night),
        Frame(-55f, p(0xFF394A78, 0xFF665F96, 0xFF172A59, 0xFF8EA0CA, 0.22f)),
        Frame(-25f, p(0xFFB894B9, 0xFF8D78B6, 0xFF35598D, 0xFFD7B9DC, 0.48f)),
        Frame(0f, p(0xFFFFDFA3, 0xFFE8A7C5, 0xFF6676B8, 0xFFFFF0C9, 0.88f)),
        Frame(30f, p(0xFFFFF1C7, 0xFFD8BCE1, 0xFF76B7D5, 0xFFF3E7FF, 0.68f)),
        Frame(75f, p(0xFFF7F5D8, 0xFFC9E3E5, 0xFF4A9AC8, 0xFFE5F6FF, 0.28f)),
        Frame(120f, dayLow()),
    )

    // 日落：仍然保留反方向蓝天，太阳侧由琥珀进入珊瑚、石榴红与深靛余晖。
    // minute=0 表示落日前 90 分钟，minute=90 表示日落。
    private val dusk = listOf(
        Frame(0f, p(0xFFFFE6A1, 0xFF91BED5, 0xFF337DB8, 0xFFFFD47A, 0.18f)),
        Frame(30f, p(0xFFFFC56E, 0xFFD99A91, 0xFF4E719F, 0xFFFFB35F, 0.45f)),
        Frame(60f, p(0xFFFF8D5A, 0xFFC75F77, 0xFF3A487C, 0xFFFF754D, 0.76f)),
        Frame(90f, p(0xFFFFC86B, 0xFFD94868, 0xFF30285F, 0xFFFF844C, 0.94f)),
        Frame(120f, p(0xFFE75A78, 0xFF814575, 0xFF171C45, 0xFFD75072, 0.68f)),
        Frame(165f, night),
    )

    fun forSky(
        now: ZonedDateTime,
        sunTimes: SunCalculator.SunTimes,
        elevation: Double,
    ): InterpolatedPalette {
        val fromSunrise = (now.toEpochSecond() - sunTimes.sunrise.toEpochSecond()) / 60f
        val toSunset = (sunTimes.sunset.toEpochSecond() - now.toEpochSecond()) / 60f

        return when {
            // 晨色在日出后两小时内完成；8—9 点通常已经进入青蓝白天。
            fromSunrise < 120f -> sample(dawn, fromSunrise)
            // 仅在落日前 90 分钟开始夕色，避免 13—16 点过早泛橘。
            toSunset <= 90f -> sample(dusk, 90f - toSunset)
            else -> day(elevation)
        }
    }

    /** 日间是宽阔的稳定平台，只按太阳高度轻微变化，不按上午/下午线性变色。 */
    private fun day(elevation: Double): InterpolatedPalette {
        val height = smoothstep(18f, 65f, elevation.toFloat())
        return mix(dayLow(), dayHigh(), height)
    }

    private fun dayLow() = p(
        0xFFFFF0C2, // 低角度仍有一点金色，但主体已经是蓝天
        0xFF91C9DD,
        0xFF2E75B3,
        0xFFAED77E, // 树叶反射意象：克制的嫩绿
        0.14f,
    )

    private fun dayHigh() = p(
        0xFFF8FCFF, // 强烈日光的近白核心
        0xFFA5DFE2, // 青蓝空气感
        0xFF2D82C4, // 稳定烈日蓝
        0xFFC9EA7D, // 10—14 点叶片层次的黄绿色反光
        0.10f,
    )

    private fun sample(frames: List<Frame>, minute: Float): InterpolatedPalette {
        if (minute <= frames.first().minute) return frames.first().palette
        if (minute >= frames.last().minute) return frames.last().palette
        val index = frames.indexOfLast { it.minute <= minute }.coerceAtMost(frames.lastIndex - 1)
        val a = frames[index]
        val b = frames[index + 1]
        val linear = (minute - a.minute) / (b.minute - a.minute)
        return mix(a.palette, b.palette, ease(linear))
    }

    /** 兼容主题快照旧接口；实际 App/Widget 使用 [forSky]。 */
    fun interpolate(t: Float): InterpolatedPalette = when {
        t < 0f -> sample(dawn, -90f + (t + 0.12f).coerceIn(0f, 0.12f) / 0.12f * 90f)
        t < 0.25f -> sample(dawn, t / 0.25f * 120f)
        t < 0.80f -> dayHigh()
        else -> sample(dusk, (t - 0.80f) / 0.45f * 165f)
    }

    private fun mix(a: InterpolatedPalette, b: InterpolatedPalette, t: Float) =
        InterpolatedPalette(
            sun = lerpColor(a.sun, b.sun, t),
            halo = lerpColor(a.halo, b.halo, t),
            sky = lerpColor(a.sky, b.sky, t),
            glow = lerpColor(a.glow, b.glow, t),
            glowStrength = a.glowStrength + (b.glowStrength - a.glowStrength) * t,
        )

    /** smoothstep：每个变化窗口两端速度归零，避免机械的匀速过渡。 */
    private fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun smoothstep(from: Float, to: Float, value: Float): Float =
        ease((value - from) / (to - from))

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * t).toInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * t).toInt().coerceIn(0, 255)
        val blue = (ab + (bb - ab) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or blue
    }
}
