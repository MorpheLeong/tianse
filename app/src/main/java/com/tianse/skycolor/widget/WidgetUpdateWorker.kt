package com.tianse.skycolor.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** 重新计算当前时刻的太阳位置并刷新两种 Widget。 */
class WidgetUpdateWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            WidgetTransitionController.updateAll(applicationContext)
            Result.success()
        } catch (cancelled: CancellationException) {
            // REPLACE may deliberately cancel an older immediate refresh. Do not turn that normal
            // coalescing into an error and another battery-consuming retry.
            throw cancelled
        } catch (error: Throwable) {
            android.util.Log.e("WidgetUpdateWorker", "Widget update failed", error)
            Result.retry()
        }
    }
}

object WidgetUpdateScheduler {
    private const val PERIODIC_WORK = "sky-widget-periodic"
    private const val IMMEDIATE_WORK = "sky-widget-immediate"
    private const val CONFIGURATION_WORK_PREFIX = "sky-widget-configure-"

    fun schedule(context: Context) {
        val manager = WorkManager.getInstance(context)
        if (!hasWidgets(context)) {
            manager.cancelUniqueWork(PERIODIC_WORK)
            return
        }
        // WorkManager 的系统最小周期是 15 分钟。它不是精确闹钟，但比 provider 的
        // updatePeriod 更可靠，并会在重启后自动恢复。
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(15, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun updateNow(context: Context) {
        if (!hasWidgets(context)) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetUpdateWorker>().build(),
        )
    }

    /** Refresh after Launcher has consumed RESULT_OK and committed the new provider binding. */
    fun updateAfterConfiguration(context: Context, appWidgetId: Int) {
        val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
            .setInitialDelay(500, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("configuredAppWidgetId" to appWidgetId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "$CONFIGURATION_WORK_PREFIX$appWidgetId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /** App 前台发生城市切换时直接刷新，不受 JobScheduler 批处理延迟影响。 */
    suspend fun updateImmediately(context: Context) {
        if (!hasWidgets(context)) return
        WidgetTransitionController.updateAll(context)
    }

    private fun hasWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(ComponentName(context, Widget2x2Receiver::class.java)).isNotEmpty() ||
            manager.getAppWidgetIds(ComponentName(context, Widget4x2Receiver::class.java)).isNotEmpty()
    }
}

/** 时钟、时区、日期、系统启动或应用升级后立即纠正 Widget。 */
class WidgetSystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in SYSTEM_ACTIONS) return
        WidgetUpdateScheduler.schedule(context)
        WidgetUpdateScheduler.updateNow(context)
    }

    private companion object {
        val SYSTEM_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
        )
    }
}