package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.domain.ModelBlend
import com.iwankurnia.weather.model.Condition
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.json.JsonObject

/**
 * Parses Open-Meteo forecast and air-quality responses and blends the forecast models.
 *
 * With `models=a,b,c` Open-Meteo sends every variable once per model (`temperature_2m_a`, …);
 * with one model it sends plain names. Both are read: for each variable the parser collects the
 * values of every model in [MODELS] (plus the plain name) and combines them with [ModelBlend]:
 * the median for numbers, the most common condition (with `best_match` breaking ties), and a
 * vector average for wind direction.
 */
object OpenMeteoParser {
    /** The models the client asks for, `best_match` first. */
    val MODELS = listOf("best_match", "ecmwf_ifs025", "gfs_seamless", "icon_seamless", "jma_seamless")

    /** The client asks for ten forecast days; any extra leading days are the requested past day. */
    private const val FORECAST_DAYS = 10

    /**
     * Parses [forecastJson] (throws when it is not a forecast) and, if given, [airJson].
     *
     * Air quality is optional: a missing or unreadable [airJson] leaves the AQI values empty.
     * Hours and days without a value from any model for a required variable are skipped.
     */
    fun parse(forecastJson: String, airJson: String?): OpenMeteoForecast {
        val root = requireNotNull(sourceJson.parseToJsonElement(forecastJson).asObject()) { "Not a JSON object" }
        val hourly = Section(requireNotNull(root["hourly"].asObject()) { "No hourly block" })
        val daily = Section(requireNotNull(root["daily"].asObject()) { "No daily block" })
        val air = airJson?.let { catchingOrNull { sourceJson.parseToJsonElement(it).asObject() } }
        return OpenMeteoForecast(
            zoneId = root["timezone"].text() ?: "UTC",
            hours = parseHours(hourly),
            days = parseDays(daily).takeLast(FORECAST_DAYS),
            modelledUsAqi = air?.get("current").asObject()?.get("us_aqi").integer(),
            quarters = root["minutely_15"].asObject()?.let { parseQuarters(Section(it)) }.orEmpty(),
            hourlyAqi = air?.get("hourly").asObject()?.let { parseHourlyAqi(Section(it)) }.orEmpty(),
        )
    }

    private fun parseHours(h: Section): List<OmHour> = h.times().mapIndexedNotNull { i, raw ->
        val time = catchingOrNull { LocalDateTime.parse(raw) } ?: return@mapIndexedNotNull null
        val precipitation = h.median("precipitation", i) ?: return@mapIndexedNotNull null
        val visibility = h.median("visibility", i)
        val (code, condition) = h.condition(i) ?: return@mapIndexedNotNull null
        OmHour(
            time = time,
            temperatureC = h.median("temperature_2m", i) ?: return@mapIndexedNotNull null,
            apparentC = h.median("apparent_temperature", i) ?: return@mapIndexedNotNull null,
            humidityPct = h.median("relative_humidity_2m", i)?.roundToInt() ?: return@mapIndexedNotNull null,
            weatherCode = code,
            condition = condition,
            rainChancePct = h.median("precipitation_probability", i)?.roundToInt(),
            precipitationMm = precipitation,
            visibilityM = visibility,
            uvIndex = h.median("uv_index", i),
            dewPointC = h.median("dew_point_2m", i) ?: return@mapIndexedNotNull null,
            windKmh = h.median("wind_speed_10m", i) ?: return@mapIndexedNotNull null,
            windFromDeg = h.direction(i) ?: return@mapIndexedNotNull null,
            gustKmh = h.median("wind_gusts_10m", i),
            isDay = (h.first("is_day", i) ?: return@mapIndexedNotNull null) >= 0.5,
        )
    }

