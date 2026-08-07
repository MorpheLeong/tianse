package com.tianse.skycolor.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 天色 · 太阳屏幕投影
 *
 * 把太阳的实时方位角 / 高度角映射到屏幕坐标。
 * **主屏 Compose 与插件 Bitmap 共用此函数**，保证「插件跟 home 保持一样的逻辑和显示」。
 *
 * ## 观察方向约定（用户确认：面朝北方观察）
 * - 东 = 屏幕左，西 = 屏幕右，南 = 屏幕后（背向观察者），北 = 屏幕前（观察者所在）
 * - 太阳水平位置由方位角决定：东(90°)→左(0)，南(180°)→中(0.5)，西(270°)→右(1)
 * - 太阳垂直位置由高度角决定：地平线(0°)→底(1)，天顶(90°)→顶(0)
 *
 * ## 与草图对照
 * - 早晨太阳在东(左)低空 → 暖色在左下，对角向右上扩散 → IMG_0406「深紫右上→桔红左下」
 * - 正午太阳在天顶(中上) → 渐变近似纵向 → IMG_0407「青蓝顶→清白底」
 * - 傍晚太阳在西(右)低空 → 暖色在右下，对角向左上扩散 → IMG_0408「紫红左上→桔红右下」
 *
 * ## 渐变方向
 * 主渐变 start = 太阳投影点（暖 sun 色），end = 关于屏幕中心对称的反方向点（冷 sky 色）。
 * 这正是「对角延伸」：太阳在左下 → end 在右上；太阳在天顶中央 → end 在底部中央（纵向）。
 */
object SkyProjection {

    /** One semantic layer model shared by the Home canvas and widget bitmap backends. */
    const val SUN_STOP = 0f
    const val HALO_STOP = 0.26f
    const val AIR_WARM_STOP = 0.40f
    const val AIR_COOL_STOP = 0.56f
    const val SKY_STOP = 0.72f
    const val FAR_SKY_STOP = 1f

    private const val REFERENCE_COMPACT_DP = 140f
    private const val COMPACT_COVERAGE = 0.92f
    private const val MIN_EXPANDED_COVERAGE = 0.62f
    private const val SUN_ANCHOR_IN_DOMAIN = 0.10f

    /** 太阳在屏幕上的归一化投影点（0..1, 0..1）：x=左0右1, y=顶0底1 */
    data class Normalized(val x: Float, val y: Float)

    /**
     * 渐变与辉光的像素几何。
     *
     * @property startX startY 主渐变起点（太阳投影点，暖 sun 色）
     * @property endX   endY   主渐变终点（对角反方向点，冷 sky 色）
     * @property glowX  glowY  辉光中心（= 太阳投影点）
     * @property glowRadius 辉光半径（随太阳高度变化：低角度辉光大，高角度辉光小）
     */
    data class Geometry(
        val startX: Float, val startY: Float,
        val endX: Float, val endY: Float,
        val glowX: Float, val glowY: Float,
        val glowRadius: Float,
        /** Fraction of the visible axis occupied by the complete four-stop color domain. */
        val colorDomainCoverage: Float,
    )

    /**
     * 把太阳方位角 / 高度角映射到归一化屏幕坐标。
     *
     * @param azimuth   方位角(度) 0=北 90=东 180=南 270=西
     * @param elevation 高度角(度) -90..90
     */
    fun normalize(azimuth: Double, elevation: Double): Normalized {
        // 定位、时区或天文计算出现异常时，不允许 NaN/Infinity 进入 Android Shader。
        // LinearGradient 对非有限坐标会直接抛 IllegalArgumentException。
        val safeAzimuth = azimuth.takeIf { it.isFinite() } ?: 180.0
        val safeElevation = elevation.takeIf { it.isFinite() } ?: 45.0

        // 水平采用天空球面的东西方向分量，而不是直接线性映射方位角。
        // 接近天顶时方位角数值会快速跨过正南，但真实角位移很小；cos(elevation)
        // 会自然压低这段横向运动，让夏季高太阳在画面中轴附近停留更久。
        // 地平线正东(90°)→左0，正西(270°)→右1，正南(180°)始终位于中轴0.5。
        val azimuthRad = safeAzimuth * PI / 180.0
        val elevationRad = safeElevation.coerceIn(-30.0, 90.0) * PI / 180.0
        val eastComponent = cos(elevationRad) * sin(azimuthRad)
        val x = (0.5 - 0.5 * eastComponent).toFloat().coerceIn(0f, 1f)

        // 垂直：地平线(0°)→0.925(近底)，天顶(90°)→0.075(近顶)，地平线下 clamp→0.95
        // 用 0.85 系数 + 0.075 偏移留呼吸；elevation 下界 -30° 容纳暮光时段
        val elevClamped = safeElevation.coerceIn(-30.0, 90.0)
        val y = (1f - (elevClamped.toFloat() / 90f) * 0.85f - 0.075f).coerceIn(0.05f, 0.95f)

        return Normalized(x, y)
    }

