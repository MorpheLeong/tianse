package com.tianse.skycolor.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.StringRes
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tianse.skycolor.BuildConfig
import com.tianse.skycolor.R
import com.tianse.skycolor.data.CityDisplayLocale
import com.tianse.skycolor.data.SkyState
import com.tianse.skycolor.data.SkySceneStyle
import com.tianse.skycolor.ui.components.SkyGradient
import com.tianse.skycolor.ui.theme.SkyPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.format.DateTimeFormatter

import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(viewModel: SkyViewModel = viewModel()) {
    val cities by viewModel.cities.collectAsStateWithLifecycle()
    val states by viewModel.cityStates.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedCityId.collectAsStateWithLifecycle()
    val activeState by viewModel.state.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()
    var settingsOpen by remember { mutableStateOf(false) }
    var labOpen by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onForeground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) viewModel.refresh()
    }
    LaunchedEffect(Unit) {
        locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    val initialPage = cities.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { cities.size.coerceAtLeast(1) })

    LaunchedEffect(pagerState, cities) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { page ->
            cities.getOrNull(page)?.let { viewModel.selectCity(it.id) }
        }
    }
    LaunchedEffect(selectedId, cities) {
        val target = cities.indexOfFirst { it.id == selectedId }
        if (target >= 0 && target != pagerState.currentPage && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(target)
        }
    }

    val visibleState = if (simulation != null) activeState else cities.getOrNull(pagerState.currentPage)?.let { states[it.id] }
        ?: activeState
    UpdateSystemBarInk(visibleState?.palette?.useDarkInk == true)

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { page -> cities.getOrNull(page)?.id ?: page },
            userScrollEnabled = simulation == null,
        ) { page ->
            val city = cities.getOrNull(page)
            val pageState = if (simulation != null && city?.id == selectedId) activeState else city?.let { states[it.id] }
            if (pageState != null) SkyPage(
                state = pageState,
                pageCount = cities.size,
                pageIndex = page,
                onOpenLab = {
                    viewModel.enterSimulation()
                    labOpen = true
                },
            )
        }

        IconButton(
            onClick = { settingsOpen = true },
            modifier = Modifier.safeDrawingPadding().align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp),
        ) {
            Icon(
                Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.city_settings),
                tint = Color(visibleState?.palette?.readableInk ?: 0xffffffff.toInt()),
            )
        }
    }

    if (settingsOpen) {
        CitySettingsScreen(
            viewModel = viewModel,
            onClose = { settingsOpen = false },
            onChoose = { id ->
                viewModel.selectCity(id)
                settingsOpen = false
            },
        )
    }

    if (BuildConfig.DEBUG && labOpen && simulation != null && activeState != null) {
        SkyLabSheet(
            simulation!!,
            activeState!!,
            onDismiss = {
                viewModel.exitSimulation()
                labOpen = false
            },
            viewModel = viewModel,
        )
    }
}

