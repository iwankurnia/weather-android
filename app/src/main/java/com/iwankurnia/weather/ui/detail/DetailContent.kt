package com.iwankurnia.weather.ui.detail

import com.iwankurnia.weather.domain.RAIN_LIKELY_PCT
import com.iwankurnia.weather.domain.VERY_HOT_FEELS_C
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.HourForecast
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.degrees
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.main.aqiLabel
import com.iwankurnia.weather.ui.main.compassPoint
import com.iwankurnia.weather.ui.main.formatMm
import com.iwankurnia.weather.ui.main.formatTime
import com.iwankurnia.weather.ui.main.uvLabel
import com.iwankurnia.weather.ui.windSpeed
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** The seven detail sheets: one per tile, plus Conditions for the hourly row and the 10-day list. */
enum class DetailKind { CONDITIONS, UV, AIR, HUMIDITY, WIND, RAINFALL, SUN }

/** Everything a sheet shows for one day, as text; the chart is drawn from [hours]. */
data class DayDetail(
    val date: LocalDate,
    val isToday: Boolean,
    /** That day's hours in the place's local time, 00:00 to 23:00 where available. */
    val hours: List<HourForecast>,
    /** The big value, e.g. "33°", "11", "12 mm", "17:49". */
    val headline: String,
    /** Under the headline, e.g. "Partly cloudy" or "Extreme". */
    val caption: String,
    /** A smaller second line, e.g. "H 34° · L 25°". */
    val detail: String?,
    /** A highlighted one-liner, e.g. "Use sun protection 10:00–15:00". */
    val banner: String?,
    val summary: String,
    val about: String,
    val credit: String,
    /** Label-value rows (the Sun sheet's grid); empty for the others. */
    val facts: List<Pair<String, String>> = emptyList(),
)

private val longDate = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)

/** "Today · Sunday 29 November" or "Monday 30 November". */
fun dayHeading(date: LocalDate, today: LocalDate): String =
    if (date == today) "Today · ${date.format(longDate)}" else date.format(longDate)

/** The dates a sheet can show: the forecast days, limited to those with data for [kind]. */
fun availableDates(kind: DetailKind, snapshot: WeatherSnapshot): List<LocalDate> {
    val dates = snapshot.days.map { it.date }
    if (kind != DetailKind.AIR) return dates
    val withAqi = snapshot.hours.filter { it.usAqi != null }.map { it.time.toLocalDate() }.toSet()
    val today = dates.firstOrNull()
    return dates.filter { it in withAqi || (it == today && snapshot.air != null) }
}

/**
 * Builds the sheet for [kind] on [date]. [now] is the place's local time; on today's sheet it
 * picks the "now" values and limits forward-looking lines (next rain) to the hours ahead.
 */
fun dayDetail(kind: DetailKind, snapshot: WeatherSnapshot, date: LocalDate, now: LocalDateTime): DayDetail {
    val isToday = date == now.toLocalDate()
    val hours = snapshot.hours.filter { it.time.toLocalDate() == date }.sortedBy { it.time }
    val ctx = Ctx(snapshot, date, now, isToday, hours)
    return when (kind) {
        DetailKind.CONDITIONS -> conditions(ctx)
        DetailKind.UV -> uv(ctx)
        DetailKind.AIR -> air(ctx)
        DetailKind.HUMIDITY -> humidity(ctx)
        DetailKind.WIND -> wind(ctx)
        DetailKind.RAINFALL -> rainfall(ctx)
        DetailKind.SUN -> sun(ctx)
    }
}

