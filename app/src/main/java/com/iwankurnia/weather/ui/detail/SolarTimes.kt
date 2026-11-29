package com.iwankurnia.weather.ui.detail

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sun times for one day at one place, in the place's local time. Null where the sun never crosses. */
data class SunDay(
    val sunrise: LocalTime?,
    val sunset: LocalTime?,
    /** Civil dawn: the sun 6° below the horizon. */
    val firstLight: LocalTime?,
    /** Civil dusk. */
    val lastLight: LocalTime?,
    val solarNoon: LocalTime,
    /** Sunrise to sunset; 0 in polar night, 24 h in midnight sun. */
    val dayLengthSeconds: Long,
)

/**
 * NOAA's general solar position equations (accurate to about a minute), for the times
 * Open-Meteo doesn't send: first and last light, solar noon, and day length to the second so the
 * change from yesterday can be shown.
 */
object SolarTimes {
    private const val SUNRISE_ZENITH = 90.833
    private const val CIVIL_ZENITH = 96.0

    fun of(date: LocalDate, latitude: Double, longitude: Double, zone: ZoneId): SunDay {
        val gamma = 2 * PI / 365.0 * (date.dayOfYear - 1)
        val eqTime = 229.18 * (
            0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma)
            )
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) - 0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) - 0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val lat = Math.toRadians(latitude)

        /** Hour angle in degrees for [zenith], or null when the sun never reaches it that day. */
        fun hourAngle(zenith: Double): Double? {
            val c = cos(Math.toRadians(zenith)) / (cos(lat) * cos(decl)) - tan(lat) * tan(decl)
            return if (c < -1.0 || c > 1.0) null else Math.toDegrees(acos(c))
        }

        val noonMinutes = 720 - 4 * longitude - eqTime
        fun local(minutesUtc: Double): LocalTime {
            val instant = date.atStartOfDay(ZoneOffset.UTC).toInstant().plusMillis((minutesUtc * 60_000).toLong())
            return instant.atZone(zone).toLocalTime().withNano(0)
        }

        val rise = hourAngle(SUNRISE_ZENITH)
        val civil = hourAngle(CIVIL_ZENITH)
        val dayLength = when {
            rise != null -> (8 * rise * 60).toLong()
            // No crossing: midnight sun when the sun is up at noon, polar night otherwise.
            cos(lat - decl) > cos(Math.toRadians(SUNRISE_ZENITH)) -> 24 * 3600L
            else -> 0L
        }
        return SunDay(
            sunrise = rise?.let { local(noonMinutes - 4 * it) },
            sunset = rise?.let { local(noonMinutes + 4 * it) },
            firstLight = civil?.let { local(noonMinutes - 4 * it) },
            lastLight = civil?.let { local(noonMinutes + 4 * it) },
            solarNoon = local(noonMinutes),
            dayLengthSeconds = dayLength,
        )
    }
}
