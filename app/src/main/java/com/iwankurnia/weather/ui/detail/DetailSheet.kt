package com.iwankurnia.weather.ui.detail

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iwankurnia.weather.model.WeatherSnapshot
import com.iwankurnia.weather.ui.TemperatureUnit
import com.iwankurnia.weather.ui.Units
import com.iwankurnia.weather.ui.WindUnit
import com.iwankurnia.weather.ui.background.prefersDarkIcons
import com.iwankurnia.weather.ui.degrees
import com.iwankurnia.weather.ui.main.aqiColours
import com.iwankurnia.weather.ui.theme.WeatherText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A full-height detail sheet (layout A): title row, 10-day strip, headline, "Hour by hour" chart,
 * daily summary, "About" card and credit. [now] is the place's local time.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailSheet(
    kind: DetailKind,
    snapshot: WeatherSnapshot,
    initialDate: LocalDate,
    now: LocalDateTime,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dates = remember(kind, snapshot) { availableDates(kind, snapshot) }
    var selected by rememberSaveable(kind) {
        mutableStateOf(initialDate.takeIf { it in dates } ?: dates.firstOrNull() ?: now.toLocalDate())
    }
    val detail = remember(kind, snapshot, selected, now) { dayDetail(kind, snapshot, selected, now) }
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Never under the status bar, whose icons are set light for the dimmed screen above.
        modifier = Modifier.statusBarsPadding(),
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        // The sheet has its own window: light status icons over the dimmed screen above it, and
        // navigation icons that suit the sheet's own surface.
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = prefersDarkIcons(scheme.surfaceContainerLow),
        ),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(kindIcon(kind), contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    sheetTitle(kind, snapshot, now),
                    style = WeatherText.stateTitle.copy(fontSize = 22.sp),
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = scheme.onSurfaceVariant)
                }
            }

            DayStrip(snapshot.days.map { it.date }, dates.toSet(), selected, now.toLocalDate()) { selected = it }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(dayHeading(selected, now.toLocalDate()), style = WeatherText.tileLabel, color = scheme.onSurfaceVariant)
                // A long caption drops below the number as a whole rather than squeezing beside it.
                FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(detail.headline, style = WeatherText.tileBig.copy(fontSize = 44.sp, lineHeight = 48.sp), color = scheme.onSurface)
                    if (detail.caption.isNotEmpty()) {
                        Text(
                            detail.caption,
                            style = WeatherText.condition.copy(fontSize = 17.sp),
                            color = scheme.onSurface,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
                detail.detail?.let { Text(it, style = WeatherText.row, color = scheme.onSurfaceVariant) }
            }

            detail.banner?.let { Banner(it) }

            Card {
                CardTitle(Icons.Rounded.Schedule, if (kind == DetailKind.SUN) "Through the day" else "Hour by hour")
                if (kind == DetailKind.SUN) {
                    SunCurve(detail, now)
                } else {
                    KindChart(kind, detail, now)
                }
            }

            if (detail.facts.isNotEmpty()) FactsGrid(detail.facts)

            Card {
                CardTitle(Icons.Rounded.Notes, "Daily summary")
                Text(detail.summary, style = WeatherText.stateBody, color = scheme.onSurface)
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .border(BorderStroke(1.dp, scheme.outlineVariant), RoundedCornerShape(28.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CardTitle(Icons.Rounded.Info, aboutTitle(kind))
                Text(detail.about, style = WeatherText.stateBody, color = scheme.onSurfaceVariant)
            }

            Text(detail.credit, style = WeatherText.credits, color = scheme.onSurfaceVariant)
        }
    }
}

private fun kindIcon(kind: DetailKind): ImageVector = when (kind) {
    DetailKind.CONDITIONS -> Icons.Rounded.Thermostat
    DetailKind.UV -> Icons.Rounded.LightMode
    DetailKind.AIR -> Icons.Rounded.Masks
    DetailKind.HUMIDITY -> Icons.Rounded.WaterDrop
    DetailKind.WIND -> Icons.Rounded.Air
    DetailKind.RAINFALL -> Icons.Rounded.Umbrella
    DetailKind.SUN -> Icons.Rounded.WbTwilight
}

