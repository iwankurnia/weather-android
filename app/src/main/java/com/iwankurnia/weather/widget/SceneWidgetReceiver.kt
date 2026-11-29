package com.iwankurnia.weather.widget

import androidx.compose.runtime.Composable
import androidx.glance.appwidget.GlanceAppWidget

class SceneWidgetReceiver : WeatherWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SceneWidget()

    @Composable
    override fun Content(state: WidgetState, opacityPct: Int) = SceneContent(state, opacityPct)
}
