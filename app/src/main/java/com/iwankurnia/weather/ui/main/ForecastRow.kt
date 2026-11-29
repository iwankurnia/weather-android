package com.iwankurnia.weather.ui.main

import androidx.compose.ui.graphics.luminance
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iwankurnia.weather.model.Condition
import com.iwankurnia.weather.model.ForecastStep
import com.iwankurnia.weather.model.Now
import com.iwankurnia.weather.model.SampleData
import com.iwankurnia.weather.ui.background.CardColours
import com.iwankurnia.weather.ui.background.cardColours
import com.iwankurnia.weather.ui.icons.conditionLabel
import com.iwankurnia.weather.ui.icons.weatherIconRes
import com.iwankurnia.weather.ui.theme.WeatherText
import com.iwankurnia.weather.ui.theme.WeatherTheme

/** The forecast card: summary line, then a sideways-scrolling row of hourly pills. Tapping it calls [onClick]. */
@Composable
internal fun ForecastCard(
    summary: String,
    now: Now,
    steps: List<ForecastStep>,
    colours: CardColours,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    // Every pill is as wide as the widest text in any of them (at least 50 dp), so large font
    // sizes widen the pills instead of clipping "100%" or a three-digit temperature.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val pillWidth = remember(steps, now, measurer, density, formatTemperature(now.temperatureC)) {
        fun widthOf(text: String, style: TextStyle) =
            measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
        val widest = maxOf(
            (steps.map { stepLabel(it.time) } + "Now").maxOf { widthOf(it, WeatherText.pillLabel) },
            (steps.map { it.temperatureC } + now.temperatureC).maxOf { widthOf(formatTemperature(it), WeatherText.pillTemperature) },
            steps.maxOfOrNull { widthOf(rainChanceLabel(it.rainChancePct), WeatherText.smallStrong) } ?: 0,
        )
        with(density) { (widest.toDp() + 12.dp).coerceAtLeast(50.dp) }
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show hourly details", onClick = onClick) else Modifier)
            .background(colours.surface)
            .padding(vertical = 16.dp),
    ) {
        Text(
            text = summary,
            style = WeatherText.summary,
            color = colours.onSurface,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(steps, key = { _, step -> step.time.toString() }) { index, step ->
                if (index == 0) {
                    // "Now" repeats the hero: its temperature, its icon, and no "likely" chance
                    // of rain beside a dry hero.
                    ForecastPill(
                        label = "Now",
                        temperatureC = now.temperatureC,
                        condition = now.condition,
                        isDay = now.isDay,
                        rainChancePct = nowRainChancePct(now.condition, step.rainChancePct),
                        icon = weatherIconRes(now.condition, now.isDay, onLight = colours.primary.luminance() > 0.5f),
                        highlighted = true,
                        width = pillWidth,
                        colours = colours,
                    )
                } else {
                    ForecastPill(
                        label = stepLabel(step.time),
                        temperatureC = step.temperatureC,
                        condition = step.condition,
                        isDay = step.isDay,
                        rainChancePct = step.rainChancePct,
                        icon = forecastIconRes(step.condition, step.isDay, step.rainChancePct, onLight = colours.container.luminance() > 0.5f),
                        highlighted = false,
                        width = pillWidth,
                        colours = colours,
                    )
                }
            }
        }
    }
}

@Composable
private fun ForecastPill(
    label: String,
    temperatureC: Double,
    condition: Condition,
    isDay: Boolean,
    rainChancePct: Int?,
    @DrawableRes icon: Int,
    highlighted: Boolean,
    width: Dp,
    colours: CardColours,
) {
    val background = if (highlighted) colours.primary else colours.container
    val content = if (highlighted) colours.onPrimary else colours.onContainer
    val temperature = formatTemperature(temperatureC)
    val rain = rainChanceLabel(rainChancePct)
    val description = buildString {
        append("$label, $temperature, ${conditionLabel(forecastIconCondition(condition, rainChancePct), isDay)}")
        if (rain.isNotEmpty()) append(", $rain chance of rain")
    }
    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .padding(vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = WeatherText.pillLabel, color = content, maxLines = 1, softWrap = false)
        Image(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(26.dp),
        )
        Text(
            text = temperature,
            style = WeatherText.pillTemperature,
            color = content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(vertical = 2.dp),
        )
        // A blank label still takes one line, so every pill is the same height.
        Text(
            text = rain,
            style = WeatherText.smallStrong,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Preview(widthDp = 380)
@Composable
private fun ForecastCardPreview() = WeatherTheme {
    val s = SampleData.dayPartlyCloudy
    ForecastCard(s.summary, s.now, s.steps, cardColours(s.now.condition, s.now.isDay))
}
