package com.iwankurnia.weather.domain

import com.iwankurnia.weather.model.Condition
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How one value is combined across the forecast models. Every function ignores missing values,
 * so a model without that variable (or past its range) simply doesn't vote.
 */
object ModelBlend {

    /** Severity, mildest first; breaks ties between equally common conditions. */
    private val SEVERITY = listOf(
        Condition.CLEAR,
        Condition.PARTLY_CLOUDY,
        Condition.CLOUDY,
        Condition.HAZE,
        Condition.RAIN,
        Condition.THUNDERSTORM,
    )

    /** The median of the present values, or null when there are none. */
    fun median(values: List<Double?>): Double? {
        val present = values.filterNotNull().filter { it.isFinite() }.sorted()
        if (present.isEmpty()) return null
        val mid = present.size / 2
        return if (present.size % 2 == 1) present[mid] else (present[mid - 1] + present[mid]) / 2.0
    }

    /**
     * The most common condition. A tie goes to [preferred] (the `best_match` model) when it is one
     * of the tied conditions, otherwise to the more severe one, so a split vote never hides rain.
     */
    fun mode(conditions: List<Condition?>, preferred: Condition?): Condition? {
        val counts = conditions.filterNotNull().groupingBy { it }.eachCount()
        if (counts.isEmpty()) return null
        val top = counts.values.max()
        val tied = counts.filterValues { it == top }.keys
        return if (preferred != null && preferred in tied) preferred else tied.maxBy { SEVERITY.indexOf(it) }
    }

    /**
     * Wind direction (degrees the wind blows from) as a speed-weighted vector average, so 350° and
     * 10° average to 0°, not 180°. With no speeds, every direction counts equally.
     */
    fun direction(directions: List<Double?>, speeds: List<Double?>): Int? {
        var x = 0.0
        var y = 0.0
        var any = false
        directions.forEachIndexed { i, deg ->
            if (deg == null || !deg.isFinite()) return@forEachIndexed
            val weight = speeds.getOrNull(i)?.takeIf { it.isFinite() && it > 0.0 } ?: 1.0
            val rad = Math.toRadians(deg)
            x += weight * sin(rad)
            y += weight * cos(rad)
            any = true
        }
        if (!any) return null
        if (hypot(x, y) < 1e-9) return directions.firstNotNullOfOrNull { it }?.roundToInt()?.mod(360)
        return Math.toDegrees(atan2(x, y)).roundToInt().mod(360)
    }
}
