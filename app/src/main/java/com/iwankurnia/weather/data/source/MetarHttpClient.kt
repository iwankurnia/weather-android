package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.data.ObservationClient
import com.iwankurnia.weather.domain.METAR_MAX_KM
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max

/**
 * The latest airport report (METAR) near a point, from NOAA's Aviation Weather Center
 * (free, no key, worldwide). Null on any failure or when no station is close enough.
 */
class MetarHttpClient(private val fetch: TextFetcher = ::getText) : ObservationClient {
    override suspend fun nearest(lat: Double, lon: Double): MetarReport? {
        // A box a little wider than the search radius; longitude degrees shrink towards the poles.
        val dLat = METAR_MAX_KM / 111.0 * 1.2
        val dLon = dLat / max(cos(Math.toRadians(lat)), 0.2)
        val bbox = listOf(lat - dLat, lon - dLon, lat + dLat, lon + dLon)
            .joinToString(",") { String.format(Locale.ROOT, "%.3f", it) }
        val body = catchingOrNull { fetch("$BASE_URL?bbox=$bbox&format=json&hours=2") } ?: return null
        return MetarParser.nearest(body, lat, lon, METAR_MAX_KM)
    }

    private companion object {
        const val BASE_URL = "https://aviationweather.gov/api/data/metar"
    }
}
