package com.iwankurnia.weather.widget

import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidget

class SmallWidgetReceiver : WeatherWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallWidget()

    @Composable
    override fun Content(state: WidgetState, opacityPct: Int) = SmallWidgetContent(state, widgetTextStyle(opacityPct))
}
