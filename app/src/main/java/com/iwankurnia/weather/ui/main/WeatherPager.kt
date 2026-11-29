package com.iwankurnia.weather.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iwankurnia.weather.data.CURRENT_PLACE_ID
import com.iwankurnia.weather.data.PlaceTarget
import com.iwankurnia.weather.ui.background.BarIcons
import com.iwankurnia.weather.ui.places.PlacesScreen
import com.iwankurnia.weather.ui.theme.WeatherTheme
import java.time.ZoneId
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/** What the location screens and the Places screen's location card can ask the activity for. */
data class LocationActions(
    val requestLocation: () -> Unit,
    val allowLocation: () -> Unit,
    val openSettings: () -> Unit,
    val openLocationSettings: () -> Unit,
)

/** Room the page dots take at the bottom of a page. */
private val DotsRoom = 44.dp

/**
 * The pager of places and, over it, the Places screen. The pager's state lives here so it
 * survives a visit to Places; Back from Places returns to the pager.
 */
@Composable
internal fun PlacesHost(viewModel: MainViewModel, startPage: String, actions: LocationActions) {
    val placesState by viewModel.placesState.collectAsStateWithLifecycle()
    val ids = remember(placesState.places) { listOf(CURRENT_PLACE_ID) + placesState.places.map { it.id } }
    val pagerState = rememberPagerState(initialPage = ids.indexOf(startPage).coerceAtLeast(0)) { ids.size }
    var showPlaces by rememberSaveable { mutableStateOf(false) }
    val pendingJump by viewModel.pendingJump.collectAsStateWithLifecycle()

    // A card tapped or a place added: back to the pager, which then moves to that page.
    LaunchedEffect(pendingJump) {
        if (pendingJump != null) showPlaces = false
    }
    BackHandler(enabled = showPlaces) { showPlaces = false }

    if (showPlaces) {
        val dark = surfaceWantsDarkIcons()
        SystemBarIcons(BarIcons(dark, dark))
        PlacesScreen(
            viewModel = viewModel,
            onBack = { showPlaces = false },
            onAllowLocation = actions.allowLocation,
            onOpenLocationSettings = actions.openLocationSettings,
        )
    } else {
        WeatherPager(viewModel, ids, pagerState, onOpenPlaces = { showPlaces = true }, actions = actions)
    }
}

@Composable
private fun WeatherPager(
    viewModel: MainViewModel,
    ids: List<String>,
    pagerState: PagerState,
    onOpenPlaces: () -> Unit,
    actions: LocationActions,
) {
    val currentIds by rememberUpdatedState(ids)
    // Each page that settles on screen loads (if needed) and becomes the widgets' place.
    LaunchedEffect(pagerState) {
        snapshotFlow { currentIds.getOrNull(pagerState.settledPage) }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { viewModel.onPageShown(it) }
    }
    val pendingJump by viewModel.pendingJump.collectAsStateWithLifecycle()
    LaunchedEffect(pendingJump, ids) {
        val target = pendingJump ?: return@LaunchedEffect
        val index = ids.indexOf(target)
        if (index >= 0) {
            pagerState.scrollToPage(index)
            viewModel.jumpHandled()
        }
    }

    // The system bars follow the page on screen: its sky, or its plain screen's surface.
    val shownPage = remember(ids.getOrNull(pagerState.currentPage)) {
        ids.getOrNull(pagerState.currentPage)?.let(viewModel::page)
    }
    val plainDarkIcons = surfaceWantsDarkIcons()
    if (shownPage != null) {
        val shownState by shownPage.state.collectAsStateWithLifecycle()
        SystemBarIcons(barIconsFor(shownState, plainDarkIcons, loadingIsDay()))
    }
    val locationOff by viewModel.locationOff.collectAsStateWithLifecycle()

    val showDots = ids.size > 1
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            key = { index -> ids.getOrElse(index) { "gone-$index" } },
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            val page = remember(ids.getOrNull(index)) { ids.getOrNull(index)?.let(viewModel::page) }
            if (page != null) PlacePage(page, showDots, onOpenPlaces, actions, locationOff = locationOff)
        }
        if (showDots) {
            PageDots(
                count = ids.size,
                selected = pagerState.currentPage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }
}

