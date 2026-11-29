package com.iwankurnia.weather.domain

import com.iwankurnia.weather.data.source.OmQuarter
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextRainTest {
    private val start = LocalDateTime.of(2026, 11, 30, 13, 0)

    /** 15-minute slots from 13:00 with the given rain amounts. */
    private fun quarters(vararg mm: Double) = mm.mapIndexed { i, v -> OmQuarter(start.plusMinutes(15L * i), v) }

    @Test
    fun nextRain_startingSoon() {
        val q = quarters(0.0, 0.0, 0.0, 0.4, 1.2)
        // Now 13:10; rain from 13:45 = 35 minutes.
        assertEquals("Rain starting in about 35 minutes.", nextRainLine(q, start.plusMinutes(10)))
        // Rounded up to five, never under five.
        assertEquals("Rain starting in about 5 minutes.", nextRainLine(q, start.plusMinutes(44)))
    }

    @Test
    fun nextRain_stoppingSoon() {
        val q = quarters(0.6, 0.3, 0.1, 0.0, 0.0)
        assertEquals("Rain stopping in about 45 minutes.", nextRainLine(q, start))
    }

    @Test
    fun nextRain_noChangeWithinTwoHours_isNull() {
        assertNull(nextRainLine(quarters(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), start))
        assertNull(nextRainLine(quarters(0.2, 0.2, 0.2, 0.2), start))
        // Rain at 15:15 is beyond two hours from 13:00.
        assertNull(nextRainLine(quarters(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.5), start))
    }

    @Test
    fun nextRain_traceAmountsDontCount() {
        assertNull(nextRainLine(quarters(0.0, 0.05, 0.09, 0.0), start))
    }

    @Test
    fun nextRain_nowOutsideTheSlots_isNull() {
        assertNull(nextRainLine(quarters(0.0, 0.5), start.minusMinutes(30)))
        assertNull(nextRainLine(emptyList(), start))
    }

    @Test
    fun nextRain_airportDisagreeingWithTheModels_leavesTheLineOut() {
        val wetNow = quarters(0.4, 0.4, 0.0, 0.0)
        assertNull(nextRainLine(wetNow, start, observedRaining = false))
        assertEquals("Rain stopping in about 30 minutes.", nextRainLine(wetNow, start, observedRaining = true))
        val dryNow = quarters(0.0, 0.0, 0.5)
        assertNull(nextRainLine(dryNow, start, observedRaining = true))
        assertEquals("Rain starting in about 30 minutes.", nextRainLine(dryNow, start, observedRaining = false))
    }
}
