package com.tianse.skycolor

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tianse.skycolor.ui.HomeScreen
import com.tianse.skycolor.ui.theme.TianSeTheme

/**
 * 天色 · 入口 Activity
 *
 * 全屏沉浸：状态栏透明、深色图标由主题控制。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            // 天空顶部始终偏深，固定使用浅色系统图标，避免 auto 在深色天色上选出黑图标。
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            TianSeTheme {
                HomeScreen()
            }
        }
    }
}
