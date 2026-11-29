package com.iwankurnia.weather.model

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** The six background and icon families. Temperature never changes which one is used. */
enum class Condition { CLEAR, PARTLY_CLOUDY, CLOUDY, RAIN, THUNDERSTORM, HAZE }

data class Place(
    val areaName: String,
    val latitude: Double,
    val longitude: Double,
    /** IANA time zone of the place (from Open-Meteo `timezone=auto`), e.g. "Asia/Tokyo". */
    val zoneId: String,
) {
    /** The place's zone; UTC if [zoneId] is not a zone this phone knows. */
    val zone: ZoneId
        get() = try {
            ZoneId.of(zoneId)
        } catch (e: DateTimeException) {
            ZoneOffset.UTC
        }
}

data class Now(
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val condition: Condition,
    val windKmh: Double,
    val windFromDeg: Int,
    val isDay: Boolean,
)

/** One pill in the forecast row: one hour, starting with the current one. */
data class ForecastStep(
    val time: LocalDateTime,
    val temperatureC: Double,
    val condition: Condition,
    val isDay: Boolean,
    val rainChancePct: Int?,
)

/** One hour of the blended forecast, in the place's local time; feeds the detail sheets. */
data class HourForecast(
    val time: LocalDateTime,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPct: Int,
    val dewPointC: Double,
    val condition: Condition,
    val isDay: Boolean,
    val rainChancePct: Int?,
    val rainMm: Double,
    val uvIndex: Double?,
    val windKmh: Double,
    val windFromDeg: Int,
    val gustKmh: Double?,
    /** Modelled US AQI for the hour (CAMS, about five days ahead), when known. */
    val usAqi: Int? = null,
)

data class DayForecast(
    val date: LocalDate,
    val lowC: Double,
    val highC: Double,
    val condition: Condition,
    val rainChancePct: Int?,
    val rainMm: Double? = null,
    val uvMax: Double? = null,
    val sunrise: LocalTime? = null,
    val sunset: LocalTime? = null,
)

data class AirQuality(
    /** US EPA AQI scale. */
    val usAqi: Int,
    val stationName: String?,
    /** Originating agency to credit, when the feed gives one. */
    val attribution: String?,
    /** True when it comes from Open-Meteo's CAMS model instead of a station. */
    val modelled: Boolean,
)

data class Details(
    val uvIndex: Double?,
    val dewPointC: Double?,
    val gustKmh: Double?,
    val rainLast24hMm: Double?,
    val rainTomorrowMm: Double?,
    val sunrise: LocalTime,
    val sunset: LocalTime,
)

/** The airport report that set "now", for the credits line. */
data class Observation(
    /** ICAO code, e.g. "WIHH". */
    val stationId: String,
    val stationName: String?,
    val observedAt: Instant,
    val distanceKm: Double,
)

/** Everything the main screen and the widgets show. Built only by SnapshotMerger. */
data class WeatherSnapshot(
    val place: Place,
    val now: Now,
    val todayHighC: Double,
    val todayLowC: Double,
    val steps: List<ForecastStep>,
    val days: List<DayForecast>,
    val details: Details,
    val air: AirQuality?,
    val summary: String,
    val fetchedAt: Instant,
    /** Hourly from the start of yesterday to the end of the forecast; empty in older caches. */
    val hours: List<HourForecast> = emptyList(),
    /** The airport report used for "now", or null when the models alone set it. */
    val observation: Observation? = null,
)
