package com.iwankurnia.weather.widget

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.iwankurnia.weather.MainActivity
import com.iwankurnia.weather.data.PlaceTarget
import com.iwankurnia.weather.data.weatherRepositoryProvider
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.icons.weatherIconRes
import kotlin.math.roundToInt
import androidx.glance.color.ColorProvider as dayNightColorProvider

/** Opacity at or below which widget text turns white over the wallpaper. */
const val WHITE_TEXT_MAX_OPACITY = 40

/**
 * How a widget is drawn for its background opacity.
 *
 * At 40% or lower ([whiteWithShadow]) the mockup turns the text white with a soft shadow.
 * Glance has no text shadow, so the widgets approximate it: white text, plus a subtle dark
 * translucent disc behind the weather icon and a dark translucent "feels like" pill. The clock in the large
 * widget is a real `TextClock`, so it gets a true shadow from `widget_clock.xml`.
 */
data class WidgetTextStyle(
    /** Background alpha, 0 to 1. */
    val backgroundAlpha: Float,
    val whiteWithShadow: Boolean,
)

fun widgetTextStyle(opacityPct: Int): WidgetTextStyle {
    val pct = opacityPct.coerceIn(0, 100)
    return WidgetTextStyle(backgroundAlpha = pct / 100f, whiteWithShadow = pct <= WHITE_TEXT_MAX_OPACITY)
}

/** Whole degrees in the phone's unit, e.g. 33.4 → "33°", never "-0°". */
fun formatDegrees(celsius: Double): String = com.iwankurnia.weather.ui.degrees(celsius)

/** What a widget needs from outside its own settings. */
internal data class WidgetState(
    /** Null when the app hasn't been set up or has nothing cached yet. */
    val snapshot: WeatherSnapshot?,
    /** True without "Allow all the time" location: the area may be where the phone last was. */
    val locationMayBeStale: Boolean,
    /** True with normal location access, so a first refresh can find the area on its own. */
    val canLocate: Boolean = false,
)

/**
 * The widgets follow the app: they show the place last shown there, the current location or a
 * saved place. A saved place has fixed coordinates, so location access does not matter for it.
 */
internal suspend fun loadWidgetState(context: Context): WidgetState {
    com.iwankurnia.weather.ui.Units.refresh()
    val provider = context.weatherRepositoryProvider()
    val target = runCatching { provider?.placesStore?.load()?.lastShownTarget }.getOrNull() ?: PlaceTarget.Current
    val snapshot = runCatching { provider?.snapshotCache?.snapshot(target.key) }.getOrNull()
    if (target is PlaceTarget.Saved) return WidgetState(snapshot = snapshot, locationMayBeStale = false, canLocate = true)
    fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    return WidgetState(
        snapshot = snapshot,
        locationMayBeStale = !granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
        canLocate = granted(Manifest.permission.ACCESS_COARSE_LOCATION) ||
            granted(Manifest.permission.ACCESS_FINE_LOCATION),
    )
}

/** Small hint shown under the area name when background location is refused. */
internal const val LOCATION_STALE_TEXT = "Location may be out of date"

internal const val SET_UP_TEXT = "Open Weather to set up"

internal const val UPDATING_TEXT = "Updating…"

internal fun WidgetState.areaLine(): String = snapshot?.place?.areaName.orEmpty()

/** The "out of date" hint, or null while the area is kept current. */
internal fun WidgetState.staleHint(): String? = if (locationMayBeStale) LOCATION_STALE_TEXT else null

/**
 * Shown while there is nothing cached: with location access the first refresh is on its way,
 * otherwise the app has to be opened first.
 */
internal fun WidgetState.placeholderText(): String = if (canLocate) UPDATING_TEXT else SET_UP_TEXT

/**
 * Collects the widget's state and opacity so a running Glance session redraws when the cache
 * is refreshed ([WidgetUpdater.refreshes]) or the opacity changes.
 */
@Composable
internal fun rememberWidgetInputs(
    context: Context,
    appWidgetId: Int,
    initialState: WidgetState,
    initialOpacity: Int,
): Pair<WidgetState, Int> {
    val refreshes by WidgetUpdater.refreshes.collectAsState()
    val state by produceState(initialState, refreshes) { value = loadWidgetState(context) }
    val opacityFlow = remember(appWidgetId) { WidgetPrefs.opacityFlow(context, appWidgetId) }
    val opacity by opacityFlow.collectAsState(initialOpacity)
    return state to opacity
}

