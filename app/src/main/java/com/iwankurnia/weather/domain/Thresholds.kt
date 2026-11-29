package com.iwankurnia.weather.domain

// The only place these tuning values live, so they are easy to adjust after a week of use.

/** Chance of rain (%) at or above which rain counts as "likely". */
const val RAIN_LIKELY_PCT = 50

/** "Feels like" (°C) at or above which it counts as "very hot". */
const val VERY_HOT_FEELS_C = 38.0

/** How far ahead the forecast summary line looks. */
const val SUMMARY_LOOKAHEAD_HOURS = 12L

/** Furthest an airport may be for its report to set "now". */
const val METAR_MAX_KM = 25.0

/** Oldest an airport report may be for it to set "now". */
const val METAR_MAX_AGE_MINUTES = 90L

/** Over how many hours the airport's difference from the models fades out of the forecast. */
const val METAR_FADE_HOURS = 3L

/** How far ahead the "rain starting in about…" line looks. */
const val NEXT_RAIN_LOOKAHEAD_MINUTES = 120L

/** Rain (mm) in a 15-minute slot at or above which that slot counts as rainy. */
const val RAIN_QUARTER_MM = 0.1
