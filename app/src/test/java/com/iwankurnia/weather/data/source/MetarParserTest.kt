package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.model.Condition
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetarParserTest {
    private val jakarta = fixture("metar_jakarta.json")
    private val london = fixture("metar_london.json")

    @Test
    fun metar_picksNearestStationsLatestReport() {
        val report = MetarParser.nearest(jakarta, -6.2088, 106.8456, maxKm = 25.0)!!

        assertEquals("WIHH", report.stationId)
        assertEquals("Jakarta/Perdanakusum, JK, ID", report.stationName)
        // The fixture has three WIHH reports; the latest is 16:00Z.
        assertEquals(Instant.parse("2026-11-29T16:00:00Z"), report.observedAt)
        assertEquals(26.0, report.temperatureC, 1e-9)
        assertEquals(24.0, report.dewPointC!!, 1e-9)
        assertEquals(0.0, report.windKmh!!, 1e-9)
        assertEquals(4.97 * 1.609344, report.visibilityKm!!, 1e-6)
        assertEquals(Condition.CLEAR, report.condition)
        assertEquals(8.2, report.distanceKm, 0.3)
    }

    @Test
    fun metar_convertsKnotsAndReadsCavok() {
        // Biggin Hill (EGKB) is the nearest station to this point south-east of London.
        val report = MetarParser.nearest(london, 51.33, 0.03, maxKm = 25.0)!!

        assertEquals("EGKB", report.stationId)
        assertEquals(9 * 1.852, report.windKmh!!, 1e-9)
        assertEquals(210, report.windFromDeg)
        // "6+" statute miles.
        assertEquals(6 * 1.609344, report.visibilityKm!!, 1e-6)
        assertEquals(Condition.CLEAR, report.condition)
    }

    @Test
    fun metar_nothingWithinRange_isNull() {
        assertNull(MetarParser.nearest(jakarta, -6.9175, 107.6191, maxKm = 25.0))
        assertNull(MetarParser.nearest("not json", -6.2, 106.8, maxKm = 25.0))
        assertNull(MetarParser.nearest("[]", -6.2, 106.8, maxKm = 25.0))
    }

    @Test
    fun metar_variableWindAndMissingFields() {
        val json = """[{"icaoId":"TEST","lat":0.0,"lon":0.0,"obsTime":1795968000,"temp":20,"wdir":"VRB","wspd":3,""" +
            """"visib":"10+","wxString":"-RA","cover":"BKN"},{"icaoId":"NOTEMP","lat":0.0,"lon":0.0,"obsTime":1795968000}]"""
        val report = MetarParser.nearest(json, 0.0, 0.0, maxKm = 25.0)!!

        assertEquals("TEST", report.stationId)
        assertNull(report.windFromDeg)
        assertNull(report.dewPointC)
        assertEquals(10 * 1.609344, report.visibilityKm!!, 1e-6)
        assertEquals(Condition.RAIN, report.condition)
    }

    @Test
    fun metar_distance() {
        // Jakarta to Bandung is about 120 km.
        assertEquals(118.0, MetarParser.distanceKm(-6.2088, 106.8456, -6.9175, 107.6191), 3.0)
    }
}
