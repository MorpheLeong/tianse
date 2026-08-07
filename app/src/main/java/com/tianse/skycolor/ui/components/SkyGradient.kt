package com.tianse.skycolor.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.tianse.skycolor.data.SkyProjection
import com.tianse.skycolor.data.SkySceneStyle
import com.tianse.skycolor.data.SunCalculator
import com.tianse.skycolor.ui.theme.SkyPalette

/**
 * 轻量方向性天空：一层主渐变 + 一层太阳散射辉光。
 *
 * 主渐变承担清晰的太阳方向：暖色从太阳投影点出发，穿过晕色，过渡到反太阳方向的冷色。
 * 辉光只强化低角度太阳，不再叠加噪点 Bitmap 和重复的大圆层，减少分配与 GPU 混合开销。
 */
@Composable
fun SkyGradient(
    sky: SkyPalette.Sky,
    sunPosition: SunCalculator.SunPosition,
    modifier: Modifier = Modifier,
    showGlow: Boolean = true,
) {
    Box(
        modifier.fillMaxSize().drawWithCache {
            if (size.width <= 0f || size.height <= 0f) {
                return@drawWithCache onDrawBehind {}
            }
            val geometry = SkyProjection.geometry(
                sunPosition.azimuth,
                sunPosition.elevation,
                size.width,
                size.height,
                logicalWidthDp = size.width / density,
                logicalHeightDp = size.height / density,
            )
            val sunCenter = Offset(geometry.glowX, geometry.glowY)
            val glowRadius = geometry.glowRadius * SkySceneStyle.GLOW_RADIUS_SCALE
            val skyBrush = Brush.linearGradient(
                SkyProjection.SUN_STOP to sky.sun,
                SkyProjection.HALO_STOP to sky.halo,
                SkyProjection.AIR_WARM_STOP to Color(
                    SkySceneStyle.mixArgb(sky.halo.toArgb(), sky.sky.toArgb(), 0.30f)
                ),
                SkyProjection.AIR_COOL_STOP to Color(
                    SkySceneStyle.mixArgb(sky.halo.toArgb(), sky.sky.toArgb(), 0.68f)
                ),
                SkyProjection.SKY_STOP to sky.sky,
                SkyProjection.FAR_SKY_STOP to sky.sky,
                start = Offset(geometry.startX, geometry.startY),
                end = Offset(geometry.endX, geometry.endY),
            )
            val glowBrush = if (showGlow && sky.glowStrength > 0.02f) {
                Brush.radialGradient(
                    0f to sky.glow.copy(alpha = SkySceneStyle.GLOW_INNER_ALPHA * sky.glowStrength),
                    SkySceneStyle.GLOW_MIDDLE_STOP to
                        sky.glow.copy(alpha = SkySceneStyle.GLOW_MIDDLE_ALPHA * sky.glowStrength),
                    1f to Color.Transparent,
                    center = sunCenter,
                    radius = glowRadius,
                )
            } else null

            onDrawBehind {
                drawRect(brush = skyBrush)
                if (glowBrush != null) {
                    drawCircle(
                        brush = glowBrush,
                        center = sunCenter,
                        radius = glowRadius,
                        blendMode = BlendMode.Screen,
                    )
                }
            }
        }
    )
}
