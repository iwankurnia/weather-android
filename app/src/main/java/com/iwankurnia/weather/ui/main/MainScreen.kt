package com.iwankurnia.weather.ui.main

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import java.time.LocalDateTime
import com.iwankurnia.weather.ui.detail.DetailSheet
import com.iwankurnia.weather.ui.detail.DetailKind
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.background.WeatherBackground
import com.iwankurnia.weather.ui.background.cardColours
import com.iwankurnia.weather.ui.background.skyBarIcons
import com.iwankurnia.weather.ui.background.skyGradient
import com.iwankurnia.weather.ui.theme.WeatherText
import com.iwankurnia.weather.ui.theme.WeatherTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

/**
 * The app's only activity screen: the pager of places (current location first, then the saved
 * places) and the Places screen, inside [WeatherTheme]. Draw it edge to edge; it pads itself
 * for the status and navigation bars.
 *
 * [onRequestLocation] asks for location from the welcome screen; [onAllowLocation] is the
 * Places screen's "Location off — tap to allow" card, which may open the app's settings
 * instead when the permission was refused for good.
 */
@Composable
fun WeatherRoute(
    viewModel: MainViewModel,
    onRequestLocation: () -> Unit,
    onAllowLocation: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val startPage by viewModel.startPage.collectAsStateWithLifecycle()
    WeatherTheme {
        val start = startPage
        if (start == null) {
            val isDay = loadingIsDay()
            SystemBarIcons(skyBarIcons(Condition.PARTLY_CLOUDY, isDay))
            LoadingScreen(isDay = isDay)
        } else {
            PlacesHost(
                viewModel = viewModel,
                startPage = start,
                actions = LocationActions(onRequestLocation, onAllowLocation, onOpenSettings, onOpenLocationSettings),
            )
        }
    }
}

/** The place's local clock, ticking each minute so the sun arc and "Today" never go stale. */
@Composable
internal fun rememberPlaceClock(zone: ZoneId): State<ZonedDateTime> =
    produceState(ZonedDateTime.now(zone), zone) {
        value = ZonedDateTime.now(zone)
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            value = ZonedDateTime.now(zone)
        }
    }

/** Widest the main column, Places and the state screens grow, so landscape and tablets keep phone proportions. */
internal val MaxContentWidth = 600.dp

/**
 * The weather itself: one long scrolling column over the weather background, with pull to
 * refresh. [nowTime] and [today] are parameters so previews stay fixed; both are the place's
 * local time, like the forecast, sunrise and sunset times they are compared with. [zone] is the
 * phone's own zone, for "Updated" and the offline banner. [onOpenPlaces] adds the list button
 * to the top bar; [bottomPadding] leaves room for the page dots. [onAllowLocation] shows the
 * "Location access is off" banner, for the current-location page showing its last known place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    snapshot: WeatherSnapshot,
    staleSince: Instant?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    nowTime: LocalTime = LocalTime.now(snapshot.place.zone),
    today: LocalDate = LocalDate.now(snapshot.place.zone),
    zone: ZoneId = ZoneId.systemDefault(),
    placeIcon: ImageVector = Icons.Rounded.LocationOn,
    onOpenPlaces: (() -> Unit)? = null,
    bottomPadding: Dp = 18.dp,
    onAllowLocation: (() -> Unit)? = null,
) {
    val now = snapshot.now
    val colours = cardColours(now.condition, now.isDay)
    val skyTop = remember(now.condition, now.isDay) { skyGradient(now.condition, now.isDay).top }
    val pullState = rememberPullToRefreshState()
    val scheme = MaterialTheme.colorScheme
    // A dark sky: night, or the darker rain and storm days.
    val darkSky = !skyBarIcons(now.condition, now.isDay).darkStatusIcons
    val inverseDisc = darkSky && colours.surface.luminance() < 0.5f
    val indicatorDisc = if (inverseDisc) scheme.inverseSurface else colours.surface.copy(alpha = 1f)
    val indicatorSpinner = if (inverseDisc) scheme.inversePrimary else colours.primary
    // The open detail sheet, if any: which one, and on which day.
    var sheet by remember(snapshot.place) { mutableStateOf<Pair<DetailKind, LocalDate>?>(null) }
    Box(modifier.fillMaxSize()) {
        WeatherBackground(now.condition, now.isDay, Modifier.fillMaxSize())
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                // Drawn after the content, so above the status-bar fade; it slides out from
                // under the status bar's lower edge.
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = refreshing,
                    // Solid, and light whenever it would otherwise be dark on a dark sky.
                    containerColor = indicatorDisc,
                    color = indicatorSpinner,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding(),
                )
            },
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = bottomPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .widthIn(max = MaxContentWidth)
                        .fillMaxWidth(),
                ) {
                    TopBar(
                        label = snapshot.place.areaName,
                        icon = placeIcon,
                        isDay = now.isDay,
                        contentColour = colours.onSky,
                        onRefresh = onRefresh,
                        onOpenPlaces = onOpenPlaces,
                    )
                    if (onAllowLocation != null) LocationOffBanner(onAllow = onAllowLocation)
                    if (staleSince != null) OfflineBanner(staleSince, zone = zone)
                    Hero(now, snapshot.todayHighC, snapshot.todayLowC, colours)
                    ForecastCard(snapshot.summary, now, snapshot.steps, colours, onClick = { sheet = DetailKind.CONDITIONS to today })
                    Spacer(Modifier.height(8.dp))
                    DailyList(snapshot.days, today, colours, onDayClick = { sheet = DetailKind.CONDITIONS to it })
                    Spacer(Modifier.height(8.dp))
                    DetailTiles(snapshot, nowTime, colours, onOpen = { sheet = it to today })
                    Spacer(Modifier.height(14.dp))
                    CreditsLine(snapshot, colours, zone = zone)
                }
            }
            StatusBarFade(skyTop)
        }
    }
    sheet?.let { (kind, date) ->
        DetailSheet(
            kind = kind,
            snapshot = snapshot,
            initialDate = date,
            now = LocalDateTime.of(today, nowTime),
            onDismiss = { sheet = null },
        )
    }
}

/**
 * Keeps the clock and icons readable when cards scroll up under the status bar: the top of the
 * sky itself, nearly solid behind the status bar, fading out just below it. At rest it matches
 * the sky, so it is invisible until something scrolls beneath it.
 */