@Composable
private fun SkyPage(state: SkyState, pageCount: Int, pageIndex: Int, onOpenLab: () -> Unit) {
    val ink = Color(state.palette.readableInk)
    val scrim = Color(SkySceneStyle.scrimArgb(state.palette.useDarkInk))
    Box(Modifier.fillMaxSize()) {
        SkyGradient(state.palette.toUiPalette(), state.sunPosition, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(scrim))
        Column(
            Modifier.fillMaxSize().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Keep the title comfortably below the top-right settings action.
            Spacer(Modifier.height(76.dp))
            PingPongCityTitle(state.location.name, ink)
            Spacer(Modifier.height(10.dp))
            Text(
                state.now.toLocalDate().format(
                    DateTimeFormatter.ofPattern(
                        stringResource(R.string.home_date_pattern),
                        CityDisplayLocale.supportedLocale(),
                    )
                ),
                color = ink, fontSize = 14.sp, letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(42.dp))
            LocalTimeBlock(state, ink)
            Spacer(Modifier.height(96.dp))
            SunTimesRow(state, ink)
            Spacer(Modifier.weight(1f))
            Text(stringResource(moodTextRes(state)), color = ink, fontSize = 22.sp, letterSpacing = 8.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(
                    R.string.weather_summary,
                    stringResource(state.weather.descriptionRes),
                    state.weather.temperature,
                    stringResource(state.weather.windDescriptionRes),
                ),
                color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(24.dp))
            if (pageCount > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(pageCount) { index ->
                        Box(
                            Modifier.size(if (index == pageIndex) 7.dp else 5.dp)
                                .background(ink, androidx.compose.foundation.shape.CircleShape)
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            Text(
                stringResource(R.string.brand_name),
                modifier = Modifier.pointerInput(BuildConfig.DEBUG) {
                    if (BuildConfig.DEBUG) detectTapGestures(onLongPress = { onOpenLab() })
                },
                color = ink, fontSize = 26.sp, fontWeight = FontWeight.ExtraLight, letterSpacing = 20.sp,
            )
            Spacer(Modifier.height(42.dp))
        }
    }
}

@Composable
private fun LocalTimeBlock(state: SkyState, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(R.string.local_time),
            color = color.copy(alpha = 0.82f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 3.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = state.now.format(DateTimeFormatter.ofPattern("HH:mm")),
            color = color,
            fontSize = 56.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 3.sp,
        )
    }
}

@Composable
private fun PingPongCityTitle(name: String, color: Color) {
    val style = TextStyle(
        color = color,
        fontSize = 56.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = 4.sp,
    )
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textLayout = remember(name, style, density) {
        textMeasurer.measure(
            text = AnnotatedString(name),
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
    val textWidthPx = textLayout.size.width
    val textWidth = with(density) { textWidthPx.toDp() }
    val textHeight = with(density) { textLayout.size.height.toDp() }
    var viewportWidthPx by remember { mutableIntStateOf(0) }
    val fadeWidth = 28.dp
    val fadeWidthPx = with(density) { fadeWidth.toPx() }
    val overflows = viewportWidthPx > 0 && textWidthPx > viewportWidthPx
    val startOffsetPx = if (overflows) fadeWidthPx else 0f
    val endOffsetPx = if (overflows) viewportWidthPx - fadeWidthPx - textWidthPx else 0f
    val travelDistancePx = (startOffsetPx - endOffsetPx).coerceAtLeast(0f)
    val offset = remember(name) { Animatable(0f) }

    LaunchedEffect(name, viewportWidthPx, textWidthPx, fadeWidthPx) {
        offset.snapTo(startOffsetPx)
        if (!overflows) return@LaunchedEffect
        val distanceDp = with(density) { travelDistancePx.toDp().value }
        val travelMillis = (distanceDp / 32f * 1_000f).roundToInt().coerceIn(2_500, 12_000)
        delay(1_000)
        while (true) {
            offset.animateTo(
                targetValue = endOffsetPx,
                animationSpec = tween(travelMillis, easing = LinearEasing),
            )
            delay(900)
            offset.animateTo(
                targetValue = startOffsetPx,
                animationSpec = tween(travelMillis, easing = LinearEasing),
            )
            delay(900)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(textHeight)
            .onSizeChanged { viewportWidthPx = it.width }
            .clipToBounds()
            .then(if (overflows) Modifier.horizontalEdgeFade(fadeWidth) else Modifier),
        contentAlignment = if (overflows) Alignment.CenterStart else Alignment.Center,
    ) {
        Text(
            text = name,
            modifier = Modifier
                .width(textWidth)
                .then(
                    if (overflows) Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
                    else Modifier
                ),
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun Modifier.horizontalEdgeFade(width: androidx.compose.ui.unit.Dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fraction = (width.toPx() / size.width).coerceIn(0f, 0.45f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        fraction to Color.Black,
                        (1f - fraction) to Color.Black,
                        1f to Color.Transparent,
                    ),
                    startX = 0f,
                    endX = size.width,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

@Composable
private fun SunTimesRow(state: SkyState, color: Color) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        TimeLabel(stringResource(R.string.sunrise), state.sunTimes.sunrise.format(DateTimeFormatter.ofPattern("HH:mm")), color)
        TimeLabel(stringResource(R.string.sunset), state.sunTimes.sunset.format(DateTimeFormatter.ofPattern("HH:mm")), color)
    }
}

@Composable
private fun TimeLabel(label: String, time: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = color, fontSize = 12.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(4.dp))
        Text(time, color = color, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
    }
}

@StringRes
private fun moodTextRes(state: SkyState): Int = when {
    !state.isDay -> R.string.mood_night
    state.now.toEpochSecond() - state.sunTimes.sunrise.toEpochSecond() < 30 * 60 -> R.string.mood_first_light
    state.now.toEpochSecond() - state.sunTimes.sunrise.toEpochSecond() < 120 * 60 -> R.string.mood_morning
    state.sunTimes.sunset.toEpochSecond() - state.now.toEpochSecond() < 30 * 60 -> R.string.mood_sunset
    state.sunTimes.sunset.toEpochSecond() - state.now.toEpochSecond() < 90 * 60 -> R.string.mood_golden_hour
    state.sunPosition.elevation > 50.0 -> R.string.mood_high_noon
    else -> R.string.mood_daylight
}

internal fun com.tianse.skycolor.data.SkyPaletteProxy.toUiPalette() = SkyPalette.Sky(
    Color(sun), Color(halo), Color(sky), Color(glow), glowStrength,
)

@Composable
internal fun UpdateSystemBarInk(darkIcons: Boolean) {
    val view = LocalView.current
    val activity = LocalContext.current.findActivity()
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
