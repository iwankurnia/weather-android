package com.iwankurnia.weather.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.icons.conditionLabel

/**
 * The 4×2 widget on the app's own weather background instead of system colours: a still frame of
 * the sky for the current weather and time of day, redrawn with each refresh (so the rain and the
 * bolt land somewhere new). Same content and resizing as the large widget; the opacity setting
 * fades the scene, leaving white text on the wallpaper at 0%.
 */
class SceneWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val initialState = loadWidgetState(context)
        val initialOpacity = WidgetPrefs.opacity(context, appWidgetId)
        provideContent {
            val (state, opacity) = rememberWidgetInputs(context, appWidgetId, initialState, initialOpacity)
            GlanceTheme { SceneContent(state, opacity) }
        }
    }
}

/**
 * White text, with translucent white pills, over the scene. No condition icon: as in the
 * mockup, the scene itself shows the weather (the setup preview matches).
 */
private val SceneColours = WidgetColours(
    background = ColorProvider(Color.Transparent),
    text = ColorProvider(Color.White),
    subtle = ColorProvider(Color(0xE6FFFFFF)),
    pill = ColorProvider(Color(0x38FFFFFF)),
    onPill = ColorProvider(Color.White),
    iconBackdrop = null,
    textBackdrop = null,
    divider = ColorProvider(Color.White.copy(alpha = DIVIDER_ALPHA_ON_WALLPAPER)),
    textDayNight = 0xFFFFFFFF.toInt() to 0xFFFFFFFF.toInt(),
)

/** The scene's clock is the shadowed white TextClock, whatever the opacity. */
private val SceneClockStyle = widgetTextStyle(0)

@Composable
internal fun SceneContent(state: WidgetState, opacityPct: Int) {
    val snapshot = state.snapshot
        ?: return Placeholder(state.placeholderText(), widgetColours(widgetTextStyle(100)))
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val fontScale = context.resources.configuration.fontScale
    val now = snapshot.now
    val text = sceneTextOf(state, snapshot)
    val bitmap = remember(snapshot.fetchedAt, now.condition, now.isDay, size, opacityPct, text, fontScale) {
        sceneBitmapSizeOrNull(size.width.value, size.height.value, density)?.let { (w, h) ->
            val zones = sceneTextZones(size.width.value, size.height.value, fontScale, text)
            renderScene(now.condition, now.isDay, w, h, seed = snapshot.fetchedAt.epochSecond.toInt(), alpha = opacityPct / 100f, textZones = zones)
        }
    }
    Box(modifier = GlanceModifier.fillMaxSize().systemWidgetCorners().opensApp()) {
        if (bitmap != null) {
            Image(
                provider = ImageProvider(bitmap),
                contentDescription = null,
                modifier = GlanceModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
        when (largeLayoutFor(size.width.value, size.height.value)) {
            LargeLayout.ROW -> SceneRow(snapshot, sceneRowShowsFeels(size.width.value), isCompactRow(size.height.value))
            LargeLayout.ROOMY -> SceneCard(state, snapshot, ROOMY_SCENE)
            else -> SceneCard(state, snapshot, STANDARD_SCENE)
        }
    }
}

private class SceneScale(val clockSp: Float, val dateSp: Float, val temperature: TextUnit, val label: TextUnit, val padding: Dp, val showSummary: Boolean)

private val STANDARD_SCENE = SceneScale(38f, 12f, 34.sp, 11.sp, 16.dp, showSummary = false)
private val ROOMY_SCENE = SceneScale(52f, 14f, 46.sp, 13.sp, 20.dp, showSummary = true)

/** One cell tall: time on the left; temperature and "feels like" (when it fits) on the right. */
@Composable
private fun SceneRow(snapshot: WeatherSnapshot, showFeels: Boolean, compact: Boolean) {
    Row(modifier = GlanceModifier.fillMaxSize().padding(horizontal = ROW_PADDING_DP.dp), verticalAlignment = Alignment.CenterVertically) {
        AndroidRemoteViews(
            remoteViews = clockViews(LocalContext.current, SceneClockStyle, SceneColours, timeSp = rowSp(compact), dateSp = 0f),
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(formatDegrees(snapshot.now.temperatureC), style = textStyle(SceneColours.text, rowSp(compact).sp), maxLines = 1)
        if (showFeels) {
            Spacer(GlanceModifier.width(8.dp))
            FeelsPill(snapshot, SceneColours)
        }
    }
}

private const val ROW_PADDING_DP = 14f

/** Time and temperature size in the one-row layout. */
private fun rowSp(compact: Boolean): Float = if (compact) 24f else 30f

@Composable
private fun SceneCard(state: WidgetState, snapshot: WeatherSnapshot, scale: SceneScale) {
    val now = snapshot.now
    Column(modifier = GlanceModifier.fillMaxSize().padding(scale.padding)) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(state.areaLine(), style = textStyle(SceneColours.text, scale.label, FontWeight.Medium), maxLines = 1)
                state.staleHint()?.let { hint ->
                    Spacer(GlanceModifier.height(2.dp))
                    Text(hint, style = textStyle(SceneColours.subtle, 10.sp, FontWeight.Medium), maxLines = 1)
                }
            }
            Text(
                sceneTodayLine(snapshot),
                style = textStyle(SceneColours.text, scale.label, FontWeight.Medium, TextAlign.End),
                maxLines = 1,
            )
        }
        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            AndroidRemoteViews(
                remoteViews = clockViews(LocalContext.current, SceneClockStyle, SceneColours, scale.clockSp, scale.dateSp),
                modifier = GlanceModifier.defaultWeight(),
            )
            Column(horizontalAlignment = Alignment.End) {
                Text(formatDegrees(now.temperatureC), style = textStyle(SceneColours.text, scale.temperature), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                FeelsPill(snapshot, SceneColours)
            }
        }
        if (scale.showSummary) {
            Text(snapshot.summary, style = textStyle(SceneColours.subtle, scale.label, FontWeight.Medium), maxLines = 2)
        }
    }
}

