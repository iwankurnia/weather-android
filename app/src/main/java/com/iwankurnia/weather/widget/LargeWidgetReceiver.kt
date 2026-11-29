package com.iwankurnia.weather.widget

import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidget

class LargeWidgetReceiver : WeatherWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LargeWidget()

    @Composable
    override fun Content(state: WidgetState, opacityPct: Int) = LargeWidgetContent(state, widgetTextStyle(opacityPct))
}
