package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.data.PlaceSearch
import java.net.URLEncoder

/** One place found by the search. */
data class GeoResult(
    val name: String,
    /** Province or state, for example "West Java". */
    val admin1: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
    /** The line under the name, for example "West Java, Indonesia"; may be blank. */
    val region: String,
    /** True for an airport, which the results mark with a plane. */
    val isAirport: Boolean = false,
) {
    /** "Bandung · West Java, Indonesia". */
    val displayLine: String get() = if (region.isBlank()) name else "$name · $region"
}

/**
 * Place search over Open-Meteo's geocoding API (free, no key, worldwide).
 *
 * Null on any failure; an empty list when nothing matches, or for a query under two characters,
 * which is not sent.
 */
class GeocodingClient(private val fetch: TextFetcher = ::getText) : PlaceSearch {
    override suspend fun search(query: String): List<GeoResult>? {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY_LENGTH) return emptyList()
        val body = catchingOrNull { fetch(searchUrl(trimmed)) } ?: return null
        return GeocodingParser.parse(body)
    }

    companion object {
        const val MIN_QUERY_LENGTH = 2
        private const val BASE_URL = "https://geocoding-api.open-meteo.com/v1/search"

        /** The search URL for [name], percent-encoded (spaces as %20). */
        fun searchUrl(name: String): String {
            val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
            return "$BASE_URL?name=$encoded&count=10&language=en&format=json"
        }
    }
}

/** Parses the geocoding response; null when it is not one (an error object or not JSON). */
internal object GeocodingParser {
    private data class Raw(
        val name: String,
        val admin1: String?,
        val admin2: String?,
        val country: String?,
        val latitude: Double,
        val longitude: Double,
        val isAirport: Boolean,
    ) {
        val baseRegion: String get() = listOfNotNull(admin1, country).filter { it.isNotBlank() }.joinToString(", ")
    }

    fun parse(body: String): List<GeoResult>? {
        val root = catchingOrNull { sourceJson.parseToJsonElement(body) }.asObject() ?: return null
        if (root["error"].text() == "true") return null
        val items = root["results"].asArray() ?: return emptyList()
        val raws = items.mapNotNull { element ->
            val item = element.asObject() ?: return@mapNotNull null
            val name = item["name"].text()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val lat = item["latitude"].number()?.takeIf { it in -90.0..90.0 } ?: return@mapNotNull null
            val lon = item["longitude"].number()?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null
            Raw(
                name = name,
                admin1 = item["admin1"].text()?.trim(),
                admin2 = item["admin2"].text()?.trim(),
                country = item["country"].text()?.trim(),
                latitude = lat,
                longitude = lon,
                isAirport = item["feature_code"].text() == "AIRP",
            )
        }
        // The first of several places with the same name and line keeps the short line; the
        // others add their district (admin2) so they can be told apart.
        val seen = mutableSetOf<String>()
        return raws.map { raw ->
            val line = raw.baseRegion
            val first = seen.add("${raw.name}|$line")
            val district = raw.admin2?.takeIf { it.isNotBlank() && it != raw.name }
            val region = if (first || district == null) line else listOf(district, line).filter { it.isNotBlank() }.joinToString(", ")
            GeoResult(raw.name, raw.admin1, raw.country, raw.latitude, raw.longitude, region, raw.isAirport)
        }
    }
}
