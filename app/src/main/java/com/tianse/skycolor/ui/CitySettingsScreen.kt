package com.tianse.skycolor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tianse.skycolor.BuildConfig
import com.tianse.skycolor.R
import com.tianse.skycolor.data.GeocodingResult
import com.tianse.skycolor.data.SavedCity
import com.tianse.skycolor.data.SkySceneStyle
import com.tianse.skycolor.data.SkyState
import com.tianse.skycolor.ui.components.SkyGradient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt


private val CityCardHeight = 116.dp
private val CityCardSpacing = 10.dp
private val CityCardShape = RoundedCornerShape(20.dp)
private val OrganicMotionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun organicDragProgress(value: Float): Float {
    val progress = value.coerceIn(0f, 1f)
    return progress * progress * (3f - 2f * progress)
}

private val SettingsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB05A),
    onPrimary = Color(0xFF2A1700),
    primaryContainer = Color(0xFF4A2B00),
    onPrimaryContainer = Color(0xFFFFDDB5),
    background = Color(0xFF10111C),
    onBackground = Color(0xFFF1F0FA),
    surface = Color(0xFF191B29),
    onSurface = Color(0xFFF1F0FA),
    surfaceVariant = Color(0xFF202231),
    onSurfaceVariant = Color(0xFFB9BBC9),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF713842),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val SettingsLightColorScheme = lightColorScheme(
    primary = Color(0xFF805600),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB5),
    onPrimaryContainer = Color(0xFF291800),
    background = Color(0xFFFFFBFE),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFFFBFE),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFF3EDF7),
    onSurfaceVariant = Color(0xFF49454F),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CitySettingsScreen(viewModel: SkyViewModel, onClose: () -> Unit, onChoose: (String) -> Unit) {
    val persistedCities by viewModel.cities.collectAsStateWithLifecycle()
    val states by viewModel.cityStates.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var searchFieldWidth by remember { mutableIntStateOf(0) }
    var displayedCities by remember { mutableStateOf(persistedCities) }
    var draggedCityId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    val itemStepPx = with(density) { (CityCardHeight + CityCardSpacing).toPx() }
    val darkTheme = isSystemInDarkTheme()
    val settingsColorScheme = if (darkTheme) SettingsDarkColorScheme else SettingsLightColorScheme
    UpdateSystemBarInk(darkIcons = !darkTheme)
    BackHandler(onBack = onClose)

    LaunchedEffect(query) {
        delay(240)
        viewModel.searchCities(query)
    }

    LaunchedEffect(persistedCities) {
        if (draggedCityId == null) displayedCities = persistedCities
    }

    MaterialTheme(colorScheme = settingsColorScheme) {
        Column(
            Modifier.fillMaxSize()
                .background(
                    MaterialTheme.colorScheme.background.copy(
                        alpha = if (darkTheme) 0.74f else 0.82f,
                    )
                )
                .safeDrawingPadding()
                .padding(horizontal = 18.dp)
        ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                stringResource(R.string.cities),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().zIndex(5f)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().onSizeChanged { searchFieldWidth = it.width },
                singleLine = true,
                label = { Text(stringResource(R.string.search_city_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
                ),
            )
            DropdownMenu(
                expanded = query.trim().length >= 2,
                onDismissRequest = {},
                modifier = Modifier
                    .width(with(density) { searchFieldWidth.toDp() })
                    .heightIn(max = 356.dp)
                    .background(MaterialTheme.colorScheme.surface),
                offset = DpOffset(0.dp, 6.dp),
                properties = PopupProperties(focusable = false),
            ) {
                when {
                    searching -> SearchMessage(stringResource(R.string.searching_cities), showSpinner = true)
                    results.isEmpty() -> SearchMessage(stringResource(R.string.no_matching_cities))
                    else -> results.forEach { result ->
                        SearchResultItem(result) {
                            viewModel.addCity(result)
                            query = ""
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.city_list_guidance),
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(CityCardSpacing)) {
            itemsIndexed(displayedCities, key = { _, city -> city.id }) { index, city ->
                val isDragging = draggedCityId == city.id
                val liftProgress by animateFloatAsState(
                    targetValue = if (isDragging) 1f else 0f,
                    animationSpec = tween(110, easing = OrganicMotionEasing),
                    label = "cityDragLift",
                )
                val previewOffset = when {
                    isDragging -> dragOffset
                    draggedCityId == null || dragStartIndex < 0 -> 0f
                    index > dragStartIndex -> {
                        val slotsBeforeThisCard = index - dragStartIndex - 1
                        val progress = (
                            dragOffset / itemStepPx - slotsBeforeThisCard
                        ).coerceIn(0f, 1f)
                        -itemStepPx * organicDragProgress(progress)
                    }
                    index < dragStartIndex -> {
                        val slotsBeforeThisCard = dragStartIndex - index - 1
                        val progress = (
                            -dragOffset / itemStepPx - slotsBeforeThisCard
                        ).coerceIn(0f, 1f)
                        itemStepPx * organicDragProgress(progress)
                    }
                    else -> 0f
                }
                val dragModifier = Modifier
                    .zIndex(if (isDragging) 2f else 0f)
                    .graphicsLayer {
                        translationY = previewOffset
                        val scale = 1f + 0.018f * liftProgress
                        scaleX = scale
                        scaleY = scale
                        shadowElevation = 16.dp.toPx() * liftProgress
                    }
                    .pointerInput(city.id, index, displayedCities.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                if (draggedCityId != null) return@detectDragGesturesAfterLongPress
                                draggedCityId = city.id
                                dragStartIndex = index
                                dragTargetIndex = index
                                dragOffset = 0f
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragCancel = {
                                val initialOffset = dragOffset
                                coroutineScope.launch {
                                    animate(
                                        initialValue = initialOffset,
                                        targetValue = 0f,
                                        animationSpec = tween(105, easing = OrganicMotionEasing),
                                    ) { value, _ -> dragOffset = value }
                                    dragOffset = 0f
                                    dragStartIndex = -1
                                    dragTargetIndex = -1
                                    draggedCityId = null
                                }
                            },
                            onDragEnd = {
                                val cityId = draggedCityId ?: return@detectDragGesturesAfterLongPress
                                val startIndex = dragStartIndex
                                val targetIndex = dragTargetIndex
                                val initialOffset = dragOffset
                                val snappedOffset = (targetIndex - startIndex) * itemStepPx
                                coroutineScope.launch {
                                    animate(
                                        initialValue = initialOffset,
                                        targetValue = snappedOffset,
                                        animationSpec = tween(105, easing = OrganicMotionEasing),
                                    ) { value, _ -> dragOffset = value }

                                    if (startIndex != targetIndex) {
                                        viewModel.moveCity(cityId, targetIndex, persist = false)
                                        displayedCities = displayedCities.toMutableList().apply {
                                            val movedCity = removeAt(startIndex)
                                            add(targetIndex, movedCity)
                                        }
                                    }
                                    dragOffset = 0f
                                    dragStartIndex = -1
                                    dragTargetIndex = -1
                                    draggedCityId = null
                                    viewModel.persistCityOrder()
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                if (draggedCityId != city.id || dragStartIndex < 0) {
                                    return@detectDragGesturesAfterLongPress
                                }
                                val minOffset = -dragStartIndex * itemStepPx
                                val maxOffset = (displayedCities.lastIndex - dragStartIndex) * itemStepPx
                                dragOffset = (dragOffset + amount.y).coerceIn(minOffset, maxOffset)
                                dragTargetIndex = (
                                    dragStartIndex + (dragOffset / itemStepPx).roundToInt()
                                ).coerceIn(0, displayedCities.lastIndex)
                            },
                        )
                    }
                if (city.isCurrent) {
                    CityCard(city, states[city.id], onChoose, dragModifier, isDragging)
                } else {
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                viewModel.removeCity(city.id)
                                true
                            } else false
                        },
                        positionalThreshold = { distance -> distance * 0.42f },
                    )
                    val deleteArmed = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
                    LaunchedEffect(deleteArmed) {
                        if (deleteArmed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    val deleteColor by animateColorAsState(
                        if (deleteArmed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.errorContainer,
                        label = "deleteThresholdColor",
                    )
                    val deleteContentColor by animateColorAsState(
                        if (deleteArmed) MaterialTheme.colorScheme.onError
                        else MaterialTheme.colorScheme.onErrorContainer,
                        label = "deleteThresholdContentColor",
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        modifier = dragModifier,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Row(
                                Modifier.fillMaxSize().background(deleteColor, CityCardShape)
                                    .padding(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (deleteArmed) stringResource(R.string.release_to_delete)
                                    else stringResource(R.string.keep_swiping_left),
                                    color = deleteContentColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.width(10.dp))
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    stringResource(R.string.delete),
                                    tint = deleteContentColor,
                                )
                            }
                        },
                    ) {
                        CityCard(city, states[city.id], onChoose, isDragging = isDragging)
                    }
                }
            }
            item {
                AboutSection(onOpenUri = uriHandler::openUri)
            }
        }
    }
}

}

@Composable
private fun AboutSection(onOpenUri: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        Spacer(Modifier.height(28.dp))
        Text(
            stringResource(R.string.about_title),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.about_created_by), color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
        Text(
            stringResource(R.string.about_collaboration),
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = { onOpenUri("https://github.com/MorpheLeong/tianse") }) {
            Text(stringResource(R.string.about_source_code))
        }
        TextButton(onClick = { onOpenUri("https://github.com/MorpheLeong/tianse/issues") }) {
            Text(stringResource(R.string.about_feedback))
        }
        TextButton(onClick = { onOpenUri("https://www.gnu.org/licenses/gpl-3.0.html") }) {
            Text(stringResource(R.string.about_license))
        }
        Text(
            stringResource(R.string.about_data_attribution),
            modifier = Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        Text(
            stringResource(R.string.about_privacy_summary),
            modifier = Modifier.padding(top = 14.dp, start = 14.dp, end = 14.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Text(
            stringResource(R.string.about_copyright),
            modifier = Modifier.padding(top = 18.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
    }
}
@Composable
private fun SearchMessage(text: String, showSpinner: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showSpinner) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
        }
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
}

@Composable
private fun SearchResultItem(result: GeocodingResult, onAdd: () -> Unit) {
    val place = listOf(result.admin1, result.country).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    val matched = result.matchedName.takeIf { it.isNotBlank() && it != result.name }
    val subtitle = listOfNotNull(matched, place.takeIf { it.isNotBlank() }).joinToString(" · ")
    DropdownMenuItem(
        text = {
            Column {
                Text(result.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, maxLines = 1)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
            }
        },
        onClick = onAdd,
        trailingIcon = {
            Icon(Icons.Outlined.Add, stringResource(R.string.add), tint = MaterialTheme.colorScheme.primary)
        },
    )
}

@Composable
private fun CityCard(
    city: SavedCity,
    state: SkyState?,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
    isDragging: Boolean = false,
) {
    val title = if (city.isCurrent) state?.location?.name ?: stringResource(R.string.locating) else city.displayName()
    val subtitle = if (city.isCurrent) {
        stringResource(R.string.current_location)
    } else {
        city.displayRegion().ifBlank { stringResource(R.string.saved_city) }
    }
    val currentTime = state?.now?.format(timeFormatter).orEmpty()
    val sunTimes = state?.let {
        stringResource(
            R.string.sunrise_sunset,
            it.sunTimes.sunrise.format(timeFormatter),
            it.sunTimes.sunset.format(timeFormatter),
        )
    }.orEmpty()
    val ink = state?.let { Color(it.palette.readableInk) } ?: MaterialTheme.colorScheme.onSurface
    val secondaryInk = ink.copy(alpha = 0.78f)
    val cardScrim = state?.let {
        Color(SkySceneStyle.scrimArgb(it.palette.useDarkInk)).copy(
            alpha = if (it.palette.useDarkInk) 0.14f else 0.22f,
        )
    }
    val selectionBorder = if (isDragging) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CityCardShape)
    } else Modifier
    Box(
        modifier.fillMaxWidth()
            .height(CityCardHeight)
            .clip(CityCardShape)
            .then(selectionBorder)
            .clickable { onChoose(city.id) },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (state != null) {
            SkyGradient(
                state.palette.toUiPalette(),
                state.sunPosition,
                Modifier.fillMaxSize(),
                showGlow = false,
            )
            Box(Modifier.fillMaxSize().background(cardScrim ?: Color.Transparent))
        } else {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
        }
        if (isDragging) {
            Box(
                Modifier.fillMaxSize().background(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                )
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    color = ink,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (currentTime.isNotEmpty()) {
                    Text(
                        currentTime,
                        modifier = Modifier.padding(start = 12.dp),
                        color = ink,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
            Text(subtitle, color = secondaryInk, fontSize = 12.sp, maxLines = 1)
            Text(sunTimes, color = secondaryInk, fontSize = 12.sp, maxLines = 1)
        }
    }
}
