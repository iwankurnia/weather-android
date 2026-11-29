package com.iwankurnia.weather.data.source

import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Parses aviationweather.gov's METAR JSON (`/api/data/metar?format=json`). */
object MetarParser {
    private const val KNOT_KMH = 1.852
    private const val MILE_KM = 1.609344

    /**
     * The latest report of the station nearest to [lat], [lon] within [maxKm], or null.
     * Reports without a temperature or time are skipped; an unreadable body gives null.
     */
    fun nearest(json: String, lat: Double, lon: Double, maxKm: Double): MetarReport? = catchingOrNull {
        sourceJson.parseToJsonElement(json).asArray()
            ?.mapNotNull { it.asObject()?.let { obj -> parseOne(obj, lat, lon) } }
            ?.filter { it.distanceKm <= maxKm }
            ?.sortedWith(compareBy<MetarReport> { it.distanceKm }.thenByDescending { it.observedAt })
            ?.firstOrNull()
    }

    private fun parseOne(o: kotlinx.serialization.json.JsonObject, lat: Double, lon: Double): MetarReport? {
        val stationLat = o["lat"].number() ?: return null
        val stationLon = o["lon"].number() ?: return null
        val visibilityKm = visibilityMiles(o["visib"].text())?.times(MILE_KM)
        val wdir = o["wdir"].text()
        return MetarReport(
            stationId = o["icaoId"].text() ?: return null,
            stationName = o["name"].text(),
            latitude = stationLat,
            longitude = stationLon,
            observedAt = Instant.ofEpochSecond(o["obsTime"].number()?.toLong() ?: return null),
            temperatureC = o["temp"].number() ?: return null,
            dewPointC = o["dewp"].number(),
            windFromDeg = wdir?.toDoubleOrNull()?.let { Math.round(it).toInt() }?.takeIf { it in 0..360 }?.mod(360),
            windKmh = o["wspd"].number()?.times(KNOT_KMH),
            gustKmh = o["wgst"].number()?.times(KNOT_KMH),
            visibilityKm = visibilityKm,
            condition = metarCondition(o["wxString"].text(), o["cover"].text(), visibilityKm),
            distanceKm = distanceKm(lat, lon, stationLat, stationLon),
        )
    }

    /** "6+" and "10+" mean "at least"; take the number. */
    private fun visibilityMiles(raw: String?): Double? = raw?.trim()?.trimEnd('+')?.toDoubleOrNull()

    /** Great-circle distance (haversine). */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(a))
    }
}
