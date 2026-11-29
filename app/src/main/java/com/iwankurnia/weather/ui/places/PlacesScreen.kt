package com.iwankurnia.weather.ui.places

import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iwankurnia.weather.data.CURRENT_PLACE_ID
import com.iwankurnia.weather.data.SavedPlace
import com.iwankurnia.weather.data.source.GeoResult
import com.iwankurnia.weather.data.source.GeocodingClient
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.background.cardTint
import com.iwankurnia.weather.ui.background.skyGradient
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.icons.weatherIconRes
import com.iwankurnia.weather.ui.main.MainUiState
import com.iwankurnia.weather.ui.main.MainViewModel
import com.iwankurnia.weather.ui.main.MaxContentWidth
import com.iwankurnia.weather.ui.main.SearchUi
import com.iwankurnia.weather.ui.main.formatClock
import com.iwankurnia.weather.ui.main.formatTemperature
import com.iwankurnia.weather.ui.theme.WeatherText
import com.iwankurnia.weather.ui.theme.WeatherTheme
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * The Places screen: a search field, then a card per place (current location first), each
 * tinted to that place's weather. Tap a card to go to its page; swipe a saved place left, or
 * use Edit, to remove it; drag the handles in Edit to reorder. Typing searches; a result opens
 * the preview sheet with Cancel and Add.
 */
@Composable
fun PlacesScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onAllowLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val placesState by viewModel.placesState.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val lastRemoved by viewModel.lastRemoved.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var editing by rememberSaveable { mutableStateOf(false) }
    // Removing a place is instant, so offer Undo rather than asking first.
    LaunchedEffect(lastRemoved) {
        val removed = lastRemoved ?: return@LaunchedEffect
        val result = snackbar.showSnackbar("${removed.place.name} removed", actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoRemove() else viewModel.forgetRemoved()
    }
    val searching = query.trim().length >= GeocodingClient.MIN_QUERY_LENGTH
    val now by rememberMinuteClock()
    val scheme = MaterialTheme.colorScheme

    // Back clears a search, then leaves edit mode, before leaving the screen.
    BackHandler(enabled = query.isNotEmpty() || editing) {
        if (query.isNotEmpty()) viewModel.clearSearch() else editing = false
    }

    // Narrow on wide screens, like the weather pages.
    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.surface),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = MaxContentWidth + 24.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 12.dp),
        ) {
            PlacesTopBar(
                editing = editing,
                canEdit = placesState.places.isNotEmpty(),
                onBack = onBack,
                onEdit = {
                    viewModel.clearSearch()
                    editing = true
                },
                onDone = { editing = false },
            )
            if (!editing) {
                SearchField(query = query, onQueryChange = viewModel::onQueryChange, onClear = viewModel::clearSearch)
                Spacer(Modifier.height(12.dp))
            }
            Box(Modifier.weight(1f)) {
                when {
                    searching && !editing -> SearchResults(search, onPick = viewModel::openPreview)
                    else -> PlaceList(
                        viewModel = viewModel,
                        places = placesState.places,
                        editing = editing,
                        now = now,
                        onAllowLocation = onAllowLocation,
                        onOpenLocationSettings = onOpenLocationSettings,
                    )
                }
            }
        }
        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp),
        )
    }

    preview?.let { shown ->
        PreviewSheet(
            preview = shown,
            onCancel = viewModel::cancelPreview,
            onAdd = viewModel::addPreview,
        )
    }
}

/** Ticks on each minute, for the local time on the cards. */
@Composable
private fun rememberMinuteClock() = produceState(Instant.now()) {
    while (true) {
        delay(60_000L - System.currentTimeMillis() % 60_000L)
        value = Instant.now()
    }
}

@Composable
private fun PlacesTopBar(editing: Boolean, canEdit: Boolean, onBack: () -> Unit, onEdit: () -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Icon colour set explicitly: left to default it was black, invisible on the dark circle.
    val roundButton = IconButtonDefaults.iconButtonColors(
        containerColor = scheme.surfaceContainerHigh,
        contentColor = scheme.onSurface,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack, colors = roundButton) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        }
        Text(
            text = "Places",
            style = WeatherText.stateTitle.copy(fontSize = 26.sp),
            color = scheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp),
        )
        when {
            editing -> Button(onClick = onDone, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                Text("Done", style = WeatherText.button.copy(fontSize = 14.sp))
            }
            canEdit -> IconButton(onClick = onEdit, colors = roundButton) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit places")
            }
        }
    }
}

