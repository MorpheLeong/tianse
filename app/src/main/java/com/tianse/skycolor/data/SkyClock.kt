package com.tianse.skycolor.data

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 所有城市共享同一个真实时刻，再换算到各自时区。
 *
 * 不能使用 LocalDateTime.now().atZone(zone)：那会把设备墙上时间分别伪装成每个城市的本地时间，
 * 导致上海、纽约等不同时区在同一“小时”渲染出近似天色。Instant 不含设备时区，正好规避
 * 模拟器状态栏使用 UTC、但目标城市是 Asia/Shanghai 的常见配置问题。
 */
object SkyClock {
    fun now(zone: ZoneId): ZonedDateTime = Instant.now().atZone(zone)
}
