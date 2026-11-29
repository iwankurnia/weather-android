package com.iwankurnia.weather.ui.background

import androidx.compose.ui.graphics.Color

/** Card and accent colours that suit one weather background. Produced by `cardTint` (plan Task 4). */
data class CardColours(
    val surface: Color,
    val onSurface: Color,
    val subtle: Color,
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color,
    /** Text drawn straight on the sky (hero temperature, headings). */
    val onSky: Color,
)

/**
 * The weather pages' card colours: the phone's Material You scheme (wallpaper colours), light or
 * dark with the system, so cards, pills and chips match the rest of Android. Only [CardColours.onSky]
 * (text drawn straight on the sky) still follows the weather background, which never changes
 * with the theme. Must be called inside [com.iwankurnia.weather.ui.theme.WeatherTheme].
 */
/** How opaque the weather pages' cards are: a little transparent. */
const val CARD_ALPHA = 0.70f

@androidx.compose.runtime.Composable
fun cardColours(condition: com.iwankurnia.weather.model.Condition, isDay: Boolean): CardColours {
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    return CardColours(
        // Slightly see-through, so the weather behind shows faintly (Iwan, 2026-11-30).
        surface = scheme.surfaceContainer.copy(alpha = CARD_ALPHA),
        onSurface = scheme.onSurface,
        subtle = scheme.onSurfaceVariant,
        primary = scheme.primary,
        onPrimary = scheme.onPrimary,
        container = scheme.secondaryContainer,
        onContainer = scheme.onSecondaryContainer,
        onSky = cardTint(condition, isDay).onSky,
    )
}
