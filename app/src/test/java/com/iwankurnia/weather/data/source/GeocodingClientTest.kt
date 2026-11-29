package com.iwankurnia.weather.data.source

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeocodingClientTest {

    @Test
    fun parse_bandungResponse() {
        val results = requireNotNull(GeocodingParser.parse(fixture("geocoding_bandung.json")))

        assertEquals(10, results.size)
        val top = results.first()
        assertEquals("Bandung", top.name)
        assertEquals("West Java", top.admin1)
        assertEquals("Indonesia", top.country)
        assertEquals(-6.92222, top.latitude, 1e-6)
        assertEquals(107.60694, top.longitude, 1e-6)
        assertEquals("West Java, Indonesia", top.region)
        assertEquals("Bandung · West Java, Indonesia", top.displayLine)
        assertFalse(top.isAirport)
    }

    @Test
    fun parse_namesTheDistrictOfLaterPlacesWithTheSameLine() {
        val results = requireNotNull(GeocodingParser.parse(fixture("geocoding_bandung.json")))

        // The fourth result is another Bandung in West Java; its district tells the two apart.
        assertEquals("Bandung · Kota Tasikmalaya, West Java, Indonesia", results[3].displayLine)
        // The first Bandung in East Java keeps the short line.
        assertEquals("Bandung · East Java, Indonesia", results[1].displayLine)
        assertEquals("Bandung · Kabupaten Malang, East Java, Indonesia", results[2].displayLine)
    }

    @Test
    fun parse_marksAirportsAndSkipsBrokenEntries() {
        val body = """{"results":[
            {"name":"Husein Sastranegara Airport","latitude":-6.9006,"longitude":107.5763,"feature_code":"AIRP",
             "admin1":"West Java","country":"Indonesia"},
            {"name":"No coordinates"},
            {"name":"Somewhere","latitude":1.5,"longitude":2.5}
        ]}"""

        val results = requireNotNull(GeocodingParser.parse(body))

        assertEquals(2, results.size)
        assertTrue(results[0].isAirport)
        assertEquals("Somewhere", results[1].displayLine)
        assertEquals("", results[1].region)
    }

    @Test
    fun parse_noResultsIsEmptyAndFailuresAreNull() {
        assertEquals(emptyList<GeoResult>(), GeocodingParser.parse("""{"generationtime_ms":0.13}"""))
        assertNull(GeocodingParser.parse("""{"error":true,"reason":"Parameter count must be between 1 and 100."}"""))
        assertNull(GeocodingParser.parse("<html>oops</html>"))
    }

    @Test
    fun client_requestsSearchUrl() = runTest {
        val requested = mutableListOf<String>()
        val client = GeocodingClient { url -> requested += url; fixture("geocoding_bandung.json") }

        val results = client.search("  Bandung ")

        assertEquals(10, results?.size)
        assertEquals(
            listOf("https://geocoding-api.open-meteo.com/v1/search?name=Bandung&count=10&language=en&format=json"),
            requested,
        )
    }

    @Test
    fun client_encodesTheQuery() {
        assertEquals(
            "https://geocoding-api.open-meteo.com/v1/search?name=S%C3%A3o%20Paulo%20%26%20co&count=10&language=en&format=json",
            GeocodingClient.searchUrl("São Paulo & co"),
        )
    }

    @Test
    fun client_failureIsNullAndShortQueriesAreNotSent() = runTest {
        val requested = mutableListOf<String>()
        assertNull(GeocodingClient { throw java.io.IOException("offline") }.search("Bandung"))

        val client = GeocodingClient { url -> requested += url; "{}" }
        assertEquals(emptyList<GeoResult>(), client.search(" B "))
        assertTrue(requested.isEmpty())
    }
}