    /**
     * 计算渲染几何（渐变起止 + 辉光中心/半径）。
     *
     * @param azimuth   方位角(度)
     * @param elevation 高度角(度)
     * @param width     画布宽(px)
     * @param height    画布高(px)
     */
    fun geometry(
        azimuth: Double,
        elevation: Double,
        width: Float,
        height: Float,
        logicalWidthDp: Float = width,
        logicalHeightDp: Float = height,
    ): Geometry {
        require(width > 0f && height > 0f) { "Invalid canvas size: $width x $height" }
        val n = normalize(azimuth, elevation)
        val sx = n.x * width
        val sy = n.y * height

        // 主渐变方向：沿「反太阳方向」延伸到底。
        // 方向向量 = 从屏幕中心指向太阳的反方向 (-(x-0.5), -(y-0.5))，与原 (1-x,1-y) 方向一致，
        // 但把 end 延伸到画布对角线之外，保证 end 永远远离 start。
        // 否则当太阳投影点恰在屏幕中心（正南方位、高度角≈45°）时 start==end，
        // LinearGradient 会抛 IllegalArgumentException 导致 app 与插件双双崩溃。
        val cx = n.x - 0.5f
        val cy = n.y - 0.5f
        val len = kotlin.math.sqrt(cx * cx + cy * cy)
        val dirX: Float
        val dirY: Float
        if (len < 0.08f) {
            // 太阳接近天顶中心时为奇异点，退化用垂直向上方向（冷色在天顶侧）
            dirX = 0f
            dirY = -1f
        } else {
            dirX = -cx / len
            dirY = -cy / len
        }
        // Project all four viewport corners onto the solar axis. The compact viewport fits the
        // complete color domain inside those limits, so even the smallest widget contains sun,
        // halo, sky and far-sky layers. As the viewport grows, coverage decreases sub-linearly:
        // layer thickness grows, but slower than the canvas, revealing additional outer sky
        // instead of merely stretching the compact composition.
        var visibleMin = Float.NEGATIVE_INFINITY
        var visibleMax = Float.POSITIVE_INFINITY
        fun constrainToAxis(minCoordinate: Float, maxCoordinate: Float, origin: Float, direction: Float) {
            if (kotlin.math.abs(direction) < 0.0001f) return
            val first = (minCoordinate - origin) / direction
            val second = (maxCoordinate - origin) / direction
            visibleMin = maxOf(visibleMin, minOf(first, second))
            visibleMax = minOf(visibleMax, maxOf(first, second))
        }
        constrainToAxis(0f, width, sx, dirX)
        constrainToAxis(0f, height, sy, dirY)
        if (!visibleMin.isFinite() || !visibleMax.isFinite() || visibleMax <= visibleMin) {
            visibleMin = 0f
            visibleMax = maxOf(width, height)
        }
        val visibleSpan = (visibleMax - visibleMin).coerceAtLeast(1f)

        val safeLogicalWidth = logicalWidthDp.takeIf { it.isFinite() && it > 0f } ?: width
        val safeLogicalHeight = logicalHeightDp.takeIf { it.isFinite() && it > 0f } ?: height
        val areaScale = kotlin.math.sqrt(
            (safeLogicalWidth * safeLogicalHeight) /
                (REFERENCE_COMPACT_DP * REFERENCE_COMPACT_DP)
        ).coerceAtLeast(1f)
        val coverage = (COMPACT_COVERAGE /
            Math.pow(areaScale.toDouble(), 0.20).toFloat())
            .coerceIn(MIN_EXPANDED_COVERAGE, COMPACT_COVERAGE)
        val domainSpan = visibleSpan * coverage
        val edgeBreathingRoom = visibleSpan * 0.025f
        val minStart = visibleMin + edgeBreathingRoom
        val maxStart = visibleMax - edgeBreathingRoom - domainSpan
        val preferredStart = -domainSpan * SUN_ANCHOR_IN_DOMAIN
        val startAlongAxis = if (maxStart >= minStart) {
            preferredStart.coerceIn(minStart, maxStart)
        } else {
            visibleMin
        }
        val endAlongAxis = startAlongAxis + domainSpan

        var startX = sx + dirX * startAlongAxis
        var startY = sy + dirY * startAlongAxis
        var ex = sx + dirX * endAlongAxis
        var ey = sy + dirY * endAlongAxis

        // Android 的 LinearGradient 要求两个端点不能相同。这里作为最终保险，
        // 即使画布极小或浮点舍入令端点重合，也提供一个确定的纵向渐变。
        val dx = ex - startX
        val dy = ey - startY
        if (!ex.isFinite() || !ey.isFinite() || dx * dx + dy * dy < 1f) {
            startX = sx
            startY = sy
            ex = sx
            ey = sy + maxOf(height, 1f)
        }

        // 辉光半径：太阳越低（接近地平线）辉光越大（暖光铺开），太阳越高辉光越小（集中）
        // 地平线(elev≈0)→0.75 * 较短边；天顶(elev≈90)→0.35 * 较短边
        val safeElevation = elevation.takeIf { it.isFinite() } ?: 45.0
        val elevFactor = (1f - (safeElevation.coerceIn(-10.0, 90.0).toFloat() / 90f)).coerceIn(0f, 1f)
        val logicalShort = minOf(safeLogicalWidth, safeLogicalHeight)
        val shortScale = (logicalShort / REFERENCE_COMPACT_DP).coerceAtLeast(0.1f)
        val featureShortDp = if (shortScale <= 1f) {
            logicalShort
        } else {
            REFERENCE_COMPACT_DP * Math.pow(shortScale.toDouble(), 0.72).toFloat()
        }
        val pixelsPerDp = minOf(width / safeLogicalWidth, height / safeLogicalHeight)
        val featureShortPx = featureShortDp * pixelsPerDp
        val glowRadius = (0.35f + 0.40f * elevFactor) * featureShortPx

        return Geometry(startX, startY, ex, ey, sx, sy, glowRadius, coverage)
    }
}
