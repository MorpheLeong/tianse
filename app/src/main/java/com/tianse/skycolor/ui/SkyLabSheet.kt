package com.tianse.skycolor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tianse.skycolor.R
import com.tianse.skycolor.data.SimulationSettings
import com.tianse.skycolor.data.SkyState
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyLabSheet(
    settings: SimulationSettings,
    state: SkyState,
    onDismiss: () -> Unit,
    viewModel: SkyViewModel,
) {
    var playing by remember { mutableStateOf(false) }
    var stepMinutes by remember { mutableIntStateOf(15) }

    LaunchedEffect(playing, stepMinutes) {
        while (playing) {
            delay(500L)
            viewModel.advanceSimulation(stepMinutes)
        }
    }

    ModalBottomSheet(onDismissRequest = {
        playing = false
        onDismiss()
    }) {
        Column(
            Modifier
                .fillMaxWidth()
                // Keep the lab compact so Home remains visible as the actual preview surface.
                // The navigation-bar inset supplied by ModalBottomSheet keeps this clear of Home.
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.lab_title), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.lab_debug_place, settings.name), color = Color.Gray, fontSize = 13.sp)
                }
                OutlinedButton(onClick = { playing = false; onDismiss() }) {
                    Text(stringResource(R.string.lab_restore_real))
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.lab_date), fontWeight = FontWeight.Medium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                OutlinedButton(onClick = { viewModel.setSimulationDate(settings.date.minusDays(1)) }) { Text(stringResource(R.string.lab_previous_day)) }
                Text(settings.date.format(DateTimeFormatter.ISO_LOCAL_DATE), modifier = Modifier.padding(top = 12.dp))
                OutlinedButton(onClick = { viewModel.setSimulationDate(settings.date.plusDays(1)) }) { Text(stringResource(R.string.lab_next_day)) }
            }

            Spacer(Modifier.height(12.dp))
            val hour = settings.minuteOfDay / 60
            val minute = settings.minuteOfDay % 60
            Text(stringResource(R.string.lab_time, "%02d:%02d".format(hour, minute)), fontSize = 22.sp, fontWeight = FontWeight.Medium)
            Slider(
                value = settings.minuteOfDay.toFloat(),
                onValueChange = { viewModel.setSimulationMinute(it.toInt()) },
                valueRange = 0f..1439f,
                steps = 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button(onClick = { playing = !playing }) {
                    Text(stringResource(if (playing) R.string.lab_pause else R.string.lab_play_day))
                }
                listOf(
                    5 to R.string.lab_speed_slow,
                    15 to R.string.lab_speed_medium,
                    30 to R.string.lab_speed_fast,
                ).forEach { (step, labelRes) ->
                    FilterChip(
                        selected = stepMinutes == step,
                        onClick = { stepMinutes = step },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
            Text(stringResource(R.string.lab_playback_speed, stepMinutes * 2), color = Color.Gray, fontSize = 12.sp)

            val position = state.sunPosition
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.lab_sun_angles, position.azimuth, position.elevation),
                fontSize = 14.sp,
            )
            Text(
                stringResource(
                    R.string.sunrise_sunset,
                    state.sunTimes.sunrise.format(DateTimeFormatter.ofPattern("HH:mm")),
                    state.sunTimes.sunset.format(DateTimeFormatter.ofPattern("HH:mm")),
                ),
                color = Color.Gray,
                fontSize = 13.sp,
            )

        }
    }
}
