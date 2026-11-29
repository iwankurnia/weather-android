package com.iwankurnia.weather.data.source

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpClientsTest {
    @Test
    fun waqi_blankToken_returnsNullWithoutRequest() = runTest {
        val requested = mutableListOf<String>()
        val client = WaqiHttpClient(token = "  ") { url -> requested += url; fixture("waqi_geo_ok.json") }

        assertNull(client.nearest(-6.2297, 106.7997))
        assertTrue(requested.isEmpty())
    }

    @Test
    fun waqi_requestsGeoFeedWithToken() = runTest {
        val requested = mutableListOf<String>()
        val client = WaqiHttpClient(token = "abc") { url -> requested += url; fixture("waqi_geo_ok.json") }

        val air = client.nearest(-6.2297, 106.7997)

        assertEquals(158, air?.usAqi)
        assertEquals(listOf("https://api.waqi.info/feed/geo:-6.2297;106.7997/?token=abc"), requested)
    }

    @Test
    fun waqi_networkFailure_returnsNull() = runTest {
        val client = WaqiHttpClient(token = "abc") { throw java.io.IOException("offline") }

        assertNull(client.nearest(-6.2297, 106.7997))
    }

    @Test
    fun metar_requestsBoxAroundPointAndPicksNearest() = runTest {
        val requested = mutableListOf<String>()
        val client = MetarHttpClient { url -> requested += url; fixture("metar_jakarta.json") }

        // Central Jakarta: Halim (WIHH) is about 7 km away, Soekarno-Hatta (WIII) about 22 km.
        val report = client.nearest(-6.2088, 106.8456)

        assertEquals("WIHH", report?.stationId)
        val url = requested.single()
        assertTrue(url, url.startsWith("https://aviationweather.gov/api/data/metar?bbox=-6.479,106.574,-5.939,107.117"))
        assertTrue(url.endsWith("&format=json&hours=2"))
    }

    @Test
    fun metar_failureOrNothingNear_returnsNull() = runTest {
        assertNull(MetarHttpClient { throw java.io.IOException("offline") }.nearest(-6.2, 106.8))
        assertNull(MetarHttpClient { "[]" }.nearest(-6.2, 106.8))
        assertNull(MetarHttpClient { fixture("metar_jakarta.json") }.nearest(-7.0, 110.4))
    }

    @Test
    fun openMeteo_airFailure_stillReturnsForecast() = runTest {
        val requested = mutableListOf<String>()
        val client = OpenMeteoHttpClient { url ->
            requested += url
            if (url.startsWith("https://air-quality-api.open-meteo.com/")) throw java.io.IOException("offline")
            fixture("openmeteo_multi_jakarta.json")
        }

        val forecast = client.forecast(-6.2297, 106.7997)

        assertEquals(10, forecast.days.size)
        assertNull(forecast.modelledUsAqi)
        val forecastUrl = requested.single { it.startsWith("https://api.open-meteo.com/v1/forecast?") }
        assertTrue(forecastUrl.contains("latitude=-6.2297&longitude=106.7997"))
        assertTrue(forecastUrl.contains("past_days=1"))
        assertTrue(forecastUrl.contains("forecast_days=10"))
        assertTrue(forecastUrl.contains("timezone=auto"))
        assertTrue(forecastUrl.contains("models=best_match,ecmwf_ifs025,gfs_seamless,icon_seamless,jma_seamless"))
        assertTrue(forecastUrl.contains("minutely_15=precipitation"))
        assertTrue(forecastUrl.contains("precipitation_sum"))
        assertEquals("Asia/Jakarta", forecast.zoneId)
        assertTrue(forecastUrl.contains("is_day"))
    }

    @Test
    fun openMeteo_readsModelledAqi() = runTest {
        val client = OpenMeteoHttpClient { url ->
            if (url.startsWith("https://air-quality-api.open-meteo.com/v1/air-quality?")) {
                assertTrue(url.contains("current=us_aqi"))
                assertTrue(url.contains("hourly=us_aqi"))
                assertTrue(url.contains("timezone=auto"))
                fixture("openmeteo_air_hourly.json")
            } else {
                fixture("openmeteo_multi_jakarta.json")
            }
        }

        val forecast = client.forecast(-6.2297, 106.7997)
        assertEquals(150, forecast.modelledUsAqi)
        assertEquals(120, forecast.hourlyAqi.size)
    }

    @Test(expected = java.io.IOException::class)
    fun openMeteo_forecastFailure_throws() = runTest {
        val client = OpenMeteoHttpClient { url ->
            if (url.startsWith("https://api.open-meteo.com/")) throw java.io.IOException("offline")
            fixture("openmeteo_air.json")
        }
        client.forecast(-6.2297, 106.7997)
    }
}