/** The Sun sheet follows its tile: "Sunset" while the sun is up, otherwise "Sunrise". */
private fun sheetTitle(kind: DetailKind, snapshot: WeatherSnapshot, now: LocalDateTime): String = when (kind) {
    DetailKind.CONDITIONS -> "Conditions"
    DetailKind.UV -> "UV index"
    DetailKind.AIR -> "Air quality"
    DetailKind.HUMIDITY -> "Humidity"
    DetailKind.WIND -> "Wind"
    DetailKind.RAINFALL -> "Rainfall"
    DetailKind.SUN -> now.toLocalTime().let {
        if (it >= snapshot.details.sunrise && it < snapshot.details.sunset) "Sunset" else "Sunrise"
    }
}

private fun aboutTitle(kind: DetailKind): String = when (kind) {
    DetailKind.CONDITIONS -> "About the forecast"
    DetailKind.UV -> "About the UV index"
    DetailKind.AIR -> "About air quality"
    DetailKind.HUMIDITY -> "About humidity"
    DetailKind.WIND -> "About wind"
    DetailKind.RAINFALL -> "About rainfall"
    DetailKind.SUN -> "About daylight"
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun CardTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(text, style = WeatherText.tileLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Banner(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(percent = 50))
            .background(scheme.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
        Text(text, style = WeatherText.chip, color = scheme.onSecondaryContainer)
    }
}

/** The next ten days as pills; days without data for this sheet are greyed and can't be picked. */
@Composable
private fun DayStrip(
    days: List<LocalDate>,
    enabled: Set<LocalDate>,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = days.indexOf(selected)
        if (index > 2) listState.animateScrollToItem(index - 2)
    }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(days, key = { _, d -> d.toString() }) { _, day ->
            val isSelected = day == selected
            val isEnabled = day in enabled
            val weekday = if (day == today) "Today" else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK)
            Column(
                Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (isSelected) scheme.primary else scheme.surfaceContainerHigh)
                    .clickable(enabled = isEnabled, role = Role.Tab) { onSelect(day) }
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val colour = when {
                    isSelected -> scheme.onPrimary
                    isEnabled -> scheme.onSurface
                    else -> scheme.onSurface.copy(alpha = 0.38f)
                }
                Text(weekday, style = WeatherText.pillLabel, color = colour)
                Text(day.dayOfMonth.toString(), style = WeatherText.pillTemperature, color = colour)
            }
        }
    }
}

@Composable
private fun FactsGrid(facts: List<Pair<String, String>>) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        facts.chunked(2).forEachIndexed { row, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                pair.forEach { (label, value) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(if (row == 0) 20.dp else 6.dp))
                            .background(scheme.surfaceContainer)
                            .padding(14.dp),
                    ) {
                        Text(label, style = WeatherText.tileLabel, color = scheme.onSurfaceVariant)
                        Text(value, style = WeatherText.pillTemperature, color = scheme.onSurface)
                    }
                }
            }
        }
    }
}

/** Fractional index of [now] in [hours] when it falls on that day, for dimming the past. */
private fun nowIndex(detail: DayDetail, now: LocalDateTime): Float? {
    if (!detail.isToday) return null
    val i = detail.hours.indexOfFirst { it.time.hour == now.hour }
    return if (i < 0) null else i + now.minute / 60f - 0.5f
}

