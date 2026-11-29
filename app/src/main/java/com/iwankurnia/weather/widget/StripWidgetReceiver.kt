package com.iwankurnia.weather.widget

import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidget

class StripWidgetReceiver : WeatherWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StripWidget()

    @Composable
    override fun Content(state: WidgetState, opacityPct: Int) = StripContent(state, widgetTextStyle(opacityPct))
}
