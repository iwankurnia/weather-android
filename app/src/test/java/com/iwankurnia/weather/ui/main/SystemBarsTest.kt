package com.iwankurnia.weather.ui.main

import androidx.compose.ui.graphics.Color
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.ui.background.BarIcons
import com.iwankurnia.weather.ui.background.prefersDarkIcons
import com.iwankurnia.weather.ui.background.skyBarIcons
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemBarsTest {
    @Test
    fun prefersDarkIcons_followsContrast() {
        assertTrue(prefersDarkIcons(Color.White))
        assertTrue(prefersDarkIcons(Color(0xFFF7F2FA)))
        assertFalse(prefersDarkIcons(Color.Black))
        assertFalse(prefersDarkIcons(Color(0xFF0B1030)))
    }

    @Test
    fun skyBarIcons_lightOnEveryNightSky() {
        for (condition in Condition.entries) {
            assertEquals(condition.name, BarIcons(darkStatusIcons = false, darkNavigationIcons = false), skyBarIcons(condition, isDay = false))
        }
    }

    @Test
    fun skyBarIcons_darkOnBrightDaySkies_lightOnStormyOnes() {
        assertTrue(skyBarIcons(Condition.CLEAR, isDay = true).darkStatusIcons)
        assertTrue(skyBarIcons(Condition.PARTLY_CLOUDY, isDay = true).darkStatusIcons)
        assertTrue(skyBarIcons(Condition.CLOUDY, isDay = true).darkStatusIcons)
        assertFalse(skyBarIcons(Condition.RAIN, isDay = true).darkStatusIcons)
        assertFalse(skyBarIcons(Condition.THUNDERSTORM, isDay = true).darkStatusIcons)
        assertFalse(skyBarIcons(Condition.THUNDERSTORM, isDay = true).darkNavigationIcons)
        assertTrue(skyBarIcons(Condition.CLEAR, isDay = true).darkNavigationIcons)
    }

    @Test
    fun barIconsFor_followsTheShownPage() {
        val night = SampleData.nightRain
        assertEquals(skyBarIcons(night.now.condition, night.now.isDay), barIconsFor(MainUiState.Ready(night, null), plainDarkIcons = true, loadingIsDay = true))
        val day = SampleData.dayPartlyCloudy
        assertEquals(skyBarIcons(day.now.condition, day.now.isDay), barIconsFor(MainUiState.Ready(day, null), plainDarkIcons = false, loadingIsDay = false))
        assertEquals(skyBarIcons(Condition.PARTLY_CLOUDY, false), barIconsFor(MainUiState.Loading, plainDarkIcons = true, loadingIsDay = false))
        // Plain screens follow their surface, light or dark theme alike.
        assertEquals(BarIcons(true, true), barIconsFor(MainUiState.LocationDenied, plainDarkIcons = true, loadingIsDay = false))
        assertEquals(BarIcons(false, false), barIconsFor(MainUiState.Welcome, plainDarkIcons = false, loadingIsDay = true))
        assertEquals(BarIcons(false, false), barIconsFor(MainUiState.Error("x"), plainDarkIcons = false, loadingIsDay = true))
    }

    @Test
    fun loadingIsDay_byTheClock() {
        assertTrue(loadingIsDay(LocalTime.of(6, 0)))
        assertTrue(loadingIsDay(LocalTime.of(17, 59)))
        assertFalse(loadingIsDay(LocalTime.of(18, 0)))
        assertFalse(loadingIsDay(LocalTime.of(5, 59)))
    }
}
