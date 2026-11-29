package com.iwankurnia.weather.data

import com.iwankurnia.weather.data.source.MetarReport
import com.iwankurnia.weather.data.source.OpenMeteoForecast
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Place
import com.iwankurnia.weather.model.WeatherSnapshot
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Builds a snapshot from the sources; `SnapshotMerger::merge` in the app. */
typealias SnapshotMerge = (
    place: Place,
    om: OpenMeteoForecast,
    metar: MetarReport?,
    air: AirQuality?,
    fetchedAt: Instant,
) -> WeatherSnapshot

/**
 * Adds location, caching and fallbacks around the source clients, per [PlaceTarget].
 *
 * - Open-Meteo is required; when it fails the place's last snapshot comes back as
 *   [LoadResult.Stale], or [LoadResult.Failed] when there is none.
 * - The airport report and the air-quality station are optional; either failing, or taking
 *   longer than [OPTIONAL_TIMEOUT_MS], just leaves it out.
 * - For [PlaceTarget.Current] with no location fix (permission refused, no background access, or
 *   no fix yet) the last cached place is used; with neither, [LoadResult.NoLocation], saying
 *   whether permission is the reason. A saved place always has its coordinates.
 * - The area name is the phone's address lookup for the current location, and the saved name
 *   for a saved place. The time zone is the one Open-Meteo picked for the coordinates.
 * - `forceRefresh = false` returns a snapshot under five minutes old without fetching, so the
 *   app and a widget refresh landing together don't fetch twice.
 * - Everything runs on [dispatcher], so parsing and merging stay off the main thread.
 */
class DefaultWeatherRepository(
    private val location: LocationSource,
    private val areaNamer: AreaNamer,
    private val openMeteo: OpenMeteoClient,
    private val observations: ObservationClient,
    private val air: AirClient,
    private val cache: SnapshotCache,
    private val merge: SnapshotMerge,
    private val clock: Clock,
    private val hasLocationPermission: () -> Boolean,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : WeatherRepository {

    private val mutex = Mutex()

    /**
     * The last airport report fetched, reused when a later fetch misses it (slow or failed): the
     * reports only change every half hour, and dropping it would flip "now" between the station
     * and the models. The merger still checks it is fresh and close enough.
     */
    @Volatile
    private var lastReport: MetarReport? = null

    override suspend fun cached(target: PlaceTarget): WeatherSnapshot? =
        withContext(dispatcher) { cache.snapshot(target.key) }

    override suspend fun load(target: PlaceTarget, forceRefresh: Boolean): LoadResult = withContext(dispatcher) {
        mutex.withLock {
            val previous = cache.snapshot(target.key)
            if (!forceRefresh && previous != null && isWithin(previous.fetchedAt, RECENT)) {
                return@withLock LoadResult.Fresh(previous)
            }

            val point = when (target) {
                is PlaceTarget.Saved -> GeoPoint(target.latitude, target.longitude)
                PlaceTarget.Current -> attempt { location.current() }
                    ?: previous?.place?.let { GeoPoint(it.latitude, it.longitude) }
                    ?: return@withLock LoadResult.NoLocation(permissionDenied = !hasLocationPermission())
            }

            try {
                LoadResult.Fresh(fetch(target, point))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (previous != null) {
                    LoadResult.Stale(previous, "Couldn't refresh the forecast")
                } else {
                    LoadResult.Failed("Couldn't reach the weather service. Check your connection and try again.")
                }
            }
        }
    }

    private suspend fun fetch(target: PlaceTarget, point: GeoPoint): WeatherSnapshot = coroutineScope {
        val lat = point.latitude
        val lon = point.longitude

        val om = async { openMeteo.forecast(lat, lon) }
        val metar = async { withTimeoutOrNull(OPTIONAL_TIMEOUT_MS) { attempt { observations.nearest(lat, lon) } } }
        val station = async { withTimeoutOrNull(OPTIONAL_TIMEOUT_MS) { attempt { air.nearest(lat, lon) } } }
        val name = async {
            when (target) {
                is PlaceTarget.Saved -> target.name
                PlaceTarget.Current -> attempt { areaNamer.name(lat, lon) }
            }
        }

        val forecast = om.await()
        val areaName = name.await()?.takeIf { it.isNotBlank() } ?: FALLBACK_AREA_NAME
        val place = Place(areaName, lat, lon, forecast.zoneId)
        val report = metar.await()?.also { lastReport = it } ?: lastReport?.takeIf { it.isNear(lat, lon) }
        val snapshot = merge(place, forecast, report, station.await(), clock.instant())
        attempt { cache.save(target.key, snapshot) }
        snapshot
    }

    /** Within [METAR_MAX_KM] of the point, so a report kept from one place is never used for another. */
    private fun MetarReport.isNear(lat: Double, lon: Double): Boolean =
        com.iwankurnia.weather.data.source.MetarParser.distanceKm(lat, lon, latitude, longitude) <= com.iwankurnia.weather.domain.METAR_MAX_KM

    /** True when [since] is in the past by less than [limit]; a clock that went backwards fails. */
    private fun isWithin(since: Instant, limit: Duration): Boolean {
        val age = Duration.between(since, clock.instant())
        return !age.isNegative && age < limit
    }

    /** Runs [block], turning any failure except cancellation into null. */
    private inline fun <T> attempt(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        val RECENT: Duration = Duration.ofMinutes(5)
        const val OPTIONAL_TIMEOUT_MS = 6_000L
        const val FALLBACK_AREA_NAME = "Your location"
    }
}
