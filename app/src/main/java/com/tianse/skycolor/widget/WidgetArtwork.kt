package com.tianse.skycolor.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.tianse.skycolor.data.SkyPaletteProxy
import com.tianse.skycolor.data.SkyProjection
import com.tianse.skycolor.data.SkySceneStyle
import com.tianse.skycolor.data.SunCalculator

/**
 * 天色 2.3 · Widget 位图渲染器（回归真实）
 *
 * 与主屏 [com.tianse.skycolor.ui.components.SkyGradient] 严格同步 4 层结构：
 *  1. 方向性主渐变（艺术化 stops）
 *  2. 地平线辉光（大圆形 SCREEN，跟随太阳投影点 → 弧度感来源）
 *  3. 太阳辉光（动态强度，正午几乎消失）
 *  4. 磨砂噪点（玻璃质感）
 *
 * 当前删除：底部气泡、顶部柔光、大气散射带（上一版加入的非真实设计）。
 *
 * @param width        位图宽 (px)
 * @param height       位图高 (px)
 * @param sunPosition  太阳实时位置
 * @param palette      调色板（5 字段 + glowStrength）
 * @param cornerRadius 圆角 (px)
 */
object WidgetArtwork {

    fun render(
        width: Int,
        height: Int,
        sunPosition: SunCalculator.SunPosition,
        palette: SkyPaletteProxy,
        cornerRadius: Float = 0f,
        logicalWidthDp: Float = width.toFloat(),
        logicalHeightDp: Float = height.toFloat(),
        title: String,
        sunrise: String,
        sunset: String,
        inkColor: Int,
        density: Float,
        scaledDensity: Float,
    ): Bitmap {
        return try {
            renderInternal(
                width,
                height,
                sunPosition,
                palette,
                cornerRadius,
                logicalWidthDp,
                logicalHeightDp,
                title,
                sunrise,
                sunset,
                inkColor,
                density,
                scaledDensity,
            )
        } catch (e: Exception) {
            android.util.Log.e("WidgetArtwork", "render failed, using fallback", e)
            fallbackBitmap(width, height)
        }
    }

    private fun renderInternal(
        width: Int,
        height: Int,
        sunPosition: SunCalculator.SunPosition,
        palette: SkyPaletteProxy,
        cornerRadius: Float,
        logicalWidthDp: Float,
        logicalHeightDp: Float,
        title: String,
        sunrise: String,
        sunset: String,
        inkColor: Int,
        density: Float,
        scaledDensity: Float,
    ): Bitmap {
        if (width <= 0 || height <= 0) {
            throw IllegalArgumentException("Invalid size: $width x $height")
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // ---- 圆角裁剪 ----
        if (cornerRadius > 0) {
            val clipPath = android.graphics.Path().apply {
                addRoundRect(
                    RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    cornerRadius, cornerRadius,
                    android.graphics.Path.Direction.CW,
                )
            }
            canvas.clipPath(clipPath)
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val g = SkyProjection.geometry(
            sunPosition.azimuth,
            sunPosition.elevation,
            w,
            h,
            logicalWidthDp,
            logicalHeightDp,
        )

        // ---- 层 1：方向性主渐变 ----
        val mainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
        mainPaint.shader = LinearGradient(
            g.startX, g.startY, g.endX, g.endY,
            intArrayOf(
                palette.sun,
                palette.halo,
                SkySceneStyle.mixArgb(palette.halo, palette.sky, 0.30f),
                SkySceneStyle.mixArgb(palette.halo, palette.sky, 0.68f),
                palette.sky,
                palette.sky,
            ),
            floatArrayOf(
                SkyProjection.SUN_STOP,
                SkyProjection.HALO_STOP,
                SkyProjection.AIR_WARM_STOP,
                SkyProjection.AIR_COOL_STOP,
                SkyProjection.SKY_STOP,
                SkyProjection.FAR_SKY_STOP,
            ),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, mainPaint)

        // ---- 层 2：太阳散射辉光 ----
        if (palette.glowStrength > 0.02f) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
            glowPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            glowPaint.shader = android.graphics.RadialGradient(
                g.glowX,
                g.glowY,
                g.glowRadius * SkySceneStyle.GLOW_RADIUS_SCALE,
                intArrayOf(
                    withAlpha(
                        palette.glow,
                        (255f * SkySceneStyle.GLOW_INNER_ALPHA * palette.glowStrength).toInt(),
                    ),
                    withAlpha(
                        palette.glow,
                        (255f * SkySceneStyle.GLOW_MIDDLE_ALPHA * palette.glowStrength).toInt(),
                    ),
                    withAlpha(palette.glow, 0x00),
                ),
                floatArrayOf(0f, SkySceneStyle.GLOW_MIDDLE_STOP, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(
                g.glowX,
                g.glowY,
                g.glowRadius * SkySceneStyle.GLOW_RADIUS_SCALE,
                glowPaint,
            )
            glowPaint.xfermode = null
        }

        // Home applies the same subtle field scrim above the scene to keep its single ink color
        // readable. Applying it here makes the final colors—not only the raw palette—match.
        canvas.drawRect(
            0f,
            0f,
            w,
            h,
            Paint().apply { color = SkySceneStyle.scrimArgb(palette.useDarkInk) },
        )

        drawLabels(
            canvas = canvas,
            width = w,
            height = h,
            title = title,
            sunrise = sunrise,
            sunset = sunset,
            inkColor = inkColor,
            density = density,
            scaledDensity = scaledDensity,
        )

        return bmp
    }

    private fun drawLabels(
        canvas: Canvas,
        width: Float,
        height: Float,
        title: String,
        sunrise: String,
        sunset: String,
        inkColor: Int,
        density: Float,
        scaledDensity: Float,
    ) {
        val horizontalPadding = 16f * density
        val verticalPadding = 14f * density
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 15f * scaledDensity
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val titleBaseline = verticalPadding - titlePaint.fontMetrics.top
        val availableTitleWidth = (width - horizontalPadding * 2f).coerceAtLeast(1f)
        val fittedTitle = TextUtils.ellipsize(
            title,
            titlePaint,
            availableTitleWidth,
            TextUtils.TruncateAt.END,
        ).toString()
        canvas.drawText(fittedTitle, horizontalPadding, titleBaseline, titlePaint)

        val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 14f * scaledDensity
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val timeBaseline = height - verticalPadding - timePaint.fontMetrics.bottom
        timePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(sunrise, horizontalPadding, timeBaseline, timePaint)
        timePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(sunset, width - horizontalPadding, timeBaseline, timePaint)
    }

    private fun fallbackBitmap(width: Int, height: Int): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF1A1B2E.toInt())
        return bmp
    }

}

/** 给 ARGB 颜色设置 alpha（0x00-0xFF），规避大十六进制字面量类型歧义。 */
private fun withAlpha(color: Int, alpha: Int): Int =
    (color and 0x00FFFFFF) or (((alpha.coerceIn(0, 255)) and 0xFF) shl 24)
