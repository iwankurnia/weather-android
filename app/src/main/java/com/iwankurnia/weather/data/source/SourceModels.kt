package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.model.Condition
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * One hour of the Open-Meteo forecast, already blended across the models (see `ModelBlend`).
 * Times are the place's local wall-clock time.
 */
data class OmHour(
    val time: LocalDateTime,
    val temperatureC: Double,
    val apparentC: Double,
    val humidityPct: Int,
    /** WMO code of a model that agrees with [condition]. */
    val weatherCode: Int,
    val condition: Condition,
    /** Null when no model has a chance of rain for the hour. */
    val rainChancePct: Int?,
    val precipitationMm: Double,
    val visibilityM: Double?,
    val uvIndex: Double?,
    val dewPointC: Double,
    val windKmh: Double,
    val windFromDeg: Int,
    val gustKmh: Double?,
    val isDay: Boolean,
)

data class OmDay(
    val date: LocalDate,
    val lowC: Double,
    val highC: Double,
    val weatherCode: Int,
    val condition: Condition,
    /** Null when no model has a chance of rain for the day. */
    val rainChancePct: Int?,
    val rainMm: Double?,
    val uvMax: Double?,
    val sunrise: LocalTime,
    val sunset: LocalTime,
)

/** Rain in one 15-minute slot starting at [time] (the median across the models). */
data class OmQuarter(val time: LocalDateTime, val precipitationMm: Double)

data class OpenMeteoForecast(
    /** IANA zone Open-Meteo picked for the coordinates; every time below is local to it. */
    val zoneId: String,
    /** Hourly, including the past day. */
    val hours: List<OmHour>,
    /** Ten days starting today. */
    val days: List<OmDay>,
    /** Current US AQI from the CAMS model, used only when WAQI has nothing. */
    val modelledUsAqi: Int?,
    /** 15-minute rain for the next few hours, for the "rain starting in…" line. */
    val quarters: List<OmQuarter> = emptyList(),
    /** Modelled US AQI per local hour, about five days ahead. */
    val hourlyAqi: Map<LocalDateTime, Int> = emptyMap(),
)

/** One airport weather report (METAR), already converted to metric. */
data class MetarReport(
    val stationId: String,
    val stationName: String?,
    val latitude: Double,
    val longitude: Double,
    val observedAt: Instant,
    val temperatureC: Double,
    val dewPointC: Double?,
    /** Null when variable ("VRB") or missing. */
    val windFromDeg: Int?,
    val windKmh: Double?,
    val gustKmh: Double?,
    val visibilityKm: Double?,
    /** Null when the report says nothing about weather or cloud. */
    val condition: Condition?,
    val distanceKm: Double,
)