@Composable
private fun StatusBarFade(sky: Color) {
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val fade = 10.dp
    Box(
        Modifier
            .fillMaxWidth()
            .height(inset + fade)
            .drawBehind {
                val solidEnd = (inset.toPx() / size.height).coerceIn(0f, 1f)
                drawRect(
                    Brush.verticalGradient(
                        // Fully solid behind the status bar so nothing scrolled under it shows
                        // beside the clock, then a short fade into the sky.
                        0f to sky,
                        solidEnd to sky,
                        1f to sky.copy(alpha = 0f),
                    ),
                )
            },
    )
}

/**
 * Location chip, round refresh button and, with [onOpenPlaces], the list button that opens
 * Places. With [onRefresh] null the refresh button is shown but inactive (first load).
 */
@Composable
internal fun TopBar(
    label: String,
    icon: ImageVector,
    isDay: Boolean,
    contentColour: Color,
    onRefresh: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onOpenPlaces: (() -> Unit)? = null,
) {
    val chipBackground = Color.White.copy(alpha = if (isDay) 0.2f else 0.1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(percent = 50))
                .background(chipBackground)
                .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColour, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = WeatherText.chip,
                color = contentColour,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundButton(
                icon = Icons.Rounded.Refresh,
                label = "Refresh",
                background = chipBackground,
                tint = contentColour,
                onClick = onRefresh,
            )
            if (onOpenPlaces != null) {
                RoundButton(
                    icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                    label = "Places",
                    background = chipBackground,
                    tint = contentColour,
                    onClick = onOpenPlaces,
                )
            }
        }
    }
}

/** A 40 dp round icon button on the sky; inactive (dimmed) with [onClick] null. */
@Composable
private fun RoundButton(icon: ImageVector, label: String, background: Color, tint: Color, onClick: (() -> Unit)?) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(background)
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint.copy(alpha = if (onClick != null) 1f else 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Preview(name = "Day, partly cloudy", widthDp = 400, heightDp = 1900)
@Composable
private fun MainScreenDayPreview() = WeatherTheme {
    MainScreen(
        snapshot = SampleData.dayPartlyCloudy,
        staleSince = null,
        refreshing = false,
        onRefresh = {},
        nowTime = LocalTime.of(12, 41),
        today = LocalDate.of(2026, 11, 1),
        zone = ZoneId.of("Asia/Jakarta"),
    )
}

@Preview(name = "Night, rain", widthDp = 400, heightDp = 1900)
@Composable
private fun MainScreenNightPreview() = WeatherTheme {
    MainScreen(
        snapshot = SampleData.nightRain,
        staleSince = null,
        refreshing = false,
        onRefresh = {},
        nowTime = LocalTime.of(21, 15),
        today = LocalDate.of(2026, 11, 1),
        zone = ZoneId.of("Asia/Jakarta"),
    )
}

@Preview(name = "Offline", widthDp = 400, heightDp = 900)
@Composable
private fun MainScreenOfflinePreview() = WeatherTheme {
    MainScreen(
        snapshot = SampleData.dayPartlyCloudy,
        staleSince = SampleData.dayPartlyCloudy.fetchedAt,
        refreshing = false,
        onRefresh = {},
        nowTime = LocalTime.of(12, 41),
        today = LocalDate.of(2026, 11, 1),
        zone = ZoneId.of("Asia/Jakarta"),
    )
}
