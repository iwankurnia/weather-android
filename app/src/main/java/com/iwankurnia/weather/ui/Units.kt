package com.iwankurnia.weather.ui

import androidx.core.text.util.LocalePreferences
import kotlin.math.roundToInt

enum class TemperatureUnit { CELSIUS, FAHRENHEIT }

enum class WindUnit { KMH, MPH }

/**
 * The units the app shows: °F and mph only when the phone's regional preference explicitly asks
 * for Fahrenheit (Settings → System → Languages → Regional preferences → Temperature), otherwise
 * °C and km/h. The language alone never switches units: many phones in Indonesia run English
 * (United States), whose default would be Fahrenheit.
 *
 * Starts as °C and km/h so previews and unit tests are the same everywhere; the app calls
 * [refresh] when it starts and resumes, and the widgets before they draw.
 */
object Units {
    @Volatile
    var temperature: TemperatureUnit = TemperatureUnit.CELSIUS
        private set

    @Volatile
    var wind: WindUnit = WindUnit.KMH
        private set

    /** Re-reads the phone's regional preference; `resolved = false` ignores the language's default. */
    fun refresh() {
        val fahrenheit = runCatching {
            LocalePreferences.getTemperatureUnit(false) == LocalePreferences.TemperatureUnit.FAHRENHEIT
        }.getOrDefault(false)
        temperature = if (fahrenheit) TemperatureUnit.FAHRENHEIT else TemperatureUnit.CELSIUS
        wind = if (fahrenheit) WindUnit.MPH else WindUnit.KMH
    }

    /** For tests and previews. */
    fun set(temperature: TemperatureUnit, wind: WindUnit) {
        this.temperature = temperature
        this.wind = wind
    }
}

/** Whole degrees in [unit] with a degree sign, e.g. "33°" or "91°". Never "-0°". */
fun degrees(celsius: Double, unit: TemperatureUnit = Units.temperature): String {
    val value = if (unit == TemperatureUnit.FAHRENHEIT) celsius * 9.0 / 5.0 + 32.0 else celsius
    val whole = value.roundToInt()
    return "${if (whole == 0) 0 else whole}°"
}

/** Whole wind speed in [unit], e.g. "12 km/h" or "7 mph". */
fun windSpeed(kmh: Double, unit: WindUnit = Units.wind): String =
    if (unit == WindUnit.MPH) "${(kmh / 1.609344).roundToInt()} mph" else "${kmh.roundToInt()} km/h"