/** "Partly cloudy · H34° L25°". */
private fun sceneTodayLine(snapshot: WeatherSnapshot): String {
    val now = snapshot.now
    return "${conditionLabel(now.condition, now.isDay)} · H${formatDegrees(snapshot.todayHighC)} L${formatDegrees(snapshot.todayLowC)}"
}

/** What the scene widget writes over the sky, so the moon and stars can keep out of it. */
internal data class SceneText(
    val area: String,
    val today: String,
    val temperature: String,
    val feels: String,
    val staleHint: String?,
    val summary: String,
)

internal fun sceneTextOf(state: WidgetState, snapshot: WeatherSnapshot): SceneText = SceneText(
    area = state.areaLine(),
    today = sceneTodayLine(snapshot),
    temperature = formatDegrees(snapshot.now.temperatureC),
    feels = "Feels ${formatDegrees(snapshot.now.feelsLikeC)}",
    staleHint = state.staleHint(),
    summary = snapshot.summary,
)

/*
 * Rough text metrics, erring wide: Roboto averages a little over half an em per character, and
 * a line is about 1.2 em tall. The widget cannot measure its own text, so the sky keeps a margin.
 */
private const val CHAR_EM = 0.58f
private const val DIGIT_EM = 0.6f
private const val LINE_EM = 1.2f

/** Characters in the clock's time ("12:41") and its longest date ("Wednesday, 30 September"). */
private const val CLOCK_CHARS = 5
private const val LONGEST_DATE_CHARS = 23

/** The "feels like" pill: 11 sp text with 9 dp either side and 3 dp above and below. */
private const val PILL_SP = 11f

/**
 * Where [SceneCard] and [SceneRow] put their text on a [widthDp]×[heightDp] widget, as
 * [SceneZone]s for the renderer to keep the sky art out of.
 */