private class Ctx(
    val snapshot: WeatherSnapshot,
    val date: LocalDate,
    val now: LocalDateTime,
    val isToday: Boolean,
    val hours: List<HourForecast>,
) {
    val day = snapshot.days.firstOrNull { it.date == date }

    /** Today: the hours from the current one on; another day: all of them. */
    val ahead: List<HourForecast> =
        if (isToday) hours.filter { it.time.plusHours(1) > now } else hours

    /**
     * The first rainy hour from now on. Today, the hour already under way counts only if the
     * hero (often a real airport report) shows rain; a chance alone points at the hours after it,
     * matching the main screen's summary line.
     */
    fun nextRain(): HourForecast? = ahead.firstOrNull { h ->
        if (isToday && h.time <= now) {
            snapshot.now.condition == Condition.RAIN || snapshot.now.condition == Condition.THUNDERSTORM
        } else {
            isRainy(h)
        }
    }

    fun base(headline: String, caption: String, detail: String?, banner: String?, summary: String, about: String, credit: String, facts: List<Pair<String, String>> = emptyList()) =
        DayDetail(date, isToday, hours, headline, caption, detail, banner, summary, about, credit, facts)
}

private fun hh(time: LocalDateTime) = String.format(Locale.ROOT, "%02d:00", time.hour)

private const val FORECAST_ABOUT = "The forecast is the middle value of five weather models (ECMWF, GFS, ICON, JMA " +
    "and the best local one), hour by hour. “Now” comes from the nearest airport report when one is close."
private const val WEATHER_CREDIT = "Weather: Open-Meteo.com"

private fun isRainy(h: HourForecast) =
    h.condition == Condition.RAIN || h.condition == Condition.THUNDERSTORM || (h.rainChancePct ?: 0) >= RAIN_LIKELY_PCT

private fun conditions(c: Ctx): DayDetail {
    val s = c.snapshot
    val high = c.day?.highC ?: c.hours.maxOfOrNull { it.temperatureC } ?: s.todayHighC
    val low = c.day?.lowC ?: c.hours.minOfOrNull { it.temperatureC } ?: s.todayLowC
    val headline: String
    val caption: String
    val detail: String
    if (c.isToday) {
        headline = degrees(s.now.temperatureC)
        caption = conditionLabel(s.now.condition, s.now.isDay)
        detail = "H ${degrees(high)} · L ${degrees(low)} · Feels like ${degrees(s.now.feelsLikeC)}"
    } else {
        headline = "${degrees(high)} / ${degrees(low)}"
        caption = conditionLabel(c.day?.condition ?: Condition.CLOUDY, true)
        detail = "High ${degrees(high)} · Low ${degrees(low)}"
    }

    val parts = mutableListOf<String>()
    val hottest = c.ahead.maxByOrNull { it.feelsLikeC }
    if (hottest != null) {
        parts += if (hottest.feelsLikeC >= VERY_HOT_FEELS_C) {
            "Very hot, feeling like ${degrees(hottest.feelsLikeC)} around ${hh(hottest.time)}."
        } else {
            val warmest = c.ahead.maxBy { it.temperatureC }
            "Warmest around ${hh(warmest.time)} at ${degrees(warmest.temperatureC)}."
        }
    }
    val firstRain = c.nextRain()
    parts += when {
        firstRain == null -> "No rain expected."
        firstRain.condition == Condition.THUNDERSTORM -> "Thunderstorms likely from about ${hh(firstRain.time)}."
        else -> "Rain likely from about ${hh(firstRain.time)}."
    }
    return c.base(headline, caption, detail, null, parts.joinToString(" "), FORECAST_ABOUT, WEATHER_CREDIT)
}