@Composable
private fun KindChart(kind: DetailKind, detail: DayDetail, now: LocalDateTime) {
    val scheme = MaterialTheme.colorScheme
    val hours = detail.hours
    if (hours.isEmpty()) {
        Text("No hourly forecast for this day.", style = WeatherText.stateBody, color = scheme.onSurfaceVariant)
        return
    }
    val labels = hours.map { String.format(Locale.ROOT, "%02d", it.time.hour) }
    val text = scheme.onSurfaceVariant
    val grid = scheme.outlineVariant.copy(alpha = 0.6f)
    val dim = scheme.surfaceContainer.copy(alpha = 0.55f)
    val idx = nowIndex(detail, now)
    val primary = scheme.primary
    val tertiary = scheme.tertiary

    when (kind) {
        DetailKind.CONDITIONS -> {
            val temps = hours.map { it.temperatureC }
            val feels = hours.map { it.feelsLikeC }
            val lo = (temps + feels).min() - 1
            val hi = (temps + feels).max() + 1
            HourlyChart(
                labels,
                listOf(
                    ChartLayer.Bars(hours.map { it.rainChancePct?.toDouble() }, { scheme.secondary.copy(alpha = 0.28f) }, Axis.RIGHT),
                    ChartLayer.Line(temps, primary, fill = primary.copy(alpha = 0.10f)),
                    ChartLayer.Line(feels, tertiary, dashed = true, width = 2.dp),
                ),
                left = ChartAxis(lo..hi) { degrees(it) },
                right = ChartAxis(0.0..100.0) { "${it.roundToInt()}%" },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "Temperature, feels like and chance of rain by hour",
            )
            Legend(listOf(primary to "Temperature", tertiary to "Feels like", scheme.secondary.copy(alpha = 0.5f) to "Chance of rain"))
        }
        DetailKind.UV -> {
            val uv = hours.map { it.uvIndex }
            HourlyChart(
                labels,
                listOf(ChartLayer.Bars(uv, ::uvColour)),
                left = ChartAxis(0.0..max(11.0, uv.filterNotNull().maxOrNull() ?: 0.0)) { it.roundToInt().toString() },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "UV index by hour",
            )
            Legend(listOf(uvColour(1.0) to "Low", uvColour(4.0) to "Moderate", uvColour(6.5) to "High", uvColour(9.0) to "Very high", uvColour(11.0) to "Extreme"))
        }
        DetailKind.AIR -> {
            val aqi = hours.map { it.usAqi?.toDouble() }
            HourlyChart(
                labels,
                listOf(ChartLayer.Bars(aqi, { aqiColours(it.roundToInt()).first })),
                left = ChartAxis(0.0..max(200.0, aqi.filterNotNull().maxOrNull() ?: 0.0)) { it.roundToInt().toString() },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "Modelled US air quality index by hour",
            )
            Legend(listOf(aqiColours(40).first to "Good", aqiColours(80).first to "Moderate", aqiColours(130).first to "Sensitive", aqiColours(180).first to "Unhealthy", aqiColours(250).first to "Very unhealthy"))
        }
        DetailKind.HUMIDITY -> {
            HourlyChart(
                labels,
                listOf(ChartLayer.Line(hours.map { it.humidityPct.toDouble() }, primary, fill = primary.copy(alpha = 0.12f))),
                left = ChartAxis(0.0..100.0) { "${it.roundToInt()}%" },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "Humidity by hour",
            )
            val dew = hours.map { it.dewPointC }
            HourlyChart(
                labels,
                listOf(ChartLayer.Line(dew, tertiary)),
                left = ChartAxis((dew.min() - 1)..(dew.max() + 1)) { degrees(it) },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx, height = 90.dp,
                description = "Dew point by hour",
            )
            Legend(listOf(primary to "Humidity", tertiary to "Dew point"))
        }
        DetailKind.WIND -> {
            val speed = hours.map { it.windKmh }
            val gust = hours.map { it.gustKmh }
            val top = max(20.0, (gust.filterNotNull() + speed).max() * 1.1)
            HourlyChart(
                labels,
                listOf(
                    ChartLayer.Band(speed, gust, primary.copy(alpha = 0.16f)),
                    ChartLayer.Line(speed, primary),
                    ChartLayer.Arrows(hours.map { (it.windFromDeg + 180) % 360 }, scheme.onSurfaceVariant),
                ),
                left = ChartAxis(0.0..top) { windLabel(it) },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "Wind speed and gusts by hour, with arrows showing where the wind blows",
            )
            Legend(listOf(primary to "Speed", primary.copy(alpha = 0.35f) to "Gusts", scheme.onSurfaceVariant to "Blowing towards"))
        }
        DetailKind.RAINFALL -> {
            val mm = hours.map { it.rainMm }
            HourlyChart(
                labels,
                listOf(
                    ChartLayer.Bars(mm, { primary }),
                    ChartLayer.Line(hours.map { it.rainChancePct?.toDouble() }, tertiary, width = 2.dp, axis = Axis.RIGHT),
                ),
                left = ChartAxis(0.0..max(2.0, mm.max() * 1.15)) { String.format(Locale.UK, "%.0f mm", it) },
                right = ChartAxis(0.0..100.0) { "${it.roundToInt()}%" },
                textColor = text, gridColor = grid, dimColor = dim, nowIndex = idx,
                description = "Rain amount and chance of rain by hour",
            )
            Legend(listOf(primary to "Rain (mm)", tertiary to "Chance (%)"))
        }
        DetailKind.SUN -> Unit
    }
}

