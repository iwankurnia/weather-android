package com.iwankurnia.weather.domain

import com.iwankurnia.weather.data.source.MetarReport
import com.iwankurnia.weather.data.source.OmDay
import com.iwankurnia.weather.data.source.OmHour
import com.iwankurnia.weather.data.source.OpenMeteoForecast
import com.iwankurnia.weather.model.AirQuality
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.DayForecast
import com.iwankurnia.weather.model.Details
import com.iwankurnia.weather.model.ForecastStep
import com.iwankurnia.weather.model.HourForecast
import com.iwankurnia.weather.model.Now
import com.iwankurnia.weather.model.Observation
import com.iwankurnia.weather.model.Place
import com.iwankurnia.weather.model.WeatherSnapshot
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns the blended Open-Meteo forecast and the nearest airport report into the one
 * [WeatherSnapshot] the UI and widgets read.
 *
 * - **Time:** everything is the place's local time: "now" is [merge]'s `fetchedAt` in
 *   [Place.zone], the zone Open-Meteo picked for the coordinates.
 * - **Now:** the blended hourly forecast interpolated to the minute. When an airport report is
 *   close and fresh enough ([METAR_MAX_KM], [METAR_MAX_AGE_MINUTES]), it sets the temperature,
 *   dew point (so humidity), wind and condition, and its temperature and dew-point difference
 *   from the models is carried into the next [METAR_FADE_HOURS] hours, fading linearly to zero.
 * - **Rows:** 24 hourly pills from the current hour, the hourly series for the detail sheets,
 *   and ten days.
 * - **Summary:** the 15-minute "rain starting in…" line when rain starts or stops within two
 *   hours, otherwise the hourly summary line.
 */
object SnapshotMerger {

    private const val PILLS = 24L
    private const val FORECAST_DAYS = 10L

    /** @throws IllegalArgumentException when the forecast has no hours. */
    fun merge(
        place: Place,
        om: OpenMeteoForecast,
        metar: MetarReport?,
        air: AirQuality?,
        fetchedAt: Instant,
    ): WeatherSnapshot {
        val hours = om.hours.sortedBy { it.time }
        require(hours.isNotEmpty()) { "No forecast hours to merge" }
        val now = LocalDateTime.ofInstant(fetchedAt, place.zone)
        val ctx = Context(hours, om.days, now)

        val obs = metar?.takeIf { it.distanceKm <= METAR_MAX_KM && isFresh(it.observedAt, fetchedAt) }
        val obsLocal = obs?.let { LocalDateTime.ofInstant(it.observedAt, place.zone) }
        val tempBias = if (obs != null && obsLocal != null) obs.temperatureC - ctx.at(obsLocal) { it.temperatureC } else 0.0
        val dewBias = if (obs?.dewPointC != null && obsLocal != null) obs.dewPointC - ctx.at(obsLocal) { it.dewPointC } else 0.0
        fun fade(time: LocalDateTime): Double {
            if (time < now) return 0.0
            val hoursAhead = Duration.between(now, time).toMinutes() / 60.0
            return max(0.0, 1.0 - hoursAhead / METAR_FADE_HOURS)
        }

        val currentHour = ctx.hourAt(now)
        val nowTemp = ctx.at(now) { it.temperatureC } + tempBias
        val nowDew = ctx.at(now) { it.dewPointC } + dewBias
        val nowValue = Now(
            temperatureC = nowTemp,
            feelsLikeC = ctx.at(now) { it.apparentC } + tempBias,
            humidityPct = if (obs != null) relativeHumidityPct(nowTemp, nowDew) else ctx.at(now) { it.humidityPct.toDouble() }.roundToInt(),
            condition = obs?.condition ?: currentHour.condition,
            windKmh = obs?.windKmh ?: currentHour.windKmh,
            windFromDeg = obs?.windFromDeg ?: currentHour.windFromDeg,
            isDay = ctx.isDay(now),
        )

        val series = hours.map { h ->
            val f = fade(h.time)
            val temp = h.temperatureC + tempBias * f
            val dew = h.dewPointC + dewBias * f
            HourForecast(
                time = h.time,
                temperatureC = temp,
                feelsLikeC = h.apparentC + tempBias * f,
                humidityPct = if (f > 0.0 && obs != null) relativeHumidityPct(temp, dew) else h.humidityPct,
                dewPointC = dew,
                condition = h.condition,
                isDay = ctx.isDay(h.time),
                rainChancePct = h.rainChancePct,
                rainMm = h.precipitationMm,
                uvIndex = h.uvIndex,
                windKmh = h.windKmh,
                windFromDeg = h.windFromDeg,
                gustKmh = h.gustKmh,
                usAqi = om.hourlyAqi[h.time],
            )
        }

        // The first pill is "now", so it agrees with the hero.
        val start = currentHour.time
        val pillHours = series.filter { it.time >= start && it.time < start.plusHours(PILLS) }
        val steps = pillHours.mapIndexed { i, h ->
            ForecastStep(
                time = h.time,
                temperatureC = if (i == 0) nowValue.temperatureC else h.temperatureC,
                condition = if (i == 0) nowValue.condition else h.condition,
                isDay = h.isDay,
                rainChancePct = h.rainChancePct,
            )
        }
        val feelsLike = pillHours.mapIndexed { i, h -> h.time to if (i == 0) nowValue.feelsLikeC else h.feelsLikeC }

        val days = (0 until FORECAST_DAYS).mapNotNull { offset -> ctx.days[ctx.today.plusDays(offset)]?.toModel() }
        val omToday = ctx.days[ctx.today]
        val todayHours = series.filter { it.time.toLocalDate() == ctx.today }

        return WeatherSnapshot(
            place = place,
            now = nowValue,
            todayHighC = max(omToday?.highC ?: todayHours.maxOfOrNull { it.temperatureC } ?: nowTemp, nowTemp),
            todayLowC = min(omToday?.lowC ?: todayHours.minOfOrNull { it.temperatureC } ?: nowTemp, nowTemp),
            steps = steps,
            days = days,
            details = details(ctx, series, nowDew),
            air = air ?: om.modelledUsAqi?.let { AirQuality(it, null, "Open-Meteo (CAMS)", modelled = true) },
            summary = nextRainLine(
                om.quarters,
                now,
                observedRaining = obs?.condition?.let { it == Condition.RAIN || it == Condition.THUNDERSTORM },
            ) ?: summaryLine(steps, feelsLike, now),
            fetchedAt = fetchedAt,
            hours = series,
            observation = obs?.let { Observation(it.stationId, it.stationName, it.observedAt, it.distanceKm) },
        )
    }