private fun uv(c: Ctx): DayDetail {
    val withUv = c.hours.filter { it.uvIndex != null }
    val peak = withUv.maxByOrNull { it.uvIndex!! }
    val peakValue = peak?.uvIndex ?: c.day?.uvMax ?: 0.0
    val nowValue = if (c.isToday) c.snapshot.details.uvIndex else null
    val shown = nowValue ?: peakValue
    val peakText = peak?.let { "peaks at ${it.uvIndex!!.roundToInt()} around ${hh(it.time)}" }
    val detail = when {
        c.isToday && peakText != null -> "Now · $peakText"
        peakText != null -> peakText.replaceFirstChar { it.uppercase() }
        else -> null
    }
    val protect = withUv.filter { it.uvIndex!!.roundToInt() >= 3 }
    val banner = if (protect.isEmpty()) {
        "No sun protection needed"
    } else {
        "Use sun protection ${hh(protect.first().time)}–${hh(protect.last().time.plusHours(1))}"
    }
    val summary = if (peakValue.roundToInt() < 3) {
        "Low all day."
    } else {
        "${uvLabel(peakValue)} around midday, peaking at ${peakValue.roundToInt()}" +
            (peak?.let { " at about ${hh(it.time)}." } ?: ".")
    }
    return c.base(
        headline = shown.roundToInt().toString(),
        caption = uvLabel(shown),
        detail = detail,
        banner = banner,
        summary = summary,
        about = "The UV index (WHO) measures how strong the sun’s ultraviolet rays are, from 0 upwards. At 3 or " +
            "more, use sunscreen, a hat and shade. Near the equator it climbs quickly after 09:00, even on cloudy days.",
        credit = "UV index: Open-Meteo.com",
    )
}

private fun air(c: Ctx): DayDetail {
    val withAqi = c.hours.filter { it.usAqi != null }
    val worst = withAqi.maxByOrNull { it.usAqi!! }
    val best = withAqi.minByOrNull { it.usAqi!! }
    val station = c.snapshot.air
    val headlineValue = if (c.isToday) station?.usAqi ?: worst?.usAqi else worst?.usAqi
    val detail = when {
        c.isToday && station != null && !station.modelled ->
            "Station reading" + (station.stationName?.let { " · $it" } ?: "")
        c.isToday && station != null -> "Modelled for now"
        worst != null -> "Worst around ${hh(worst.time)}"
        else -> null
    }
    val summary = if (worst != null && best != null) {
        "${aqiLabel(worst.usAqi!!)} at its worst around ${hh(worst.time)} (${worst.usAqi}); " +
            "best around ${hh(best.time)} (${best.usAqi})."
    } else {
        "No hourly forecast for this day."
    }
    val credit = buildString {
        append(
            when {
                station == null || station.modelled -> "Air quality: Open-Meteo.com (CAMS)"
                station.attribution.isNullOrBlank() -> "Air quality: World Air Quality Index Project"
                else -> "Air quality: World Air Quality Index Project, ${station.attribution}"
            },
        )
        if (station != null && !station.modelled) append(" · Forecast: Open-Meteo.com (CAMS)")
    }
    return c.base(
        headline = headlineValue?.toString() ?: "—",
        caption = headlineValue?.let(::aqiLabel) ?: "Not available",
        detail = detail,
        banner = null,
        summary = summary,
        about = "The US Air Quality Index turns pollutant levels, mostly fine particles (PM2.5) in cities, into one " +
            "number from 0 to 500. Higher is worse; above 100, sensitive groups should limit time outdoors. The " +
            "hourly forecast is modelled.",
        credit = credit,
    )
}

/** How sticky the air feels, from the dew point as shown (whole degrees), so the label matches the number. */
fun dewComfort(dewPointC: Double): String {
    val shown = dewPointC.roundToInt()
    return when {
        shown >= 24 -> "Oppressive"
        shown >= 20 -> "Muggy"
        shown >= 16 -> "Humid"
        shown >= 10 -> "Comfortable"
        else -> "Dry"
    }
}

