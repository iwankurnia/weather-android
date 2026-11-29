package com.iwankurnia.weather.data.source

import com.iwankurnia.weather.model.Condition

/** Below this visibility, a dry hour counts as haze. */
private const val HAZE_VISIBILITY_M = 5_000.0

/**
 * Maps a WMO weather code from Open-Meteo to one of the six conditions.
 *
 * Fog codes 45 and 48 are haze, and so is any dry hour with visibility under 5 km.
 * Rain and thunderstorm codes always win. Other codes become [Condition.CLOUDY].
 */
fun wmoCondition(code: Int, visibilityM: Double?, raining: Boolean): Condition = when (code) {
    in 95..99 -> Condition.THUNDERSTORM
    in 51..67, in 80..82 -> Condition.RAIN
    45, 48 -> Condition.HAZE
    else -> when {
        !raining && visibilityM != null && visibilityM < HAZE_VISIBILITY_M -> Condition.HAZE
        code == 0 -> Condition.CLEAR
        code == 1 || code == 2 -> Condition.PARTLY_CLOUDY
        else -> Condition.CLOUDY
    }
}

private val METAR_RAIN = listOf("RA", "DZ", "SH", "GR", "GS", "UP")
private val METAR_HAZE = listOf("FG", "BR", "HZ", "FU", "DU", "SA", "VA")
private val METAR_SNOW = listOf("SN", "SG", "PL", "IC")

/**
 * The condition at an airport from its METAR weather string ([wx], e.g. "-RA BR") and total
 * cloud cover ([cover]: SKC, CLR, NSC, NCD, CAVOK, FEW, SCT, BKN, OVC, OVX).
 *
 * Weather "in the vicinity" (VC…) is not at the station and is ignored. Thunder wins, then
 * rain, then haze or fog; a dry report with visibility under 5 km is haze, as for the models.
 * Otherwise the cloud cover decides: FEW or less is clear, SCT partly cloudy, BKN or OVC cloudy.
 * Null when the report gives neither weather nor cloud.
 */
fun metarCondition(wx: String?, cover: String?, visibilityKm: Double?): Condition? {
    val groups = wx.orEmpty().split(' ').map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("VC") }
    val precipitating = groups.any { g -> METAR_RAIN.any { it in g } }
    return when {
        groups.any { "TS" in it } -> Condition.THUNDERSTORM
        precipitating -> Condition.RAIN
        groups.any { g -> METAR_HAZE.any { it in g } } -> Condition.HAZE
        // No snow family yet: cloudy, matching how the WMO snow codes map.
        groups.any { g -> METAR_SNOW.any { it in g } } -> Condition.CLOUDY
        visibilityKm != null && visibilityKm * 1000.0 < HAZE_VISIBILITY_M -> Condition.HAZE
        else -> when (cover?.trim()?.uppercase()) {
            "SKC", "CLR", "NSC", "NCD", "CAVOK", "FEW" -> Condition.CLEAR
            "SCT" -> Condition.PARTLY_CLOUDY
            "BKN", "OVC", "OVX" -> Condition.CLOUDY
            else -> null
        }
    }
}
