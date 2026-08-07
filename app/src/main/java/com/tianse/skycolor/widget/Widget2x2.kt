package com.tianse.skycolor.widget

import android.annotation.SuppressLint
import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import androidx.glance.state.PreferencesGlanceStateDefinition

/** Shared implementation for every TianSe widget size. */
open class SkyGlanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    @SuppressLint("RestrictedApi")
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = (id as AppWidgetId).appWidgetId
        provideContent {
            // Reading the revision keeps a live Glance composition observable across updates.
            currentState<Preferences>()[WidgetRenderState.Revision]
            SkyWidgetContent(WidgetData.loadState(context, appWidgetId))
        }
    }
}

/** 2×2 directional sky widget. */
class Widget2x2 : SkyGlanceWidget()