private fun humidity(c: Ctx): DayDetail {
    val s = c.snapshot
    val avgDew = c.hours.map { it.dewPointC }.average().takeIf { !it.isNaN() } ?: s.details.dewPointC ?: 0.0
    val headline: String
    val caption: String
    val detail: String
    if (c.isToday) {
        val dew = s.details.dewPointC ?: avgDew
        headline = "${s.now.humidityPct}%"
        caption = dewComfort(dew)
        detail = "The dew point is ${degrees(dew)} right now."
    } else {
        val avg = c.hours.map { it.humidityPct }.average().takeIf { !it.isNaN() }?.roundToInt()
        headline = avg?.let { "$it%" } ?: "—"
        caption = dewComfort(avgDew)
        detail = "Average dew point ${degrees(avgDew)}"
    }
    val low = c.hours.minByOrNull { it.humidityPct }
    val high = c.hours.maxByOrNull { it.humidityPct }
    val summary = if (low != null && high != null) {
        "Humidity from ${low.humidityPct}% around ${hh(low.time)} to ${high.humidityPct}% around ${hh(high.time)}. " +
            "${dewComfort(avgDew)} overall."
    } else {
        "No hourly forecast for this day."
    }
    return c.base(
        headline, caption, detail, null, summary,
        about = "Relative humidity is how much water vapour the air holds compared with the most it could hold at " +
            "that temperature. The dew point is a better guide to how sticky it feels: above 20° is muggy, above 24° " +
            "oppressive.",
        credit = WEATHER_CREDIT,
    )
}

private val BEAUFORT = listOf(
    1.0 to "Calm", 6.0 to "Light air", 12.0 to "Light breeze", 20.0 to "Gentle breeze", 29.0 to "Moderate breeze",
    39.0 to "Fresh breeze", 50.0 to "Strong breeze", 62.0 to "Near gale", 75.0 to "Gale", 89.0 to "Strong gale",
    103.0 to "Storm", 118.0 to "Violent storm",
)

/** Beaufort force (0–12) and its name for a speed in km/h. */
fun beaufort(kmh: Double): Pair<Int, String> {
    val index = BEAUFORT.indexOfFirst { kmh < it.first }
    return if (index == -1) 12 to "Hurricane" else index to BEAUFORT[index].second
}

private fun wind(c: Ctx): DayDetail {
    val s = c.snapshot
    val strongest = c.hours.maxByOrNull { it.windKmh }
    val gustiest = c.hours.filter { it.gustKmh != null }.maxByOrNull { it.gustKmh!! }
    val speed = if (c.isToday) s.now.windKmh else strongest?.windKmh ?: 0.0
    val from = if (c.isToday) s.now.windFromDeg else strongest?.windFromDeg ?: 0
    val gust = if (c.isToday) s.details.gustKmh else gustiest?.gustKmh
    val (force, name) = beaufort(speed)
    val calm = speed < 1.0
    val caption = if (calm) "" else "From ${compassPoint(from)}" + (gust?.let { " · gusts ${windSpeed(it)}" } ?: "")
    val summary = if (strongest != null) {
        "Strongest around ${hh(strongest.time)} at ${windSpeed(strongest.windKmh)} from ${compassPoint(strongest.windFromDeg)}." +
            (gustiest?.let { " Gusts up to ${windSpeed(it.gustKmh!!)} around ${hh(it.time)}." } ?: "")
    } else {
        "No hourly forecast for this day."
    }
    return c.base(
        headline = if (calm) "Calm" else windSpeed(speed),
        caption = caption,
        detail = if (calm) "Force 0 · no wind right now" else "Force $force · $name" + if (c.isToday) "" else " at its strongest",
        banner = null,
        summary = summary,
        about = "Speed is the average over a few minutes; gusts are short bursts that can be much stronger, " +
            "especially in thunderstorms. Arrows point the way the wind is blowing. The Beaufort scale names its " +
            "strength from 0 (calm) to 12 (hurricane).",
        credit = WEATHER_CREDIT,
    )
}

