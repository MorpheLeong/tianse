package com.tianse.skycolor.ui.theme

import androidx.compose.ui.graphics.Color
import com.tianse.skycolor.data.PaletteInterpolator

/**
 * 天色 · 方向性调色板（连续插值版）
 *
 * 实际渲染调色板由 [PaletteInterpolator] 全天连续插值生成（见 SkyState.palette）。
 * 本 object 保留代表性快照常量供 Theme.kt 等少量场景引用，以及 [Sky] 数据类供 UI 层使用。
 *
 * 色相设计：
 * - 早晨（金桃暖橙，朝气希望）
 * - 正午（蓝白米，光斑几乎消失）
 * - 傍晚（橙红→洋红→紫红，浓郁深沉）
 * - 夜色（深紫蓝，月白辉光）
 */
object SkyPalette {

    /**
     * 单一天空配色（四段方位色 + 辉光强度）。
     */
    data class Sky(
        val sun: Color,           // 渐变起点：太阳投影点附近（暖/亮）
        val halo: Color,          // 渐变中段：晕染过渡
        val sky: Color,           // 渐变终点：远离太阳方向（冷/深）
        val glow: Color,          // 辉光色：跟随太阳投影点的 radialGradient
        val glowStrength: Float,  // 辉光层透明度系数（0..1）
    )

    /** 文字色：深底用 light，浅底用 dark（带冷调更精致，非纯黑） */
    object Ink {
        val light = Color(0xFFFFFFFF)
        val dark = Color(0xFF1A1B2E)
    }

    /** 圆角半径 */
    object Radii {
        const val icon = 84f
        const val widget = 44f
        const val phone = 56f
    }

    /** 朝阳配色快照（t=0.06，金桃暖橙） */
    val Sunrise = Sky(
        sun = Color(0xFFFFB259),
        halo = Color(0xFFFF8C5A),
        sky = Color(0xFF5B3A8C),
        glow = Color(0xFFFFC580),
        glowStrength = 0.72f,
    )

    /** 正午配色快照（t=0.50，蓝白米，光斑几乎消失） */
    val Noon = Sky(
        sun = Color(0xFF4D8CC7),
        halo = Color(0xFFD9EBF5),
        sky = Color(0xFFF5F0E1),
        glow = Color(0xFFFFFBE6),
        glowStrength = 0.03f,
    )

    /** 夕阳配色快照（t=0.94，深红洋红，浓郁） */
    val Dusk = Sky(
        sun = Color(0xFFE0405A),
        halo = Color(0xFF7C2868),
        sky = Color(0xFF1F1245),
        glow = Color(0xFFD04050),
        glowStrength = 0.88f,
    )

    /** 夜色配色快照（t=1.25，深紫蓝） */
    val Night = Sky(
        sun = Color(0xFF1A1A3A),
        halo = Color(0xFF0F0F28),
        sky = Color(0xFF08081E),
        glow = Color(0xFF3A3A5E),
        glowStrength = 0.08f,
    )

    /**
     * 由连续时间参数 t 生成调色板（与 SkyState.palette 同源）。
     * UI 层需要 Color 类型时用此方法。
     */
    fun forContinuousT(t: Float): Sky {
        val p = PaletteInterpolator.interpolate(t)
        return Sky(
            sun = Color(p.sun),
            halo = Color(p.halo),
            sky = Color(p.sky),
            glow = Color(p.glow),
            glowStrength = p.glowStrength,
        )
    }
}