    private fun parseDays(d: Section): List<OmDay> = d.times().mapIndexedNotNull { i, raw ->
        val (code, condition) = d.dailyCondition(i) ?: return@mapIndexedNotNull null
        OmDay(
            date = catchingOrNull { LocalDate.parse(raw) } ?: return@mapIndexedNotNull null,
            lowC = d.median("temperature_2m_min", i) ?: return@mapIndexedNotNull null,
            highC = d.median("temperature_2m_max", i) ?: return@mapIndexedNotNull null,
            weatherCode = code,
            condition = condition,
            rainChancePct = d.median("precipitation_probability_max", i)?.roundToInt(),
            rainMm = d.median("precipitation_sum", i),
            uvMax = d.median("uv_index_max", i),
            sunrise = d.firstText("sunrise", i)?.let { catchingOrNull { LocalDateTime.parse(it).toLocalTime() } }
                ?: return@mapIndexedNotNull null,
            sunset = d.firstText("sunset", i)?.let { catchingOrNull { LocalDateTime.parse(it).toLocalTime() } }
                ?: return@mapIndexedNotNull null,
        )
    }

    private fun parseQuarters(q: Section): List<OmQuarter> = q.times().mapIndexedNotNull { i, raw ->
        OmQuarter(
            time = catchingOrNull { LocalDateTime.parse(raw) } ?: return@mapIndexedNotNull null,
            precipitationMm = q.median("precipitation", i) ?: return@mapIndexedNotNull null,
        )
    }

    private fun parseHourlyAqi(a: Section): Map<LocalDateTime, Int> = a.times().mapIndexedNotNull { i, raw ->
        val time = catchingOrNull { LocalDateTime.parse(raw) } ?: return@mapIndexedNotNull null
        val aqi = a.median("us_aqi", i)?.roundToInt() ?: return@mapIndexedNotNull null
        time to aqi
    }.toMap()

    private fun Double.roundToInt(): Int = Math.round(this).toInt()

    /**
     * One block of the response (`hourly`, `daily` or `minutely_15`).
     * Looks a variable up as its plain name and as `<name>_<model>` for every model.
     */
    private class Section(private val obj: JsonObject) {

        fun times(): List<String> = obj["time"].asArray()?.map { it.text().orEmpty() }.orEmpty()

        /**
         * The value for [name] at [i] under every candidate key: the plain name, then each model
         * in [MODELS] order. Always the same length, with null for a key the response lacks, so
         * lists for different variables line up model by model.
         */
        fun values(name: String, i: Int): List<Double?> =
            keys(name).map { key -> obj[key]?.asArray()?.getOrNull(i).number() }

        fun median(name: String, i: Int): Double? = ModelBlend.median(values(name, i))

        fun first(name: String, i: Int): Double? = values(name, i).firstNotNullOfOrNull { it }

        fun firstText(name: String, i: Int): String? = keys(name).firstNotNullOfOrNull { key ->
            obj[key]?.asArray()?.getOrNull(i).text()?.takeIf { it.isNotBlank() }
        }

        fun direction(i: Int): Int? =
            ModelBlend.direction(values("wind_direction_10m", i), values("wind_speed_10m", i))

        /**
         * The most common condition across the models for hour [i], each model judged on its own
         * code, visibility and rain; returns the code of a model that agrees, with the condition.
         */
        fun condition(i: Int): Pair<Int, Condition>? {
            val codes = values("weather_code", i)
            val vis = values("visibility", i)
            val rain = values("precipitation", i)
            val perModel = codes.mapIndexed { m, code ->
                code?.let { wmoCondition(it.roundToInt(), vis.getOrNull(m), raining = (rain.getOrNull(m) ?: 0.0) > 0.0) }
            }
            return pick(codes, perModel)
        }

        /** As [condition], for a day: codes only (a day's visibility and rain don't say haze). */
        fun dailyCondition(i: Int): Pair<Int, Condition>? {
            val codes = values("weather_code", i)
            return pick(codes, codes.map { code -> code?.let { wmoCondition(it.roundToInt(), null, raining = false) } })
        }

        /** The most common of [perModel], preferring the first model that has one (`best_match`). */
        private fun pick(codes: List<Double?>, perModel: List<Condition?>): Pair<Int, Condition>? {
            val chosen = ModelBlend.mode(perModel, perModel.firstNotNullOfOrNull { it }) ?: return null
            val code = codes[perModel.indexOf(chosen)] ?: return null
            return code.roundToInt() to chosen
        }

        /** Every candidate key for [name], present or not: plain, then one per model. */
        private fun keys(name: String): List<String> = listOf(name) + MODELS.map { "${name}_$it" }
    }
}
