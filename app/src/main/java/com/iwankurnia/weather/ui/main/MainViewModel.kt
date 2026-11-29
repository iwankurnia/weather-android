package com.iwankurnia.weather.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iwankurnia.weather.data.CURRENT_PLACE_ID
import com.iwankurnia.weather.data.LoadResult
import com.iwankurnia.weather.data.PlaceSearch
import com.iwankurnia.weather.data.PlaceTarget
import com.iwankurnia.weather.data.PlacesState
import com.iwankurnia.weather.data.PlacesStore
import com.iwankurnia.weather.data.WeatherRepository
import com.iwankurnia.weather.data.source.GeoResult
import com.iwankurnia.weather.data.source.GeocodingClient
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives the main screen's pages (the current location, then each saved place) and the Places
 * screen's search and preview.
 *
 * [state] and [refreshing] are the current-location page, which keeps the location-permission
 * states; every page, that one included, is reached through [page]. Nothing loads until
 * [start] (or [refresh]) is called, so the caller can first decide between [showWelcome] (no
 * location permission yet) and a normal load.
 */
class MainViewModel(
    private val repo: WeatherRepository,
    private val places: PlacesStore = PlacesStore(file = null),
    private val placeSearch: PlaceSearch = PlaceSearch { null },
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    private val currentPage = PageController(PlaceTarget.Current, repo, viewModelScope, ::onWeather)
    private val savedPages = mutableMapOf<String, PageController>()

    /** The current-location page. */
    val state: StateFlow<MainUiState> = currentPage.state

    /** True while the current-location page refreshes over weather already on screen. */
    val refreshing: StateFlow<Boolean> = currentPage.refreshing

    private val locationAllowed = MutableStateFlow(true)

    /**
     * True while the current-location page shows weather without location access, which is
     * then the last known place's: the page shows the "Location access is off" banner.
     */
    val locationOff: StateFlow<Boolean> = combine(currentPage.state, locationAllowed, ::locationBannerFor)
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The saved places in order, and the place shown last. */
    val placesState: StateFlow<PlacesState> = places.state

    private val _startPage = MutableStateFlow<String?>(null)

    /** The page to open on, once [start] has read the saved places; null until then. */
    val startPage: StateFlow<String?> = _startPage.asStateFlow()

    /** The place just removed, with its position, while its Undo bar is showing. */
    data class RemovedPlace(val place: com.iwankurnia.weather.data.SavedPlace, val index: Int)

    private val _lastRemoved = MutableStateFlow<RemovedPlace?>(null)
    val lastRemoved: StateFlow<RemovedPlace?> = _lastRemoved.asStateFlow()

    private val _pendingJump = MutableStateFlow<String?>(null)

    /** A page the pager should move to (a Places card tapped, a place added); see [jumpHandled]. */
    val pendingJump: StateFlow<String?> = _pendingJump.asStateFlow()

    private val _widgetRedraws = MutableStateFlow(0)

    /** Bumped whenever the widgets should be redrawn: the shown place changed or got new weather. */
    val widgetRedraws: StateFlow<Int> = _widgetRedraws.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _search = MutableStateFlow<SearchUi>(SearchUi.Idle)
    val search: StateFlow<SearchUi> = _search.asStateFlow()

    private val _preview = MutableStateFlow<PreviewUi?>(null)

    /** The search result open in the preview sheet, with its weather. */
    val preview: StateFlow<PreviewUi?> = _preview.asStateFlow()

    private var started = false
    private var shownId: String? = null
    private var searchJob: Job? = null
    private var previewJob: Job? = null

    /**
     * Runs the launch flow once per ViewModel: a no-op after rotation, but runs again after
     * process death, when the activity gets a fresh ViewModel. Then picks the page to open on:
     * the one shown last, or the first saved place when location is refused.
     */
    fun start(hasLocation: Boolean, locationAsked: Boolean) {
        if (started) return
        started = true
        locationAllowed.value = hasLocation
        when {
            hasLocation -> refresh(force = false)
            locationAsked -> showLocationDenied()
            else -> showWelcome()
        }
        viewModelScope.launch {
            val saved = places.load()
            val last = saved.lastShown.takeIf { id -> saved.places.any { it.id == id } }
            _startPage.value = when {
                last != null -> last
                !hasLocation && locationAsked && saved.places.isNotEmpty() -> saved.places.first().id
                else -> CURRENT_PLACE_ID
            }
        }
    }

    /** The page for [placeId], or null when no such place is saved (any more). */
    fun page(placeId: String): PageController? {
        if (placeId == CURRENT_PLACE_ID) return currentPage
        savedPages[placeId]?.let { return it }
        val place = places.state.value.places.firstOrNull { it.id == placeId } ?: return null
        return PageController(place.target, repo, viewModelScope, ::onWeather).also {
            savedPages[placeId] = it
            it.showCached()
        }
    }

    /** Loads a page's weather; [force] skips the repository's five-minute shortcut. */
    fun refresh(force: Boolean, placeId: String = CURRENT_PLACE_ID) {
        page(placeId)?.refresh(force)
    }

    /**
     * A page settled on screen: remember it as the place shown last (the widgets follow it) and
     * load it unless its weather is still fresh.
     */
    fun onPageShown(placeId: String) {
        val page = page(placeId) ?: return
        shownId = placeId
        viewModelScope.launch {
            if (places.setLastShown(placeId)) redrawWidgets()
        }
        if (page.needsLoad(clock.instant())) page.refresh(force = false)
    }

    /** The activity's word on the location permission: at start, on return, after asking. */
    fun onLocationPermission(granted: Boolean) {
        locationAllowed.value = granted
    }

    /** Shows the first-launch explanation (location permission not asked yet). */
    fun showWelcome() = currentPage.showWelcome()

    /** Shows the location-refused screen after the permission dialog was declined. */
    fun showLocationDenied() = currentPage.showLocationDenied()

    /** Asks the pager to move to [placeId]'s page. */
    fun jumpTo(placeId: String) {
        _pendingJump.value = placeId
    }

    fun jumpHandled() {
        _pendingJump.value = null
    }

    fun removePlace(placeId: String) {
        if (placeId == CURRENT_PLACE_ID) return
        viewModelScope.launch {
            val saved = places.state.value.places
            val index = saved.indexOfFirst { it.id == placeId }
            if (index >= 0) _lastRemoved.value = RemovedPlace(saved[index], index)
            val wasShown = places.state.value.lastShown == placeId
            // The weather stays cached until the Undo bar is gone, so Undo restores the card as it was.
            places.remove(placeId, dropCache = false)
            savedPages.remove(placeId)
            if (shownId == placeId) shownId = null
            if (wasShown) redrawWidgets()
        }
    }

    /** Puts the last removed place back where it was. */
    fun undoRemove() {
        val removed = _lastRemoved.value ?: return
        _lastRemoved.value = null
        viewModelScope.launch { places.restore(removed.place, removed.index) }
    }

    /** The Undo bar went away without Undo. */
    fun forgetRemoved() {
        _lastRemoved.value = null
        viewModelScope.launch { places.pruneCache() }
    }

    fun reorderPlaces(orderedIds: List<String>) {
        viewModelScope.launch { places.reorder(orderedIds) }
    }

    /** Searches as the user types: after a short pause, and only from two characters. */
    fun onQueryChange(text: String) {
        _query.value = text
        searchJob?.cancel()
        val trimmed = text.trim()
        if (trimmed.length < GeocodingClient.MIN_QUERY_LENGTH) {
            _search.value = SearchUi.Idle
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _search.value = SearchUi.Searching
            val results = try {
                placeSearch.search(trimmed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _search.value = when {
                results == null -> SearchUi.Failed
                results.isEmpty() -> SearchUi.NoResults
                else -> SearchUi.Results(results)
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _query.value = ""
        _search.value = SearchUi.Idle
    }

    /** Opens the preview sheet for [result] and loads its weather under a new place id. */
    fun openPreview(result: GeoResult) {
        previewJob?.cancel()
        val id = UUID.randomUUID().toString()
        val target = PlaceTarget.Saved(id, result.name, result.latitude, result.longitude)
        _preview.value = PreviewUi(result, id, MainUiState.Loading)
        previewJob = viewModelScope.launch {
            val loaded = try {
                repo.load(target, forceRefresh = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoadResult.Failed(e.message ?: "Something went wrong")
            }
            val state = when (loaded) {
                is LoadResult.Fresh -> MainUiState.Ready(loaded.snapshot, staleSince = null)
                is LoadResult.Stale -> MainUiState.Ready(loaded.snapshot, staleSince = loaded.snapshot.fetchedAt)
                is LoadResult.Failed -> MainUiState.Error(loaded.message)
                // Not expected for a place with coordinates.
                is LoadResult.NoLocation -> MainUiState.Error("Couldn't get the weather for this place.")
            }
            _preview.update { shown -> if (shown?.placeId == id) shown.copy(state = state) else shown }
        }
    }

    /** Closes the preview without saving; its cached weather is dropped. */
    fun cancelPreview() {
        previewJob?.cancel()
        _preview.value = null
        viewModelScope.launch { places.pruneCache() }
    }

    /** Saves the previewed place at the end of the list and moves to its page. */
    fun addPreview() {
        val shown = _preview.value ?: return
        viewModelScope.launch {
            val r = shown.result
            val place = places.add(r.name, r.region, r.latitude, r.longitude, id = shown.placeId)
            // Already saved: the preview's weather is not needed.
            if (place.id != shown.placeId) places.pruneCache()
            _preview.value = null
            clearSearch()
            _pendingJump.value = place.id
        }
    }

    private fun onWeather(page: PageController) {
        val shown = shownId ?: places.state.value.lastShown
        if (page.id == shown) redrawWidgets()
    }

    private fun redrawWidgets() = _widgetRedraws.update { it + 1 }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

/**
 * Whether the current-location page shows the "Location access is off" banner: only over
 * weather, which without location access is the last known place's. The location screens
 * explain themselves.
 */
internal fun locationBannerFor(state: MainUiState, locationAllowed: Boolean): Boolean =
    state is MainUiState.Ready && !locationAllowed
