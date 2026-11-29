package com.iwankurnia.weather.ui.icons

import androidx.annotation.DrawableRes
import com.iwankurnia.weather.R
import com.iwankurnia.weather.model.Condition

/**
 * The weather icon for a condition. Vector drawables so both Compose (painterResource)
 * and Glance widgets (ImageProvider) use the same artwork.
 * [showers] picks the sun/moon-with-rain icon for light rain in the forecast row.
 * [onLight] picks the variant with darker clouds, moon and haze lines for light card surfaces
 * (Material You light mode), where the white clouds would disappear.
 */
@DrawableRes
fun weatherIconRes(condition: Condition, isDay: Boolean, showers: Boolean = false, onLight: Boolean = false): Int {
    val base = baseIconRes(condition, isDay, showers)
    return if (onLight) ON_LIGHT[base] ?: base else base
}

private val ON_LIGHT = mapOf(
    R.drawable.wx_clear_day to R.drawable.wx_clear_day_onlight,
    R.drawable.wx_clear_night to R.drawable.wx_clear_night_onlight,
    R.drawable.wx_partly_day to R.drawable.wx_partly_day_onlight,
    R.drawable.wx_partly_night to R.drawable.wx_partly_night_onlight,
    R.drawable.wx_cloudy to R.drawable.wx_cloudy_onlight,
    R.drawable.wx_rain to R.drawable.wx_rain_onlight,
    R.drawable.wx_showers_day to R.drawable.wx_showers_day_onlight,
    R.drawable.wx_showers_night to R.drawable.wx_showers_night_onlight,
    R.drawable.wx_storm to R.drawable.wx_storm_onlight,
    R.drawable.wx_haze_day to R.drawable.wx_haze_day_onlight,
    R.drawable.wx_haze_night to R.drawable.wx_haze_night_onlight,
)

@DrawableRes
private fun baseIconRes(condition: Condition, isDay: Boolean, showers: Boolean): Int = when (condition) {
    Condition.CLEAR -> if (isDay) R.drawable.wx_clear_day else R.drawable.wx_clear_night
    Condition.PARTLY_CLOUDY -> if (isDay) R.drawable.wx_partly_day else R.drawable.wx_partly_night
    Condition.CLOUDY -> R.drawable.wx_cloudy
    Condition.RAIN -> when {
        !showers -> R.drawable.wx_rain
        isDay -> R.drawable.wx_showers_day
        else -> R.drawable.wx_showers_night
    }
    Condition.THUNDERSTORM -> R.drawable.wx_storm
    Condition.HAZE -> if (isDay) R.drawable.wx_haze_day else R.drawable.wx_haze_night
}

/** Short English label for a condition, as shown on screen and in widgets. */
fun conditionLabel(condition: Condition, isDay: Boolean): String = when (condition) {
    Condition.CLEAR -> if (isDay) "Sunny" else "Clear"
    Condition.PARTLY_CLOUDY -> "Partly cloudy"
    Condition.CLOUDY -> "Cloudy"
    Condition.RAIN -> "Rain"
    Condition.THUNDERSTORM -> "Thunderstorm"
    Condition.HAZE -> "Haze"
}
