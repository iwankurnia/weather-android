package com.iwankurnia.weather.ui.main

import com.iwankurnia.weather.data.CURRENT_PLACE_ID
import com.iwankurnia.weather.data.LoadResult
import com.iwankurnia.weather.data.PlaceTarget
import com.iwankurnia.weather.data.WeatherRepository
import com.iwankurnia.weather.model.WeatherSnapshot
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The state of one page of the main screen: the current location or one saved place.
 * [onWeather] runs after each load that produced weather, so the widgets can be redrawn.
 */
class PageController internal constructor(
    val target: PlaceTarget,
    private val repo: WeatherRepository,
    private val scope: CoroutineScope,
    private val onWeather: (PageController) -> Unit = {},
) {
    /** [CURRENT_PLACE_ID] or the saved place's id. */
    val id: String = when (target) {
        PlaceTarget.Current -> CURRENT_PLACE_ID
        is PlaceTarget.Saved -> target.id
    }

    private val _state = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private val _refreshing = MutableStateFlow(false)

    /** True while a refresh runs on top of weather already on screen (pull to refresh). */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private var job: Job? = null

    /**
     * Loads the weather; [force] skips any freshness shortcuts in the repository. With no weather
     * on screen, the cached snapshot (if any) is shown first while refreshing; it is only marked
     * as old (offline banner) if the refresh then fails.
     */
    fun refresh(force: Boolean) {
        if (job?.isActive == true) return
        val before = _state.value
        val shown = before as? MainUiState.Ready
        if (shown != null) _refreshing.value = true else _state.value = MainUiState.Loading
        // From a location screen, keep the spinner rather than flash weather it may take away.
        val showCache = shown == null &&
            before !is MainUiState.LocationDenied && before !is MainUiState.LocationUnavailable
        job = scope.launch {
            var base = shown
            if (showCache) {
                base = cachedSnapshot()?.let { MainUiState.Ready(it, staleSince = null) }
                if (base != null) {
                    _state.value = base
                    _refreshing.value = true
                }
            }
            val result = try {
                repo.load(target, forceRefresh = force)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoadResult.Failed(e.message ?: "Something went wrong")
            }
            _state.value = map(result, base)
            _refreshing.value = false
            if (result is LoadResult.Fresh || result is LoadResult.Stale) onWeather(this@PageController)
        }
    }

    /**
     * Shows the cached snapshot on a page that has nothing yet and is not loading, so a Places
     * card or a page swiped into view has weather straight away. Does not fetch.
     */
    fun showCached() {
        if (_state.value != MainUiState.Loading || job?.isActive == true) return
        scope.launch {
            val cached = cachedSnapshot() ?: return@launch
            if (_state.value == MainUiState.Loading) _state.value = MainUiState.Ready(cached, staleSince = null)
        }
    }

    /**
     * True when the page should load as it comes into view: nothing shown yet, an error, or
     * weather that is old or offline. False while loading, and on the location screens, which
     * wait for the user.
     */
    fun needsLoad(now: Instant): Boolean {
        if (job?.isActive == true) return false
        return when (val shown = _state.value) {
            is MainUiState.Ready -> {
                val age = Duration.between(shown.snapshot.fetchedAt, now)
                shown.staleSince != null || age.isNegative || age >= FRESH_FOR
            }
            MainUiState.Loading, is MainUiState.Error -> true
            MainUiState.Welcome, MainUiState.LocationDenied, MainUiState.LocationUnavailable -> false
        }
    }

    /** Shows the first-launch explanation (location permission not asked yet). */
    fun showWelcome() {
        _state.value = MainUiState.Welcome
    }

    /** Shows the location-refused screen after the permission dialog was declined. */
    fun showLocationDenied() {
        _state.value = MainUiState.LocationDenied
    }

    private suspend fun cachedSnapshot(): WeatherSnapshot? = try {
        repo.cached(target)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun map(result: LoadResult, shown: MainUiState.Ready?): MainUiState = when (result) {
        is LoadResult.Fresh -> MainUiState.Ready(result.snapshot, staleSince = null)
        is LoadResult.Stale -> MainUiState.Ready(result.snapshot, staleSince = result.snapshot.fetchedAt)
        // Not denied means granted but no fix, for example with location services off.
        is LoadResult.NoLocation ->
            if (result.permissionDenied) MainUiState.LocationDenied else MainUiState.LocationUnavailable
        // Never blank the screen: keep what is shown and mark it as old.
        is LoadResult.Failed ->
            shown?.let { MainUiState.Ready(it.snapshot, staleSince = it.snapshot.fetchedAt) }
                ?: MainUiState.Error(result.message)
    }

    private companion object {
        /** Matches the repository's five-minute shortcut. */
        val FRESH_FOR: Duration = Duration.ofMinutes(5)
    }
}