internal fun sceneTextZones(widthDp: Float, heightDp: Float, fontScale: Float, text: SceneText): List<SceneZone> {
    if (widthDp <= 0f || heightDp <= 0f) return emptyList()
    val zones = mutableListOf<SceneZone>()
    fun add(left: Float, top: Float, right: Float, bottom: Float) {
        zones += SceneZone(left / widthDp, top / heightDp, right / widthDp, bottom / heightDp)
    }
    fun width(s: String, sp: Float) = s.length * CHAR_EM * sp * fontScale
    fun line(sp: Float) = LINE_EM * sp * fontScale
    val pillWidth = width(text.feels, PILL_SP) + 18f
    val pillHeight = line(PILL_SP) + 6f

    val layout = largeLayoutFor(widthDp, heightDp)
    if (layout == LargeLayout.ROW) {
        val compact = isCompactRow(heightDp)
        val sp = rowSp(compact)
        val p = ROW_PADDING_DP
        val mid = heightDp / 2
        val timeHeight = line(sp)
        add(p, mid - timeHeight / 2, p + CLOCK_CHARS * DIGIT_EM * sp * fontScale, mid + timeHeight / 2)
        var right = widthDp - p
        if (sceneRowShowsFeels(widthDp)) {
            add(right - pillWidth, mid - pillHeight / 2, right, mid + pillHeight / 2)
            right -= pillWidth + 8f
        }
        add(right - width(text.temperature, sp), mid - timeHeight / 2, right, mid + timeHeight / 2)
        return zones
    }

    val scale = if (layout == LargeLayout.ROOMY) ROOMY_SCENE else STANDARD_SCENE
    val p = scale.padding.value
    val label = scale.label.value
    val labelHeight = line(label)
    // Top row: the area (and the stale hint under it) on the left, today on the right.
    val hintHeight = if (text.staleHint != null) 2f + line(10f) else 0f
    val areaWidth = maxOf(width(text.area, label), text.staleHint?.let { width(it, 10f) } ?: 0f)
    add(p, p, minOf(p + areaWidth, widthDp - p), p + labelHeight + hintHeight)
    add(maxOf(p, widthDp - p - width(text.today, label)), p, widthDp - p, p + labelHeight)
    val middleTop = p + labelHeight + hintHeight
    // The summary along the bottom, when there is room for it.
    var middleBottom = heightDp - p
    if (scale.showSummary) {
        val summaryWidth = width(text.summary, label)
        val lines = if (summaryWidth > widthDp - 2 * p) 2 else 1
        middleBottom -= lines * labelHeight
        add(p, middleBottom, minOf(widthDp - p, p + summaryWidth), heightDp - p)
    }
    val mid = (middleTop + middleBottom) / 2
    // The clock on the left: time over date, centred in the middle row.
    val timeHeight = line(scale.clockSp)
    val dateHeight = 4f + line(scale.dateSp)
    val clockTop = mid - (timeHeight + dateHeight) / 2
    add(p, clockTop, p + CLOCK_CHARS * DIGIT_EM * scale.clockSp * fontScale, clockTop + timeHeight)
    add(p, clockTop + timeHeight, p + LONGEST_DATE_CHARS * CHAR_EM * scale.dateSp * fontScale, clockTop + timeHeight + dateHeight)
    // The temperature over the pill on the right.
    val temperatureSp = scale.temperature.value
    val temperatureHeight = line(temperatureSp)
    val columnTop = mid - (temperatureHeight + 4f + pillHeight) / 2
    add(widthDp - p - width(text.temperature, temperatureSp), columnTop, widthDp - p, columnTop + temperatureHeight)
    val pillTop = columnTop + temperatureHeight + 4f
    add(widthDp - p - pillWidth, pillTop, widthDp - p, pillTop + pillHeight)
    return zones
}