private fun rainfall(c: Ctx): DayDetail {
    val total = c.day?.rainMm ?: c.hours.sumOf { it.rainMm }
    val chance = c.day?.rainChancePct ?: c.hours.mapNotNull { it.rainChancePct }.maxOrNull()
    val caption = (if (c.isToday) "Expected today" else "Expected") + (chance?.let { " · up to $it% chance" } ?: "")
    val next = c.nextRain()
    val nextRainLine = c.snapshot.summary.takeIf { c.isToday && (it.startsWith("Rain starting") || it.startsWith("Rain stopping")) }
    val banner = when {
        nextRainLine != null -> nextRainLine.removeSuffix(".")
        next != null && c.isToday -> "Next rain expected around ${hh(next.time)}"
        next != null -> "Rain expected from around ${hh(next.time)}"
        c.isToday -> "No rain expected for the rest of today"
        else -> "No rain expected"
    }
    val wet = c.hours.filter { it.rainMm >= 0.1 || isRainy(it) }
    val summary = if (wet.isEmpty()) {
        "Dry all day."
    } else {
        val heaviest = c.hours.maxBy { it.rainMm }
        val last = wet.last()
        buildString {
            append("Rain from about ${hh(wet.first().time)}")
            if (heaviest.rainMm >= 0.1) append(", heaviest around ${hh(heaviest.time)} (${formatMm(heaviest.rainMm)})")
            append(".")
            if (last.time.hour < 23) append(" Easing by ${hh(last.time.plusHours(1))}.")
        }
    }
    return c.base(
        headline = formatMm(total),
        caption = caption,
        detail = null,
        banner = banner,
        summary = summary,
        about = "Amounts are the depth of rain expected in each hour, in millimetres. Chance of rain is how likely " +
            "it is that at least 0.1 mm falls in that hour. Thunderstorms can drop a lot of rain in a short time.",
        credit = WEATHER_CREDIT,
    )
}

/** "12 h 18 min". */
fun formatDuration(seconds: Long): String = "${seconds / 3600} h ${(seconds % 3600) / 60} min"

/** "12 s longer", "2 min 4 s shorter", "Same length". */
fun formatDayLengthChange(seconds: Long): String {
    val magnitude = abs(seconds)
    if (magnitude == 0L) return "Same length"
    val text = if (magnitude < 60) "$magnitude s" else "${magnitude / 60} min ${magnitude % 60} s"
    return "$text ${if (seconds > 0) "longer" else "shorter"}"
}

private fun sun(c: Ctx): DayDetail {
    val place = c.snapshot.place
    val solar = SolarTimes.of(c.date, place.latitude, place.longitude, place.zone)
    val yesterday = SolarTimes.of(c.date.minusDays(1), place.latitude, place.longitude, place.zone)
    val sunrise = c.day?.sunrise ?: solar.sunrise
    val sunset = c.day?.sunset ?: solar.sunset
    val nowTime = c.now.toLocalTime()

    val (headline, caption) = when {
        sunrise == null || sunset == null -> "—" to if (solar.dayLengthSeconds > 0) "The sun doesn’t set" else "The sun doesn’t rise"
        !c.isToday -> "${formatTime(sunrise)} – ${formatTime(sunset)}" to "Sunrise to sunset"
        nowTime < sunrise -> formatTime(sunrise) to "Sunrise"
        nowTime < sunset -> formatTime(sunset) to "Sunset · sunrise was ${formatTime(sunrise)}"
        else -> formatTime(sunset) to "Sunset was at ${formatTime(sunset)}"
    }
    fun t(time: LocalTime?) = time?.let(::formatTime) ?: "—"
    val facts = listOf(
        "Sunrise" to t(sunrise),
        "Sunset" to t(sunset),
        "First light" to t(solar.firstLight),
        "Last light" to t(solar.lastLight),
        "Day length" to formatDuration(solar.dayLengthSeconds),
        "Since yesterday" to formatDayLengthChange(solar.dayLengthSeconds - yesterday.dayLengthSeconds),
    )
    val summary = buildString {
        append("Solar noon at ${formatTime(solar.solarNoon)}.")
        if (sunset != null) {
            append(" Sunset at ${formatTime(sunset)}")
            append(solar.lastLight?.let { ", with last light at ${formatTime(it)}." } ?: ".")
        }
    }
    return c.base(
        headline, caption, null, null, summary,
        about = "First light and last light are civil twilight: the sun is less than 6° below the horizon and it is " +
            "light enough to be outside without lamps. Near the equator, day length barely changes through the year.",
        credit = "Sunrise and sunset: Open-Meteo.com",
        facts = facts,
    )
}
