package com.iwankurnia.weather.domain

import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.ForecastStep
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val hourMinute = DateTimeFormatter.ofPattern("HH:mm")

/**
 * The one-line forecast summary over the [SUMMARY_LOOKAHEAD_HOURS] after [now].
 *
 * Each step covers the time until the next one (hourly steps: one hour; the last step is assumed
 * as long as the one before it). A step that started before [now] but hasn't ended yet counts as
 * "now"; steps already over are ignored. [feelsLike] gives "feels like" per step time; a step
 * without one never counts as very hot. When heat ends before the rain starts, only the rain is
 * mentioned.
 */
fun summaryLine(
    steps: List<ForecastStep>,
    feelsLike: List<Pair<LocalDateTime, Double>>,
    now: LocalDateTime,
): String {
    val dry = "Dry for the next few hours."
    val stepHours = steps.zipWithNext { a, b -> java.time.Duration.between(a.time, b.time).toHours() }
        .firstOrNull { it > 0 } ?: 1L
    val window = steps.filter {
        it.time.plusHours(stepHours) > now && it.time < now.plusHours(SUMMARY_LOOKAHEAD_HOURS)
    }
    if (window.isEmpty()) return dry

    val feels = feelsLike.toMap()
    fun isVeryHot(step: ForecastStep) = (feels[step.time] ?: Double.NEGATIVE_INFINITY) >= VERY_HOT_FEELS_C

    // The step covering now shows what the hero shows (often a real airport report), so only
    // its condition counts: a 60% chance must not say "Rain likely now." under a clear sky.
    val rainIndex = window.indexOfFirst { step ->
        if (step.time <= now) step.condition == Condition.RAIN || step.condition == Condition.THUNDERSTORM else isRainLikely(step)
    }
    val coolIndex = window.indexOfFirst { !isVeryHot(it) }
    val hotNow = coolIndex != 0

    return when {
        rainIndex == 0 && window[0].time <= now -> "Rain likely now."
        rainIndex > 0 && hotNow && (coolIndex == -1 || coolIndex >= rainIndex) ->
            "Rain likely from around ${window[rainIndex].time.format(hourMinute)}. Very hot until then."
        rainIndex >= 0 -> "Rain likely from around ${window[rainIndex].time.format(hourMinute)}."
        hotNow && coolIndex == -1 -> "Very hot for the next few hours."
        hotNow -> "Very hot until ${window[coolIndex].time.format(hourMinute)}."
        else -> dry
    }
}

private fun isRainLikely(step: ForecastStep): Boolean =
    step.condition == Condition.RAIN ||
        step.condition == Condition.THUNDERSTORM ||
        (step.rainChancePct ?: 0) >= RAIN_LIKELY_PCT
