package com.tianse.skycolor

import android.app.Application

/**
 * 天色 · Application
 *
 * 轻量，暂不引入 Hilt。需要 DI 时再扩展。
 */
class TianSeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        com.tianse.skycolor.widget.WidgetUpdateScheduler.schedule(this)
        com.tianse.skycolor.widget.WidgetUpdateScheduler.updateNow(this)
    }
}
