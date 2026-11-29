package com.iwankurnia.weather.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {
    @After
    fun reset() = Units.set(TemperatureUnit.CELSIUS, WindUnit.KMH)

    @Test
    fun units_defaultIsCelsiusAndKmh() {
        assertEquals(TemperatureUnit.CELSIUS, Units.temperature)
        assertEquals("33°", degrees(33.4))
        assertEquals("12 km/h", windSpeed(12.3))
    }

    @Test
    fun units_fahrenheitAndMph() {
        assertEquals("92°", degrees(33.4, TemperatureUnit.FAHRENHEIT))
        assertEquals("32°", degrees(0.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("0°", degrees(-17.9, TemperatureUnit.FAHRENHEIT))
        assertEquals("8 mph", windSpeed(12.3, WindUnit.MPH))
    }

    @Test
    fun units_neverMinusZero() {
        assertEquals("0°", degrees(-0.4))
        assertEquals("-3°", degrees(-3.2))
    }

    @Test
    fun units_setChangesTheDefaults() {
        Units.set(TemperatureUnit.FAHRENHEIT, WindUnit.MPH)
        assertEquals("92°", degrees(33.4))
        assertEquals("8 mph", windSpeed(12.3))
    }
}