    /** Under [METAR_MAX_AGE_MINUTES] old; a report up to ten minutes "ahead" (clock skew) is fine. */
    private fun isFresh(observedAt: Instant, fetchedAt: Instant): Boolean {
        val age = Duration.between(observedAt, fetchedAt).toMinutes()
        return age in -10..METAR_MAX_AGE_MINUTES
    }

    private class Context(val hours: List<OmHour>, omDays: List<OmDay>, val now: LocalDateTime) {
        val today: LocalDate = now.toLocalDate()
        val days: Map<LocalDate, OmDay> = omDays.associateBy { it.date }
        private val byHour: Map<LocalDateTime, OmHour> = hours.associateBy { it.time.truncatedTo(ChronoUnit.HOURS) }

        /** The hour containing [time], or the nearest one. */
        fun hourAt(time: LocalDateTime): OmHour =
            byHour[time.truncatedTo(ChronoUnit.HOURS)]
                ?: hours.minBy { kotlin.math.abs(Duration.between(it.time, time).toMinutes()) }

        /** [value] interpolated linearly between the hours either side of [time]. */
        fun at(time: LocalDateTime, value: (OmHour) -> Double): Double {
            val floor = time.truncatedTo(ChronoUnit.HOURS)
            val a = byHour[floor] ?: return value(hourAt(time))
            val b = byHour[floor.plusHours(1)] ?: return value(a)
            val fraction = Duration.between(floor, time).toSeconds() / 3600.0
            return value(a) + (value(b) - value(a)) * fraction
        }

        /** Day runs from that date's sunrise to sunset; without a daily row, Open-Meteo's own flag. */
        fun isDay(time: LocalDateTime): Boolean {
            val day = days[time.toLocalDate()]
            if (day != null) return time.toLocalTime().let { it >= day.sunrise && it < day.sunset }
            return byHour[time.truncatedTo(ChronoUnit.HOURS)]?.isDay ?: (time.hour in 6..17)
        }
    }

    private fun OmDay.toModel() = DayForecast(
        date = date,
        lowC = lowC,
        highC = highC,
        condition = condition,
        rainChancePct = rainChancePct,
        rainMm = rainMm,
        uvMax = uvMax,
        sunrise = sunrise,
        sunset = sunset,
    )

    private fun details(ctx: Context, series: List<HourForecast>, nowDew: Double): Details {
        val now = ctx.now
        val current = series.firstOrNull { it.time == now.truncatedTo(ChronoUnit.HOURS) }
            ?: series.minBy { kotlin.math.abs(Duration.between(it.time, now).toMinutes()) }

        // Open-Meteo precipitation is the total for the hour ending at `time`.
        val last24h = series.filter { it.time > now.minusHours(24) && it.time <= now }
        val tomorrow = ctx.today.plusDays(1)
        val sunDay = ctx.days[ctx.today] ?: ctx.days.values.minByOrNull { it.date }

        return Details(
            uvIndex = current.uvIndex,
            dewPointC = nowDew,
            gustKmh = current.gustKmh,
            rainLast24hMm = last24h.takeIf { it.isNotEmpty() }?.sumOf { it.rainMm },
            rainTomorrowMm = ctx.days[tomorrow]?.rainMm
                ?: series.filter { it.time.toLocalDate() == tomorrow }.takeIf { it.isNotEmpty() }?.sumOf { it.rainMm },
            sunrise = sunDay?.sunrise ?: LocalTime.of(6, 0),
            sunset = sunDay?.sunset ?: LocalTime.of(18, 0),
        )
    }
}
