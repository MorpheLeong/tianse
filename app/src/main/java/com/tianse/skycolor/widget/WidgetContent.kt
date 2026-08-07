package com.tianse.skycolor.widget

import android.os.Build
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import com.tianse.skycolor.data.SkyState
import java.time.format.DateTimeFormatter

/**
 * 所有尺寸共享完全相同的文字参数。文字直接绘入最终尺寸的背景位图，避免部分 Launcher
 * 在拖动调整 RemoteViews 尺寸后再次缩放原生 TextView，造成 Widget 越大文字反而越小。
 */
@Composable
fun SkyWidgetContent(state: SkyState) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val size = LocalSize.current
    val width = (size.width.value * metrics.density).toInt().coerceAtLeast(1)
    val height = (size.height.value * metrics.density).toInt().coerceAtLeast(1)
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    val bitmap = WidgetArtwork.render(
        width = width,
        height = height,
        sunPosition = state.sunPosition,
        palette = state.palette,
        cornerRadius = systemWidgetCornerRadiusPx(context, metrics.density)
            .coerceAtMost(minOf(width, height) / 2f),
        logicalWidthDp = size.width.value,
        logicalHeightDp = size.height.value,
        title = state.location.name,
        sunrise = state.sunTimes.sunrise.format(timeFormatter),
        sunset = state.sunTimes.sunset.format(timeFormatter),
        inkColor = state.palette.readableInk,
        density = metrics.density,
        scaledDensity = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            1f,
            metrics,
        ),
    )

    Box(GlanceModifier.fillMaxSize().background(ImageProvider(bitmap))) {}
}

private fun systemWidgetCornerRadiusPx(context: android.content.Context, density: Float): Float {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val resourceId = context.resources.getIdentifier(
            "system_app_widget_background_radius",
            "dimen",
            "android",
        )
        if (resourceId != 0) return context.resources.getDimension(resourceId)
    }
    return 16f * density
}