private fun windLabel(kmh: Double): String =
    if (Units.wind == WindUnit.MPH) "${(kmh / 1.609344).roundToInt()}" else "${kmh.roundToInt()}"

/** WHO UV colours, green to violet. */
private fun uvColour(uv: Double): Color = when (uv.roundToInt()) {
    in Int.MIN_VALUE..2 -> Color(0xFF6DBE6D)
    in 3..5 -> Color(0xFFF2C94C)
    in 6..7 -> Color(0xFFF29C38)
    in 8..10 -> Color(0xFFE5533D)
    else -> Color(0xFF9B59B6)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(items: List<Pair<Color, String>>) {
    // Wraps whole items onto the next line, never mid-label.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items.forEach { (colour, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
                Text(label, style = WeatherText.tileSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The daylight curve: the sun's path above the horizon from sunrise to sunset (a sine arch),
 * twilight shaded either side, and the sun where it is now on today's sheet.
 */
@Composable
private fun SunCurve(detail: DayDetail, now: LocalDateTime) {
    val scheme = MaterialTheme.colorScheme
    val facts = detail.facts.toMap()
    fun parse(label: String): LocalTime? = facts[label]?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    val sunrise = parse("Sunrise")
    val sunset = parse("Sunset")
    val firstLight = parse("First light")
    val lastLight = parse("Last light")
    val description = if (sunrise != null && sunset != null) "Sun above the horizon from $sunrise to $sunset" else "The sun doesn’t cross the horizon"
    val sunColour = Color(0xFFF2B33D)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .semantics { contentDescription = description },
    ) {
        val horizon = size.height * 0.68f
        fun x(t: LocalTime) = size.width * (t.toSecondOfDay() / 86_400f)
        drawLine(scheme.outlineVariant, Offset(0f, horizon), Offset(size.width, horizon), strokeWidth = 1.5.dp.toPx())
        // Twilight as a soft band along the horizon between first light and sunrise, and sunset and last light.
        val band = 10.dp.toPx()
        listOf(firstLight to sunrise, sunset to lastLight).forEach { (from, to) ->
            if (from != null && to != null && to > from) {
                drawRoundRect(
                    sunColour.copy(alpha = 0.35f),
                    topLeft = Offset(x(from), horizon - band / 2),
                    size = Size(x(to) - x(from), band),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(band / 2),
                )
            }
        }
        if (sunrise == null || sunset == null) return@Canvas
        val rise = sunrise.toSecondOfDay().toFloat()
        val set = sunset.toSecondOfDay().toFloat()
        // Above the horizon by day, a shallower dip by night; the sun dot uses the same curve.
        fun height(s: Float): Float = if (s in rise..set) {
            sin(PI * (s - rise) / (set - rise)).toFloat()
        } else {
            val nightLength = 86_400f - (set - rise)
            val into = if (s > set) s - set else s + 86_400f - set
            -0.35f * sin(PI * into / nightLength).toFloat()
        }
        val path = Path()
        val steps = 96
        for (i in 0..steps) {
            val s = 86_400f * i / steps
            val f = height(s)
            val px = size.width * i / steps
            val py = horizon - f * horizon * 0.9f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, scheme.primary, style = Stroke(width = 2.5.dp.toPx()))
        if (detail.isToday) {
            val s = now.toLocalTime().toSecondOfDay().toFloat()
            val f = height(s)
            val centre = Offset(size.width * s / 86_400f, horizon - f * horizon * 0.9f)
            drawCircle(sunColour, radius = 8.dp.toPx(), center = centre)
        }
    }
}