/** The pill search field; outlined in the primary colour while it holds text. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val active = query.isNotEmpty()
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(scheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onQueryChange(query) }),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (active) scheme.surfaceContainerLowest else scheme.surfaceContainerHigh)
                    .then(if (active) Modifier.border(2.dp, scheme.primary, RoundedCornerShape(percent = 50)) else Modifier)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = scheme.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search for a city or airport", color = scheme.onSurfaceVariant, fontSize = 15.sp)
                    }
                    field()
                }
                if (active) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = scheme.onSurfaceVariant)
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
            }
        },
    )
}

@Composable
private fun SearchResults(search: SearchUi, onPick: (GeoResult) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        when (search) {
            is SearchUi.Results -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(scheme.surfaceContainerLowest),
                ) {
                    search.results.forEachIndexed { index, result ->
                        if (index > 0) HorizontalDivider(color = scheme.surfaceContainerHigh)
                        ResultRow(result, highlighted = index == 0, onClick = { onPick(result) })
                    }
                }
                Text(
                    text = "Place names: Open-Meteo.com geocoding",
                    fontSize = 11.sp,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                )
            }
            SearchUi.NoResults -> SearchMessage("No places found. Check the spelling, or try a nearby city.")
            SearchUi.Failed -> SearchMessage("Couldn’t search. Check your connection and try again.")
            SearchUi.Searching, SearchUi.Idle -> SearchMessage("Searching…")
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun SearchMessage(text: String) {
    Text(
        text = text,
        style = WeatherText.stateBody,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

@Composable
private fun ResultRow(result: GeoResult, highlighted: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Text always uses the "on" colour of the background it sits on: on some wallpapers
    // primaryContainer is close to onSurface, which made the top result's name invisible.
    val ink = if (highlighted) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    val title = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (highlighted) scheme.primaryContainer else Color.Transparent)
            .clickable(onClickLabel = "Preview", role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            if (result.isAirport) Icons.Rounded.Flight else Icons.Rounded.LocationOn,
            contentDescription = if (result.isAirport) "Airport" else null,
            tint = ink,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(result.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = title)
            if (result.region.isNotBlank()) Text(result.region, fontSize = 12.5.sp, color = ink)
        }
    }
}

/**
 * The cards. Outside Edit, saved places swipe left to remove. In Edit, each saved place has a
 * remove button and a drag handle; the order is saved when a drag ends.
 */
