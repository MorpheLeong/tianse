package com.tianse.skycolor.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * 天色 主题。
 *
 * 主屏本身是全屏方向性渐变，Material3 配色仅用于系统状态栏 / 对话框等少量场景。
 */
private val SkyDarkScheme = darkColorScheme(
    primary = SkyPalette.Sunrise.sun,
    secondary = SkyPalette.Sunrise.halo,
    tertiary = SkyPalette.Sunrise.sky,
    background = Color(0xFF0F0B1E),
    surface = Color(0xFF16122A),
)

@Composable
fun TianSeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> SkyDarkScheme
        else -> SkyDarkScheme // 天色永远是深色基调，即便系统是亮色
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TianSeTypography,
        content = content,
    )
}
