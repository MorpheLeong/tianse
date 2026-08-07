package com.tianse.skycolor.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/** Shared lifecycle and persistence cleanup for both widget sizes. */
abstract class SkyWidgetReceiver(
    final override val glanceAppWidget: GlanceAppWidget,
) : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdateScheduler.schedule(context)
        WidgetUpdateScheduler.updateNow(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetUpdateScheduler.schedule(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetCityStore(context)
        appWidgetIds.forEach(store::remove)
    }
}

class Widget2x2Receiver : SkyWidgetReceiver(Widget2x2())