@Composable
private fun PlaceList(
    viewModel: MainViewModel,
    places: List<SavedPlace>,
    editing: Boolean,
    now: Instant,
    onAllowLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val density = LocalDensity.current
    val gap = 8.dp
    val gapPx = with(density) { gap.toPx() }
    val savedIds = remember(places) { places.map { it.id } }
    val order = remember { savedIds.toMutableStateList() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(savedIds) {
        if (dragging == null) {
            order.clear()
            order.addAll(savedIds)
        }
    }
    val byId = remember(places) { places.associateBy { it.id } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = dragging == null)
            .navigationBarsPadding()
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        CurrentLocationCard(
            viewModel = viewModel,
            editing = editing,
            now = now,
            onAllowLocation = onAllowLocation,
            onOpenLocationSettings = onOpenLocationSettings,
        )
        order.forEach { id ->
            val place = byId[id] ?: return@forEach
            key(id) {
                val lifted = dragging == id
                Box(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .onSizeChanged { heights[id] = it.height }
                        .graphicsLayer {
                            translationY = if (lifted) dragOffset else 0f
                            val scale = if (lifted) 1.02f else 1f
                            scaleX = scale
                            scaleY = scale
                        },
                ) {
                    if (editing) {
                        EditRow(
                            leading = {
                                RemoveButton(place.name, onClick = { viewModel.removePlace(id) })
                            },
                            trailing = {
                                Icon(
                                    Icons.Rounded.DragHandle,
                                    contentDescription = "Reorder ${place.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .padding(8.dp)
                                        .pointerInput(id) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    dragging = id
                                                    dragOffset = 0f
                                                },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragOffset += amount.y
                                                    val index = order.indexOf(id)
                                                    if (dragOffset > 0 && index < order.lastIndex) {
                                                        val step = (heights[order[index + 1]] ?: 0) + gapPx
                                                        if (dragOffset > step / 2) {
                                                            order.add(index + 1, order.removeAt(index))
                                                            dragOffset -= step
                                                        }
                                                    } else if (dragOffset < 0 && index > 0) {
                                                        val step = (heights[order[index - 1]] ?: 0) + gapPx
                                                        if (-dragOffset > step / 2) {
                                                            order.add(index - 1, order.removeAt(index))
                                                            dragOffset += step
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    dragging = null
                                                    dragOffset = 0f
                                                    viewModel.reorderPlaces(order.toList())
                                                },
                                                onDragCancel = {
                                                    dragging = null
                                                    dragOffset = 0f
                                                    viewModel.reorderPlaces(order.toList())
                                                },
                                            )
                                        },
                                )
                            },
                            lifted = lifted,
                        ) {
                            SavedPlaceCard(viewModel, place, now, compact = true, onClick = null)
                        }
                    } else {
                        SwipeToRemove(onRemove = { viewModel.removePlace(id) }) {
                            SavedPlaceCard(viewModel, place, now, compact = false, onClick = { viewModel.jumpTo(id) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditRow(
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    lifted: Boolean = false,
    card: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { leading() }
        Box(
            Modifier
                .weight(1f)
                .then(if (lifted) Modifier.shadow(10.dp, RoundedCornerShape(28.dp)) else Modifier),
        ) { card() }
        Box(Modifier.width(40.dp), contentAlignment = Alignment.Center) { trailing() }
    }
}

@Composable
private fun RemoveButton(name: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(scheme.error)
            .clickable(onClickLabel = "Remove $name", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Remove $name" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Remove, contentDescription = null, tint = scheme.onError, modifier = Modifier.size(18.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { value -> if (value == SwipeToDismissBoxValue.EndToStart) onRemove() },
        modifier = Modifier.clip(RoundedCornerShape(28.dp)),
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.error)
                    .padding(end = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = scheme.onError)
                    Text("Remove", color = scheme.onError, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { content() }
}

@Composable
private fun CurrentLocationCard(
    viewModel: MainViewModel,
    editing: Boolean,
    now: Instant,
    onAllowLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val page = remember { viewModel.page(CURRENT_PLACE_ID) } ?: return
    val state by page.state.collectAsStateWithLifecycle()
    val card: @Composable () -> Unit = {
        when (val shown = state) {
            MainUiState.Welcome, MainUiState.LocationDenied -> LocationOffCard("Location access off — tap to allow", onAllowLocation)
            MainUiState.LocationUnavailable -> LocationOffCard("Location off — tap to turn on", onOpenLocationSettings)
            is MainUiState.Ready -> WeatherCard(
                name = shown.snapshot.place.areaName,
                subtitle = "My location · ${formatClock(now, shown.snapshot.place.zone)}",
                snapshot = shown.snapshot,
                isCurrent = true,
                compact = editing,
                onClick = if (editing) null else ({ viewModel.jumpTo(CURRENT_PLACE_ID) }),
            )
            else -> WeatherCard(
                name = "My location",
                subtitle = if (shown is MainUiState.Error) "Couldn’t get the weather" else "Finding you…",
                snapshot = null,
                isCurrent = true,
                compact = editing,
                onClick = if (editing) null else ({ viewModel.jumpTo(CURRENT_PLACE_ID) }),
            )
        }
    }
    if (editing) {
        EditRow(
            leading = {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = "Can’t be removed",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailing = {},
            card = card,
        )
    } else {
        card()
    }
}

@Composable
private fun SavedPlaceCard(viewModel: MainViewModel, place: SavedPlace, now: Instant, compact: Boolean, onClick: (() -> Unit)?) {
    val page = remember(place.id) { viewModel.page(place.id) }
    val state = page?.state?.collectAsStateWithLifecycle()?.value
    val snapshot = (state as? MainUiState.Ready)?.snapshot
    val subtitle = when {
        snapshot != null -> formatClock(now, snapshot.place.zone)
        state is MainUiState.Error -> "Couldn’t get the weather"
        else -> place.region
    }
    WeatherCard(place.name, subtitle, snapshot, isCurrent = false, compact = compact, onClick = onClick)
}

/**
 * One place: name, local time, condition, temperature and high/low, on that place's sky.
 * [compact] is the shorter edit-mode card without the condition line.
 */
@Composable
internal fun WeatherCard(
    name: String,
    subtitle: String,
    snapshot: WeatherSnapshot?,
    isCurrent: Boolean,
    compact: Boolean,
    onClick: (() -> Unit)?,
) {
    val now = snapshot?.now
    val condition = now?.condition ?: com.iwankurnia.weather.model.Condition.CLOUDY
    val isDay = now?.isDay ?: true
    val ink = cardTint(condition, isDay).onSky
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 76.dp else 92.dp)
            .clip(shape)
            .background(skyGradient(condition, isDay).brush())
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show $name", role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    name,
                    color = ink,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) Icon(Icons.Rounded.NearMe, contentDescription = "My location", tint = ink, modifier = Modifier.size(15.dp))
            }
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = ink.copy(alpha = 0.9f), fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            if (!compact && now != null) {
                Row(
                    Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Image(painterResource(weatherIconRes(now.condition, now.isDay)), contentDescription = null, Modifier.size(20.dp))
                    Text(conditionLabel(now.condition, now.isDay), color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (snapshot != null && now != null) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                Text(
                    formatTemperature(now.temperatureC),
                    color = ink,
                    style = WeatherText.heroTemperature.copy(fontSize = if (compact) 34.sp else 44.sp, lineHeight = if (compact) 36.sp else 46.sp),
                )
                Text(
                    "H ${formatTemperature(snapshot.todayHighC)} L ${formatTemperature(snapshot.todayLowC)}",
                    color = ink.copy(alpha = 0.9f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** The neutral current-location card when location is off or refused. */
@Composable
private fun LocationOffCard(text: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .clip(shape)
            .background(scheme.surfaceContainerHigh)
            .border(1.5.dp, scheme.outline, shape)
            .clickable(onClickLabel = "Allow location", role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
                Text("My location", color = scheme.onSurface, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(text, color = scheme.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}

@Preview(widthDp = 360)
@Composable
private fun WeatherCardPreview() = WeatherTheme {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WeatherCard("Kebayoran Baru", "My location · 12:41", SampleData.dayPartlyCloudy, isCurrent = true, compact = false, onClick = {})
        WeatherCard("London", "05:41", SampleData.nightRain, isCurrent = false, compact = false, onClick = {})
        LocationOffCard("Location access off — tap to allow", onClick = {})
    }
}
