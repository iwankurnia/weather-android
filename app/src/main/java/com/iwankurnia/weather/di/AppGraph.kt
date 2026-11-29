package com.iwankurnia.weather.di

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import com.iwankurnia.weather.data.DefaultWeatherRepository
import com.iwankurnia.weather.data.PlaceSearch
import com.iwankurnia.weather.data.PlacesStore
import com.iwankurnia.weather.data.SnapshotCache
import com.iwankurnia.weather.data.WeatherRepository
import com.iwankurnia.weather.data.source.GeocodingClient
import com.iwankurnia.weather.data.source.MetarHttpClient
import com.iwankurnia.weather.data.source.OpenMeteoHttpClient
import com.iwankurnia.weather.data.source.WaqiHttpClient
import com.iwankurnia.weather.data.source.location.FusedLocationSource
import com.iwankurnia.weather.data.source.location.GeocoderAreaNamer
import com.iwankurnia.weather.domain.SnapshotMerger
import java.time.Clock

/**
 * Hand-wired object graph: one repository, one cache and one places store for the app, the
 * widgets and the worker.
 */
class AppGraph(context: Context) {
    private val app = context.applicationContext

    val snapshotCache: SnapshotCache = SnapshotCache.inFilesDir(app)

    val placesStore: PlacesStore = PlacesStore.inFilesDir(app, snapshotCache)

    val placeSearch: PlaceSearch = GeocodingClient()

    val weatherRepository: WeatherRepository = DefaultWeatherRepository(
        location = FusedLocationSource(app),
        areaNamer = GeocoderAreaNamer(app),
        openMeteo = OpenMeteoHttpClient(),
        observations = MetarHttpClient(),
        air = WaqiHttpClient(),
        cache = snapshotCache,
        merge = SnapshotMerger::merge,
        clock = Clock.systemDefaultZone(),
        hasLocationPermission = { hasLocationPermission(app) },
    )
}

/** Coarse or fine location is enough; the repository only needs to know whether either was granted. */
private fun hasLocationPermission(context: Context): Boolean =
    listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }
