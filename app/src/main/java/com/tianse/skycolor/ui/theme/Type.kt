package com.tianse.skycolor.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 天色 字体。
 *
 * 设计稿追求 iOS 16 视觉精致度，使用系统默认无衬线 + 字重对比。
 * 中文走系统默认（OnePlus / ColorOS 自带思源黑体），不额外打包字体。
 */
val TianSeTypography = Typography(
    // 大标题（城市名「上海」）
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 64.sp,
        letterSpacing = 2.sp,
        lineHeight = 72.sp,
    ),
    // 副标题（意境文案）
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        letterSpacing = 6.sp,
        lineHeight = 30.sp,
    ),
    // 正文（天气）
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        letterSpacing = 1.sp,
        lineHeight = 22.sp,
    ),
    // 时间数字（状态栏 / widget）
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        letterSpacing = 0.5.sp,
    ),
    // 字标「天 色」
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraLight,
        fontSize = 28.sp,
        letterSpacing = 16.sp,
    ),
)