/** One place's page: its weather exactly as the single screen showed it, or its state screen. */
@Composable
private fun PlacePage(
    page: PageController,
    showDots: Boolean,
    onOpenPlaces: () -> Unit,
    actions: LocationActions,
    locationOff: Boolean,
) {
    val state by page.state.collectAsStateWithLifecycle()
    val refreshing by page.refreshing.collectAsStateWithLifecycle()
    val target = page.target
    val isCurrent = target == PlaceTarget.Current
    // The shown place's clock, so the sun arc and "Today" are local to the place.
    val placeZone = (state as? MainUiState.Ready)?.snapshot?.place?.zone ?: ZoneId.systemDefault()
    val clock by rememberPlaceClock(placeZone)
    AnimatedContent(
        targetState = state,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it::class },
        label = "state",
    ) { shown ->
        when (shown) {
            MainUiState.Loading -> if (target is PlaceTarget.Saved) {
                LoadingScreen(label = target.name, icon = Icons.Rounded.LocationOn, onOpenPlaces = onOpenPlaces)
            } else {
                LoadingScreen(onOpenPlaces = onOpenPlaces)
            }
            MainUiState.Welcome -> PlainPage(showDots, onOpenPlaces) {
                WelcomeScreen(onContinue = actions.requestLocation)
            }
            MainUiState.LocationDenied -> PlainPage(showDots, onOpenPlaces) {
                LocationDeniedScreen(onOpenSettings = actions.openSettings, onTryAgain = { page.refresh(true) })
            }
            MainUiState.LocationUnavailable -> PlainPage(showDots, onOpenPlaces) {
                LocationUnavailableScreen(
                    onOpenLocationSettings = actions.openLocationSettings,
                    onTryAgain = { page.refresh(true) },
                )
            }
            is MainUiState.Error -> PlainPage(showDots, onOpenPlaces) {
                ServiceErrorScreen(onTryAgain = { page.refresh(true) })
            }
            is MainUiState.Ready -> MainScreen(
                snapshot = shown.snapshot,
                staleSince = shown.staleSince,
                refreshing = refreshing,
                onRefresh = { page.refresh(true) },
                nowTime = clock.toLocalTime(),
                today = clock.toLocalDate(),
                placeIcon = if (isCurrent) Icons.Rounded.NearMe else Icons.Rounded.LocationOn,
                onOpenPlaces = onOpenPlaces,
                bottomPadding = if (showDots) DotsRoom else 18.dp,
                // Only the current-location page can be showing a last known place.
                onAllowLocation = if (isCurrent && locationOff) actions.allowLocation else null,
            )
        }
    }
}

/**
 * A plain state screen on a page: room for the page dots under its buttons, and the list
 * button in the corner so Places is reachable without location.
 */
@Composable
private fun PlainPage(showDots: Boolean, onOpenPlaces: () -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.surface),
    ) {
        Box(
            Modifier
                .navigationBarsPadding()
                .padding(bottom = if (showDots) DotsRoom - 16.dp else 0.dp),
        ) { content() }
        IconButton(
            onClick = onOpenPlaces,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 6.dp, end = 8.dp),
        ) {
            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Places", tint = scheme.onSurfaceVariant)
        }
    }
}

/**
 * The page dots in a dark translucent pill: a small location arrow for the current location,
 * then a dot per saved place; the page on screen is drawn brighter.
 */
@Composable
internal fun PageDots(count: Int, selected: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .semantics { contentDescription = "Page ${selected + 1} of $count" }
            .clip(RoundedCornerShape(percent = 50))
            .background(Color(0x8C0F2A4A))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val on = index == selected
            if (index == 0) {
                Box(
                    Modifier
                        .size(width = 20.dp, height = 14.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color.White.copy(alpha = if (on) 0.45f else 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.NearMe,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (on) 1f else 0.6f),
                        modifier = Modifier.size(11.dp),
                    )
                }
            } else {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (on) 1f else 0.5f)),
                )
            }
        }
    }
}

@Preview
@Composable
private fun PageDotsPreview() = WeatherTheme {
    PageDots(count = 5, selected = 2)
}
