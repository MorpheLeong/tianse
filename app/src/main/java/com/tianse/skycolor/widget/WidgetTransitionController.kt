package com.tianse.skycolor.widget

import android.app.KeyguardManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.BatteryManager
import android.os.PowerManager
import androidx.glance.appwidget.updateAll
import com.tianse.skycolor.data.SkyState
import com.tianse.skycolor.data.SunCalculator
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * Adds a short, best-effort transition to infrequent widget refreshes.
 *
 * App widgets cannot run a continuous animation like an Activity. Instead, when the launcher is
 * visible and the device is not conserving power, we briefly sample the continuous sky model at
 * a few instants between the last delivered frame and the current one. No extra wake-up is added:
 * the extra frames only run inside an update that was already scheduled.
 */
object WidgetTransitionController {
    private const val PREFS = "widget_render_clock"
    private const val LAST_RENDERED_EPOCH = "last_rendered_epoch"
    private const val FRAME_EPOCH = "frame_epoch"
    private const val NO_FRAME = Long.MIN_VALUE

    private const val MIN_ANIMATED_GAP_SECONDS = 2 * 60L
    private const val MAX_ANIMATED_GAP_SECONDS = 45 * 60L
    private const val FRAME_DELAY_MILLIS = 220L

    suspend fun updateAll(context: Context, allowAnimation: Boolean = true) {
        val nowEpoch = Instant.now().epochSecond
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastEpoch = prefs.getLong(LAST_RENDERED_EPOCH, NO_FRAME)
        val widgetCount = widgetCount(context)
        val intermediateFrames = if (
            allowAnimation && shouldAnimate(context, lastEpoch, nowEpoch, widgetCount)
        ) {
            intermediateFrameCount(widgetCount)
        } else {
            0
        }

        try {
            if (intermediateFrames > 0) {
                val gap = nowEpoch - lastEpoch
                for (index in 1..intermediateFrames) {
                    val frameEpoch = lastEpoch + gap * index / (intermediateFrames + 1)
                    prefs.edit().putLong(FRAME_EPOCH, frameEpoch).commit()
                    updateWidgetsOnce(context)
                    delay(FRAME_DELAY_MILLIS)
                }
            }

            // The last frame always uses the live clock, so a delayed or interrupted transition
            // never leaves the widget intentionally behind the real time.
            prefs.edit().remove(FRAME_EPOCH).commit()
            updateWidgetsOnce(context)
            prefs.edit().putLong(LAST_RENDERED_EPOCH, nowEpoch).apply()
        } finally {
            prefs.edit().remove(FRAME_EPOCH).apply()
        }
    }

    fun stateForCurrentFrame(context: Context, state: SkyState): SkyState {
        val frameEpoch = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(FRAME_EPOCH, NO_FRAME)
        if (frameEpoch == NO_FRAME) return state

        val frameNow = Instant.ofEpochSecond(frameEpoch).atZone(state.now.zone)
        val frameSunTimes = if (frameNow.toLocalDate() == state.now.toLocalDate()) {
            state.sunTimes
        } else {
            SunCalculator.sunTimes(
                state.location.latitude,
                state.location.longitude,
                frameNow.toLocalDate(),
                frameNow.zone,
            )
        }
        return state.copy(now = frameNow, sunTimes = frameSunTimes)
    }

    private suspend fun updateWidgetsOnce(context: Context) {
        WidgetRenderState.bumpAll(context)
        Widget2x2().updateAll(context)
        Widget4x2().updateAll(context)
    }

    private fun shouldAnimate(
        context: Context,
        lastEpoch: Long,
        nowEpoch: Long,
        widgetCount: Int,
    ): Boolean {
        if (widgetCount <= 0 || lastEpoch == NO_FRAME) return false
        val gap = nowEpoch - lastEpoch
        if (gap !in MIN_ANIMATED_GAP_SECONDS..MAX_ANIMATED_GAP_SECONDS) return false

        val power = context.getSystemService(PowerManager::class.java)
        if (!power.isInteractive || power.isPowerSaveMode) return false
        if (context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false

        val batteryPercent = context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return batteryPercent !in 0..20
    }

    /** More placed widgets means fewer intermediate bitmap deliveries. */
    private fun intermediateFrameCount(widgetCount: Int): Int = when {
        widgetCount <= 2 -> 3
        widgetCount <= 6 -> 2
        else -> 1
    }

    private fun widgetCount(context: Context): Int {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, Widget2x2Receiver::class.java)).size +
            manager.getAppWidgetIds(ComponentName(context, Widget4x2Receiver::class.java)).size
    }
}