/** The widget's colours: the system (wallpaper) scheme, or white over the wallpaper at low opacity. */
internal class WidgetColours(
    val background: ColorProvider,
    val text: ColorProvider,
    val subtle: ColorProvider,
    val pill: ColorProvider,
    val onPill: ColorProvider,
    /** The disc behind the condition icon ([iconBackdropFor]); null draws the bare icon. */
    val iconBackdrop: ColorProvider?,
    /** Dark translucent backdrop behind small text over the wallpaper; null when not needed. */
    val textBackdrop: ColorProvider?,
    /** The strip's thin divider line. */
    val divider: ColorProvider,
    /** Text colour as day and night ARGB ints, for the RemoteViews clock. */
    val textDayNight: Pair<Int, Int>,
)

/**
 * What sits behind the condition icon. The icons are drawn for the app's coloured skies: a white
 * cloud and a pale moon, which vanish on a near-white surface. So the icon always gets a backdrop
 * that sets it off, in the widget and in the setup preview alike.
 */
internal enum class IconBackdrop {
    /** A dark translucent disc, standing in for a shadow over the wallpaper (40% or lower). */
    SHADOW,

    /** A disc in the system accent colour, on the light (day) surface. */
    TINT,

    /** Nothing: the dark (night) surface already sets the icon off. */
    NONE,
}

internal fun iconBackdropFor(style: WidgetTextStyle, night: Boolean): IconBackdrop = when {
    style.whiteWithShadow -> IconBackdrop.SHADOW
    night -> IconBackdrop.NONE
    else -> IconBackdrop.TINT
}

/** Alpha of the dark discs and pills that stand in for a text shadow over the wallpaper. */
internal const val SHADOW_ALPHA = 0.25f

/** Alpha of the accent-coloured disc behind the icon on a light surface. */
internal const val ICON_TINT_ALPHA = 0.6f

/** Padding between the icon and the edge of its disc: tighter for the small inline icons. */
internal fun iconBackdropPadding(iconSize: Dp): Dp = if (iconSize <= 20.dp) 2.dp else 3.dp

/** Alpha of the strip's divider: on the surface, and white over the wallpaper. */
internal const val DIVIDER_ALPHA = 0.35f
internal const val DIVIDER_ALPHA_ON_WALLPAPER = 0.5f

@Composable
internal fun widgetColours(style: WidgetTextStyle): WidgetColours {
    val context = LocalContext.current
    val theme = GlanceTheme.colors
    // Surface, as in the mockup; kept as the live dynamic colour when fully opaque.
    val background = if (style.backgroundAlpha >= 1f) {
        theme.surface
    } else {
        theme.surface.withAlpha(context, style.backgroundAlpha)
    }
    return if (style.whiteWithShadow) {
        val white = ColorProvider(Color.White)
        val shadow = ColorProvider(Color.Black.copy(alpha = SHADOW_ALPHA))
        WidgetColours(
            background = background,
            text = white,
            subtle = white,
            pill = shadow,
            onPill = white,
            iconBackdrop = shadow,
            textBackdrop = shadow,
            divider = ColorProvider(Color.White.copy(alpha = DIVIDER_ALPHA_ON_WALLPAPER)),
            textDayNight = Color.White.toArgb() to Color.White.toArgb(),
        )
    } else {
        // Day: an accent disc ([IconBackdrop.TINT]); night: none, but the same space, so the
        // layout does not shift when the phone switches between light and dark.
        val accentDay = theme.primary.getColor(context.withNightMode(false))
        WidgetColours(
            background = background,
            text = theme.onSurface,
            subtle = theme.onSurfaceVariant,
            pill = theme.primaryContainer,
            onPill = theme.onPrimaryContainer,
            iconBackdrop = dayNightColorProvider(day = accentDay.copy(alpha = ICON_TINT_ALPHA), night = Color.Transparent),
            textBackdrop = null,
            divider = theme.onSurfaceVariant.withAlpha(context, DIVIDER_ALPHA),
            textDayNight = theme.onSurface.dayNightArgb(context),
        )
    }
}

