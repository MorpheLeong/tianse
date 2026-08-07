package com.tianse.skycolor.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tianse.skycolor.R
import com.tianse.skycolor.data.CityStore
import com.tianse.skycolor.data.SavedCity
import com.tianse.skycolor.data.SkyRepository
import com.tianse.skycolor.data.SkySimulationStore
import com.tianse.skycolor.ui.UpdateSystemBarInk
import com.tianse.skycolor.ui.theme.TianSeTheme
import java.time.format.DateTimeFormatter

class WidgetConfigureActivity : ComponentActivity() {
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val cities = CityStore(this).load()
        val repository = SkyRepository(this)
        setContent {
            TianSeTheme {
                WidgetCityPicker(cities, repository) { city -> configure(city) }
            }
        }
    }

    private fun configure(city: SavedCity) {
        // 清理由旧 Debug 版本遗留的快照；正式渲染只读取本 Widget 的城市快照。
        SkySimulationStore(this).clear()
        val persisted = WidgetCityStore(this).setCity(appWidgetId, city)
        android.util.Log.i(
            "WidgetConfig",
            "widget=$appWidgetId city=${city.id}/${city.name} persisted=$persisted",
        )
        if (!persisted) {
            android.util.Log.e("WidgetConfig", "Failed to persist widget city")
            return
        }
        // Let Launcher finalize the binding before asking Glance for the authoritative first
        // frame. Updating while this configuration Activity is still pending can be discarded,
        // leaving the pre-configuration "current location" frame on screen indefinitely.
        setResult(
            Activity.RESULT_OK,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
        )
        finish()
        WidgetUpdateScheduler.schedule(applicationContext)
        WidgetUpdateScheduler.updateAfterConfiguration(applicationContext, appWidgetId)
    }
}

@Composable
private fun WidgetCityPicker(cities: List<SavedCity>, repository: SkyRepository, onChoose: (SavedCity) -> Unit) {
    UpdateSystemBarInk(darkIcons = false)
    Column(
        Modifier.fillMaxSize().background(Color(0xFF10111C)).safeDrawingPadding().padding(22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.widget_picker_title), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.widget_picker_subtitle), color = Color(0xFFB9BBC9), fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(cities, key = { it.id }) { city ->
                val state = if (city.isCurrent) repository.currentCachedState() else repository.localState(city)
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF202231), RoundedCornerShape(22.dp))
                        .clickable { onChoose(city) }.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (city.isCurrent) {
                        Icon(Icons.Outlined.LocationOn, null, tint = Color.White)
                        androidx.compose.foundation.layout.Spacer(Modifier.padding(end = 12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (city.isCurrent) stringResource(R.string.current_location) else city.displayName(), color = Color.White,
                            fontSize = 21.sp, fontWeight = FontWeight.Medium)
                        if (city.isCurrent) Text(state.location.name, color = Color(0xFFB9BBC9), fontSize = 12.sp)
                        Text(
                            stringResource(
                                R.string.sunrise_sunset,
                                state.sunTimes.sunrise.format(DateTimeFormatter.ofPattern("HH:mm")),
                                state.sunTimes.sunset.format(DateTimeFormatter.ofPattern("HH:mm")),
                            ),
                            color = Color(0xFFB9BBC9), fontSize = 13.sp,
                        )
                    }
                    Text(stringResource(R.string.select), color = Color.White, fontSize = 14.sp)
                }
            }
        }
    }
}
