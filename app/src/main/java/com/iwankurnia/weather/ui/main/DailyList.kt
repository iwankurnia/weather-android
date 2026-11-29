package com.iwankurnia.weather.ui.main

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iwankurnia.weather.model.DayForecast
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.ui.background.CardColours
import com.iwankurnia.weather.ui.background.cardColours
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.theme.WeatherText
import com.iwankurnia.weather.ui.theme.WeatherTheme
import java.time.LocalDate

private val OuterCorner = 24.dp
private val InnerCorner = 6.dp

/** The 10-day forecast as one Settings-style group: 24 dp outer corners, 6 dp inner, 2 dp gaps. */
@Composable
internal fun DailyList(
    days: List<DayForecast>,
    today: LocalDate,
    colours: CardColours,
    modifier: Modifier = Modifier,
    onDayClick: ((LocalDate) -> Unit)? = null,
) {
    if (days.isEmpty()) return
    val coldest = days.minOf { it.lowC }
    val hottest = days.maxOf { it.highC }
    val labels = days.map { dayLabel(it.date, today) }
    val columns = rememberDayColumns(days, labels)
    Column(modifier.fillMaxWidth()) {
        SectionHeader(Icons.Rounded.CalendarMonth, "10-day forecast", colours.onSky)
        // The rows are slightly see-through like every card, so the 2 dp gaps show the sky too.
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            days.forEachIndexed { index, day ->
                DayRow(
                    day = day,
                    label = labels[index],
                    coldest = coldest,
                    hottest = hottest,
                    shape = groupedShape(index, days.size),
                    colours = colours,
                    columns = columns,
                    onClick = onDayClick?.let { open -> { open(day.date) } },
                )
            }
        }
    }
}

/** Widths of a 10-day row's fixed columns: day name, icon with chance of rain, and temperatures. */
private data class DayColumns(val label: Dp, val icon: Dp, val temperature: Dp)

/**
 * Column widths that fit the longest text at the current text size (font scale and the
 * responsive scale), so "Today" or "100%" never wraps; never narrower than the mockup's.
 */
@Composable
private fun rememberDayColumns(days: List<DayForecast>, labels: List<String>): DayColumns {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val temperatures = days.flatMap { listOf(formatTemperature(it.lowC), formatTemperature(it.highC)) }
    val rain = days.map { rainChanceLabel(it.rainChancePct) }
    return remember(labels, temperatures, rain, measurer, density) {
        fun widest(texts: List<String>, style: TextStyle): Dp = with(density) {
            texts.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp()
        }
        DayColumns(
            label = widest(labels, WeatherText.rowDay).coerceAtLeast(48.dp),
            icon = widest(rain, WeatherText.smallStrong).coerceAtLeast(34.dp),
            temperature = widest(temperatures, WeatherText.row).coerceAtLeast(28.dp),
        )
    }
}

/** Corner shape for row [index] of [count] in a grouped list. */
internal fun groupedShape(index: Int, count: Int, outer: Dp = OuterCorner, inner: Dp = InnerCorner) =
    RoundedCornerShape(
        topStart = if (index == 0) outer else inner,
        topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == count - 1) outer else inner,
        bottomEnd = if (index == count - 1) outer else inner,
    )

@Composable
private fun DayRow(
    day: DayForecast,
    label: String,
    coldest: Double,
    hottest: Double,
    shape: RoundedCornerShape,
    colours: CardColours,
    columns: DayColumns,
    onClick: (() -> Unit)? = null,
) {
    val rain = rainChanceLabel(day.rainChancePct)
    val low = formatTemperature(day.lowC)
    val high = formatTemperature(day.highC)
    val description = buildString {
        append("$label, ${conditionLabel(forecastIconCondition(day.condition, day.rainChancePct), true)}, low $low, high $high")
        if (rain.isNotEmpty()) append(", $rain chance of rain")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show details", onClick = onClick) else Modifier)
            .background(colours.surface)
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) onClick(label = "Show details") { onClick(); true }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = WeatherText.rowDay,
            color = colours.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(columns.label),
        )
        Column(Modifier.width(columns.icon), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(forecastIconRes(day.condition, true, day.rainChancePct, onLight = colours.surface.luminance() > 0.5f)),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            // Always one line, blank when the chance is low, so every row is the same height.
            Text(rain, style = WeatherText.smallStrong, color = colours.primary, maxLines = 1, softWrap = false)
        }
        Text(
            text = low,
            style = WeatherText.row,
            color = colours.subtle,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(columns.temperature),
        )
        RangeBar(
            from = ((day.lowC - coldest) / (hottest - coldest).coerceAtLeast(1.0)).toFloat(),
            to = ((day.highC - coldest) / (hottest - coldest).coerceAtLeast(1.0)).toFloat(),
            track = colours.container,
            fill = colours.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = high,
            style = WeatherText.row,
            color = colours.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(columns.temperature),
        )
    }
}

/** A 6 dp track with the day's low-to-high span filled, on the scale of the whole list. */
@Composable
private fun RangeBar(from: Float, to: Float, track: Color, fill: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.height(6.dp)) {
        val radius = CornerRadius(size.height / 2f)
        drawRoundRect(track, cornerRadius = radius)
        val start = from.coerceIn(0f, 1f) * size.width
        val end = to.coerceIn(0f, 1f) * size.width
        drawRoundRect(
            color = fill,
            topLeft = Offset(start, 0f),
            size = Size((end - start).coerceAtLeast(size.height), size.height),
            cornerRadius = radius,
        )
    }
}

/** Small heading drawn straight on the sky, such as "10-day forecast". */
@Composable
internal fun SectionHeader(icon: ImageVector, text: String, colour: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = colour, modifier = Modifier.size(16.dp))
        Text(text, style = WeatherText.sectionHeader, color = colour)
    }
}

@Preview(widthDp = 380, backgroundColor = 0xFF6FA6D9, showBackground = true)
@Composable
private fun DailyListPreview() = WeatherTheme {
    val s = SampleData.dayPartlyCloudy
    Column {
        DailyList(s.days, s.days.first().date, cardColours(s.now.condition, s.now.isDay))
        Spacer(Modifier.height(8.dp))
    }
}
