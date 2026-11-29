package com.iwankurnia.weather.data

import com.iwankurnia.weather.data.source.MetarReport
import com.iwankurnia.weather.data.source.OpenMeteoForecast
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.Place
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.model.WeatherSnapshot
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DefaultWeatherRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val here = GeoPoint(-6.1620, 106.8562)
    private val omForecast = OpenMeteoForecast("Asia/Jakarta", emptyList(), emptyList(), modelledUsAqi = 163)
    private val station = AirQuality(156, "Jakarta Selatan", "Ministry of Environment", modelled = false)
    private val report = MetarReport(
        "WIHH", "Jakarta/Halim", -6.27, 106.89, Instant.parse("2026-11-01T05:30:00Z"), 33.0, 25.0,
        200, 7.4, null, 8.0, Condition.CLOUDY, 12.0,
    )
    private val bandung = PlaceTarget.Saved("b1", "Bandung", -6.9175, 107.6191)

    private lateinit var clock: MutableClock
    private lateinit var location: FakeLocation
    private lateinit var namer: FakeNamer
    private lateinit var openMeteo: FakeOpenMeteo
    private lateinit var metar: FakeObservations
    private lateinit var air: FakeAir
    private lateinit var cache: SnapshotCache
    private lateinit var merge: RecordingMerge
    private var permissionGranted = true

    @Before
    fun setUp() {
        clock = MutableClock(Instant.parse("2026-11-01T05:40:00Z"))
        location = FakeLocation(here)
        namer = FakeNamer("Kemayoran")
        openMeteo = FakeOpenMeteo(omForecast)
        metar = FakeObservations(report)
        air = FakeAir(station)
        cache = SnapshotCache(File(tmp.root, "cache.json"))
        merge = RecordingMerge()
    }

    /** Runs on the test scheduler by default, so delays and timeouts use virtual time. */
    private fun TestScope.repository(
        dispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ) = DefaultWeatherRepository(
        location = location,
        areaNamer = namer,
        openMeteo = openMeteo,
        observations = metar,
        air = air,
        cache = cache,
        merge = merge::invoke,
        clock = clock,
        hasLocationPermission = { permissionGranted },
        dispatcher = dispatcher,
    )

    @Test
    fun repository_currentLocation_mergesEverySource() = runTest {
        val result = repository().load(forceRefresh = true)

        assertTrue(result is LoadResult.Fresh)
        val snapshot = (result as LoadResult.Fresh).snapshot
        assertEquals(Place("Kemayoran", here.latitude, here.longitude, "Asia/Jakarta"), merge.last.place)
        assertSame(omForecast, merge.last.om)
        assertSame(report, merge.last.metar)
        assertEquals(station, merge.last.air)
        assertEquals(clock.instant(), merge.last.fetchedAt)
        assertEquals(listOf(here), metar.calls)
        assertEquals(snapshot, cache.snapshot())
    }

    @Test
    fun repository_timeZoneComesFromOpenMeteo() = runTest {
        openMeteo.forecast = omForecast.copy(zoneId = "Asia/Tokyo")
        location.point = GeoPoint(35.6895, 139.6917)
        namer.result = "Shinjuku"

        repository().load(forceRefresh = true)

        assertEquals("Asia/Tokyo", merge.last.place.zoneId)
        assertEquals("Shinjuku", merge.last.place.areaName)
    }

    @Test
    fun repository_savedPlace_usesItsCoordinatesAndNameAndOwnCache() = runTest {
        location.point = null
        namer.result = "Should not be used"

        val result = repository().load(bandung, forceRefresh = true)

        assertTrue(result is LoadResult.Fresh)
        assertEquals(Place("Bandung", -6.9175, 107.6191, "Asia/Jakarta"), merge.last.place)
        assertEquals(listOf(GeoPoint(-6.9175, 107.6191)), metar.calls)
        assertEquals((result as LoadResult.Fresh).snapshot, cache.snapshot(bandung.key))
        assertNull(cache.snapshot())
        assertEquals(result.snapshot, repository().cached(bandung))
    }

    @Test
    fun repository_stationOrAirFailing_isLeftOut() = runTest {
        metar.failure = IOException("AWC down")
        air.result = null

        val result = repository().load(forceRefresh = true)

        assertTrue(result is LoadResult.Fresh)
        assertNull(merge.last.metar)
        assertNull(merge.last.air)
    }

    @Test
    fun repository_slowStation_isLeftOutAfter6Seconds() = runTest {
        metar.delayMillis = 30_000

        val result = repository().load(forceRefresh = true)

        assertTrue(result is LoadResult.Fresh)
        assertNull(merge.last.metar)
        assertTrue("took ${currentTime} ms", currentTime in 6_000..7_000)
    }

    @Test
    fun repository_offlineWithCache_returnsStale() = runTest {
        val repo = repository()
        repo.load(forceRefresh = true)
        openMeteo.failure = IOException("offline")
        clock.advance(Duration.ofMinutes(30))

        val result = repo.load(forceRefresh = true)

        assertTrue(result is LoadResult.Stale)
        assertEquals(cache.snapshot(), (result as LoadResult.Stale).snapshot)
    }

    @Test
    fun repository_firstFetchFails_returnsError() = runTest {
        openMeteo.failure = IOException("offline")
        assertTrue(repository().load(forceRefresh = true) is LoadResult.Failed)
    }

    @Test
    fun repository_mergeThrows_returnsError() = runTest {
        merge.failure = IllegalArgumentException("No forecast hours to merge")
        assertTrue(repository().load(forceRefresh = true) is LoadResult.Failed)
    }

    @Test
    fun repository_noPermission_returnsNoLocation() = runTest {
        location.point = null
        permissionGranted = false

        assertEquals(LoadResult.NoLocation(permissionDenied = true), repository().load(forceRefresh = true))
        assertEquals(0, openMeteo.calls)
    }

    @Test
    fun repository_permissionButNoFix_returnsNoLocationNotDenied() = runTest {
        location.point = null
        assertEquals(LoadResult.NoLocation(permissionDenied = false), repository().load(forceRefresh = true))
    }

    @Test
    fun repository_noLocationWithCache_usesCachedPlace() = runTest {
        val repo = repository()
        repo.load(forceRefresh = true)
        location.failure = SecurityException("no background access")
        clock.advance(Duration.ofMinutes(30))

        val result = repo.load(forceRefresh = true)

        assertTrue(result is LoadResult.Fresh)
        assertEquals(here.latitude, merge.last.place.latitude, 1e-9)
    }

    @Test
    fun repository_areaName_fallsBackToGeneric() = runTest {
        namer.result = "  "
        repository().load(forceRefresh = true)
        assertEquals("Your location", merge.last.place.areaName)
    }

    @Test
    fun repository_notForced_reusesRecentSnapshot() = runTest {
        val repo = repository()
        repo.load(forceRefresh = true)
        clock.advance(Duration.ofMinutes(4))

        repo.load(forceRefresh = false)
        assertEquals(1, openMeteo.calls)

        clock.advance(Duration.ofMinutes(2))
        repo.load(forceRefresh = false)
        assertEquals(2, openMeteo.calls)
    }

    @Test
    fun repository_cached_returnsLastSnapshot() = runTest {
        val repo = repository()
        assertNull(repo.cached())
        val fresh = repo.load(forceRefresh = true) as LoadResult.Fresh
        assertEquals(fresh.snapshot, repo.cached())
    }

    @Test
    fun repository_mergesOnGivenDispatcher() = runTest {
        val executor = Executors.newSingleThreadExecutor { Thread(it, "weather-worker") }
        try {
            repository(executor.asCoroutineDispatcher()).load(forceRefresh = true)
            assertEquals("weather-worker", merge.thread)
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun repository_reusesTheLastAirportReportWhenAFetchMissesIt() = runTest {
        val repo = repository()
        repo.load(forceRefresh = true)
        assertSame(report, merge.last.metar)

        metar.result = null
        clock.advance(Duration.ofMinutes(10))
        repo.load(forceRefresh = true)
        assertSame(report, merge.last.metar)

        // Not for a place far from the station.
        repo.load(bandung, forceRefresh = true)
        assertNull(merge.last.metar)
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        fun advance(by: Duration) {
            now = now.plus(by)
        }
    }

    private class FakeLocation(var point: GeoPoint?) : LocationSource {
        var failure: Exception? = null
        override suspend fun current(): GeoPoint? {
            failure?.let { throw it }
            return point
        }
    }

    private class FakeNamer(var result: String?) : AreaNamer {
        override suspend fun name(lat: Double, lon: Double): String? = result
    }

    private class FakeOpenMeteo(var forecast: OpenMeteoForecast) : OpenMeteoClient {
        var calls = 0
        var failure: Exception? = null
        override suspend fun forecast(lat: Double, lon: Double): OpenMeteoForecast {
            calls++
            failure?.let { throw it }
            return forecast
        }
    }

    private class FakeObservations(var result: MetarReport?) : ObservationClient {
        val calls = mutableListOf<GeoPoint>()
        var failure: Exception? = null
        var delayMillis = 0L
        override suspend fun nearest(lat: Double, lon: Double): MetarReport? {
            calls += GeoPoint(lat, lon)
            if (delayMillis > 0) delay(delayMillis)
            failure?.let { throw it }
            return result
        }
    }

    private class FakeAir(var result: AirQuality?) : AirClient {
        override suspend fun nearest(lat: Double, lon: Double): AirQuality? = result
    }

    private data class MergeCall(
        val place: Place,
        val om: OpenMeteoForecast,
        val metar: MetarReport?,
        val air: AirQuality?,
        val fetchedAt: Instant,
    )

    /** Stands in for SnapshotMerger: records its inputs and builds a snapshot from the sample. */
    private class RecordingMerge {
        val calls = mutableListOf<MergeCall>()
        val last get() = calls.last()
        var failure: Exception? = null

        /** The thread of the last merge. */
        var thread: String? = null

        fun invoke(
            place: Place,
            om: OpenMeteoForecast,
            metar: MetarReport?,
            air: AirQuality?,
            fetchedAt: Instant,
        ): WeatherSnapshot {
            calls += MergeCall(place, om, metar, air, fetchedAt)
            thread = Thread.currentThread().name
            failure?.let { throw it }
            return SampleData.dayPartlyCloudy.copy(place = place, air = air, fetchedAt = fetchedAt)
        }
    }
}
