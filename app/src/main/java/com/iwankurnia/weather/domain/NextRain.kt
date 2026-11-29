package com.iwankurnia.weather.domain

import com.iwankurnia.weather.data.source.OmQuarter
import java.time.Duration
import java.time.LocalDateTime

private const val QUARTER_MINUTES = 15L

/**
 * "Rain starting in about 20 minutes." or "Rain stopping in about 45 minutes." from the
 * 15-minute rain forecast, when the change happens within [NEXT_RAIN_LOOKAHEAD_MINUTES] of [now];
 * otherwise null, and the hourly summary line is used instead.
 *
 * The slot containing [now] says whether it is raining now. Minutes are counted from [now] to
 * the start of the first slot that differs, rounded up to five, and never less than five.
 * When [observedRaining] (from an airport report) disagrees with that slot, the line is left out
 * rather than guessing which is right.
 */
fun nextRainLine(quarters: List<OmQuarter>, now: LocalDateTime, observedRaining: Boolean? = null): String? {
    val sorted = quarters.sortedBy { it.time }
    val current = sorted.lastOrNull { it.time <= now && it.time.plusMinutes(QUARTER_MINUTES) > now } ?: return null
    val rainingNow = current.precipitationMm >= RAIN_QUARTER_MM
    if (observedRaining != null && observedRaining != rainingNow) return null
    val horizon = now.plusMinutes(NEXT_RAIN_LOOKAHEAD_MINUTES)
    val change = sorted.firstOrNull {
        it.time > current.time && it.time <= horizon && (it.precipitationMm >= RAIN_QUARTER_MM) != rainingNow
    } ?: return null

    val minutes = Duration.between(now, change.time).toMinutes().coerceAtLeast(1)
    val rounded = ((minutes + 4) / 5 * 5).coerceAtLeast(5)
    return if (rainingNow) "Rain stopping in about $rounded minutes." else "Rain starting in about $rounded minutes."
}
