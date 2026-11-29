package com.iwankurnia.weather.ui.detail

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SolarTimesTest {
    private fun near(expected: LocalTime, actual: LocalTime?, minutes: Long = 2) {
        val diff = Duration.between(expected, actual!!).abs().toMinutes()
        assertTrue("expected $expected ± $minutes min, was $actual", diff <= minutes)
    }

    @Test
    fun solar_jakartaMatchesOpenMeteo() {
        // Open-Meteo said 05:27 and 17:54 for Jakarta on 29 November 2026.
        val d = SolarTimes.of(LocalDate.of(2026, 11, 29), -6.2088, 106.8456, ZoneId.of("Asia/Jakarta"))
        near(LocalTime.of(5, 27), d.sunrise)
        near(LocalTime.of(17, 54), d.sunset)
        near(LocalTime.of(11, 40), d.solarNoon, 3)
        assertTrue(d.firstLight!! < d.sunrise && d.lastLight!! > d.sunset)
        assertEquals(12 * 3600 + 27 * 60.0, d.dayLengthSeconds.toDouble(), 180.0)
    }

    @Test
    fun solar_londonDaysShortenInNovember() {
        val zone = ZoneId.of("Europe/London")
        val today = SolarTimes.of(LocalDate.of(2026, 11, 29), 51.5072, -0.1276, zone)
        val yesterday = SolarTimes.of(LocalDate.of(2026, 11, 28), 51.5072, -0.1276, zone)
        near(LocalTime.of(7, 40), today.sunrise)
        near(LocalTime.of(15, 56), today.sunset)
        assertTrue(today.dayLengthSeconds < yesterday.dayLengthSeconds)
    }

    @Test
    fun solar_jakartaDaysLengthenSlightlyInNovember() {
        val zone = ZoneId.of("Asia/Jakarta")
        val change = SolarTimes.of(LocalDate.of(2026, 11, 29), -6.2, 106.8, zone).dayLengthSeconds -
            SolarTimes.of(LocalDate.of(2026, 11, 28), -6.2, 106.8, zone).dayLengthSeconds
        assertTrue("change $change s", change in 1..60)
    }

    @Test
    fun solar_polarNightAndMidnightSun() {
        val zone = ZoneId.of("Europe/Oslo")
        val winter = SolarTimes.of(LocalDate.of(2026, 12, 21), 69.65, 18.96, zone)
        assertNull(winter.sunrise)
        assertNull(winter.sunset)
        assertEquals(0L, winter.dayLengthSeconds)

        val summer = SolarTimes.of(LocalDate.of(2026, 6, 21), 69.65, 18.96, zone)
        assertNull(summer.sunrise)
        assertEquals(24 * 3600L, summer.dayLengthSeconds)
    }

    @Test
    fun solar_formatting() {
        assertEquals("12 h 18 min", formatDuration(12 * 3600 + 18 * 60 + 40))
        assertEquals("12 s longer", formatDayLengthChange(12))
        assertEquals("2 min 4 s shorter", formatDayLengthChange(-124))
        assertEquals("Same length", formatDayLengthChange(0))
    }
}
