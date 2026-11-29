package com.iwankurnia.weather.data

import com.iwankurnia.weather.data.source.GeoResult
import com.iwankurnia.weather.data.source.MetarReport
import com.iwankurnia.weather.data.source.OpenMeteoForecast
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.WeatherSnapshot

/** Throws on any network or parse failure. */
interface OpenMeteoClient {
    suspend fun forecast(lat: Double, lon: Double): OpenMeteoForecast
}

/** The nearest airport report; null on any failure or when no station is close enough. */
interface ObservationClient {
    suspend fun nearest(lat: Double, lon: Double): MetarReport?
}

/** Station-based air quality; null on any failure or when no token is configured. */
interface AirClient {
    suspend fun nearest(lat: Double, lon: Double): AirQuality?
}

data class GeoPoint(val latitude: Double, val longitude: Double)

interface LocationSource {
    /** Null when permission is missing or no fix is available. */
    suspend fun current(): GeoPoint?
}

/** Finds places by name for the Places screen. Null on any failure, empty when nothing matches. */
fun interface PlaceSearch {
    suspend fun search(query: String): List<GeoResult>?
}

interface AreaNamer {
    suspend fun name(lat: Double, lon: Double): String?
}

/** Which place to load: wherever the phone is, or a place the user saved. */
sealed interface PlaceTarget {
    /** Identifies the place's cached snapshot. */
    val key: String

    data object Current : PlaceTarget {
        override val key = "current"
    }

    data class Saved(val id: String, val name: String, val latitude: Double, val longitude: Double) : PlaceTarget {
        override val key get() = "saved:$id"
    }
}

sealed interface LoadResult {
    data class Fresh(val snapshot: WeatherSnapshot) : LoadResult

    /** Last good snapshot when a refresh failed; the UI shows the offline banner. */
    data class Stale(val snapshot: WeatherSnapshot, val reason: String) : LoadResult

    data class NoLocation(val permissionDenied: Boolean) : LoadResult

    data class Failed(val message: String) : LoadResult
}

interface WeatherRepository {
    suspend fun load(target: PlaceTarget = PlaceTarget.Current, forceRefresh: Boolean): LoadResult

    suspend fun cached(target: PlaceTarget = PlaceTarget.Current): WeatherSnapshot?
}
