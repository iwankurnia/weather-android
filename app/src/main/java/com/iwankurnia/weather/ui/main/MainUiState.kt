package com.iwankurnia.weather.ui.main

import com.iwankurnia.weather.data.source.GeoResult
import com.iwankurnia.weather.model.WeatherSnapshot
import java.time.Instant

/** Everything one page of the main screen can show. */
sealed interface MainUiState {
    /** First fetch in progress, nothing to show yet. */
    data object Loading : MainUiState

    /** First launch: explain why location is needed before asking for it. */
    data object Welcome : MainUiState

    /** Location permission was refused. */
    data object LocationDenied : MainUiState

    /** Location is allowed but there is no fix, for example with location services off. */
    data object LocationUnavailable : MainUiState

    /** The first fetch failed and nothing is cached. */
    data class Error(val message: String) : MainUiState

    /** Weather to show; [staleSince] is set when it is an old snapshot shown offline. */
    data class Ready(val snapshot: WeatherSnapshot, val staleSince: Instant?) : MainUiState
}

/** The place search on the Places screen. */
sealed interface SearchUi {
    /** Nothing typed yet, or under two characters. */
    data object Idle : SearchUi

    data object Searching : SearchUi

    data class Results(val results: List<GeoResult>) : SearchUi

    data object NoResults : SearchUi

    /** The search service couldn't be reached. */
    data object Failed : SearchUi
}

/**
 * A search result opened in the preview sheet. [placeId] is the id its weather was loaded
 * under; Add keeps it, so the cached weather carries over to the new page.
 */
data class PreviewUi(val result: GeoResult, val placeId: String, val state: MainUiState)