/** Resolves a (possibly dynamic, day/night) colour and reapplies it with [alpha] for both modes. */
private fun ColorProvider.withAlpha(context: Context, alpha: Float): ColorProvider {
    val day = getColor(context.withNightMode(false)).copy(alpha = alpha)
    val night = getColor(context.withNightMode(true)).copy(alpha = alpha)
    return dayNightColorProvider(day = day, night = night)
}

private fun ColorProvider.dayNightArgb(context: Context): Pair<Int, Int> =
    getColor(context.withNightMode(false)).toArgb() to getColor(context.withNightMode(true)).toArgb()

private fun Context.withNightMode(night: Boolean): Context {
    val config = Configuration(resources.configuration)
    val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
    config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
    return createConfigurationContext(config)
}

internal fun textStyle(
    colour: ColorProvider,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
) = TextStyle(color = colour, fontSize = size, fontWeight = weight, textAlign = align)

/** Opens the app; every part of both widgets uses it. */
internal fun GlanceModifier.opensApp(): GlanceModifier = clickable(actionStartActivity<MainActivity>())

/**
 * The widget's own corner radius as Android sets it (28 dp on Pixel's Android 16 launcher; other
 * launchers choose their own), so widgets line up with the system's and other apps' widgets.
 */
internal fun GlanceModifier.systemWidgetCorners(): GlanceModifier =
    appWidgetBackground().cornerRadius(android.R.dimen.system_app_widget_background_radius)

/** The rounded card behind each widget, with the opacity applied to its colour. */
internal fun GlanceModifier.widgetCard(colours: WidgetColours, padding: Dp): GlanceModifier =
    widgetCard(colours, horizontal = padding, vertical = padding)

internal fun GlanceModifier.widgetCard(colours: WidgetColours, horizontal: Dp, vertical: Dp): GlanceModifier =
    fillMaxSize().systemWidgetCorners().background(colours.background)
        .padding(horizontal = horizontal, vertical = vertical).opensApp()

@Composable
internal fun WeatherIcon(snapshot: WeatherSnapshot, colours: WidgetColours, size: Dp) {
    val now = snapshot.now
    val image = @Composable {
        Image(
            provider = ImageProvider(weatherIconRes(now.condition, now.isDay)),
            contentDescription = conditionLabel(now.condition, now.isDay),
            modifier = GlanceModifier.size(size),
        )
    }
    val backdrop = colours.iconBackdrop
    if (backdrop == null) {
        image()
    } else {
        val pad = iconBackdropPadding(size)
        Box(
            modifier = GlanceModifier.background(backdrop).cornerRadius(size / 2 + pad).padding(pad),
            contentAlignment = Alignment.Center,
        ) { image() }
    }
}

/** "Feels 39°" in a pill. */
@Composable
internal fun FeelsPill(snapshot: WeatherSnapshot, colours: WidgetColours) {
    Box(
        modifier = GlanceModifier.background(colours.pill).cornerRadius(999.dp).padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = "Feels ${formatDegrees(snapshot.now.feelsLikeC)}",
            style = textStyle(colours.onPill, 11.sp, FontWeight.Medium),
            maxLines = 1,
        )
    }
}

/** Shown before there is anything cached: [WidgetState.placeholderText]. */
@Composable
internal fun Placeholder(text: String, colours: WidgetColours) {
    Box(modifier = GlanceModifier.widgetCard(colours, 16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = textStyle(colours.text, 14.sp, FontWeight.Medium, TextAlign.Center))
    }
}

/**
 * The small "Location may be out of date" line. Over the wallpaper it sits on the same dark
 * translucent backdrop as the icon and the pills, so it stays readable at every opacity.
 */
@Composable
internal fun StaleHint(text: String, colours: WidgetColours, maxLines: Int = 1) {
    val label = @Composable {
        Text(text, style = textStyle(colours.subtle, 10.sp, FontWeight.Medium), maxLines = maxLines)
    }
    val backdrop = colours.textBackdrop
    if (backdrop == null) {
        label()
    } else {
        Box(
            modifier = GlanceModifier.background(backdrop)
                .cornerRadius(android.R.dimen.system_app_widget_inner_radius)
                .padding(horizontal = 6.dp, vertical = 1.dp),
        ) {
            label()
        }
    }
}
