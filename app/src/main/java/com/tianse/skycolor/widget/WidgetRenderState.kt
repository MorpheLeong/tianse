package com.tianse.skycolor.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.state.updateAppWidgetState

/** Observable Glance state used solely to invalidate each live widget composition. */
object WidgetRenderState {
    val Revision = longPreferencesKey("render_revision")

    @SuppressLint("RestrictedApi")
    suspend fun bumpAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, Widget2x2Receiver::class.java)) +
            manager.getAppWidgetIds(ComponentName(context, Widget4x2Receiver::class.java))
        val revision = System.nanoTime()
        ids.distinct().forEach { appWidgetId ->
            updateAppWidgetState(context, AppWidgetId(appWidgetId)) { preferences ->
                preferences[Revision] = revision
            }
        }
    }
}
