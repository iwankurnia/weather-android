package com.iwankurnia.weather.ui.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class Axis { LEFT, RIGHT }

/** One thing drawn on an [HourlyChart]; every list has one value per hour, null for none. */
sealed interface ChartLayer {
    data class Line(
        val values: List<Double?>,
        val color: Color,
        val dashed: Boolean = false,
        val width: Dp = 2.5.dp,
        /** Fills down to the bottom of the plot when set. */
        val fill: Color? = null,
        val axis: Axis = Axis.LEFT,
    ) : ChartLayer

    data class Bars(val values: List<Double?>, val colorFor: (Double) -> Color, val axis: Axis = Axis.LEFT) : ChartLayer

    /** A shaded band between two series (wind speed to gusts). */
    data class Band(val low: List<Double?>, val high: List<Double?>, val color: Color) : ChartLayer

    /** Arrows along the top pointing towards [bearings] (degrees), every [every] hours. */
    data class Arrows(val bearings: List<Int?>, val color: Color, val every: Int = 3) : ChartLayer
}

data class ChartAxis(val range: ClosedFloatingPointRange<Double>, val label: (Double) -> String)

/**
 * A small hour-by-hour chart drawn by hand: [hourLabels] across the bottom (every sixth one
 * shown), [left] (and optionally [right]) value axes with three grid lines, the [layers] on top.
 * On today's sheet [nowIndex] (a fractional hour index) dims the hours already gone and marks now.
 */
@Composable
fun HourlyChart(
    hourLabels: List<String>,
    layers: List<ChartLayer>,
    left: ChartAxis,
    textColor: Color,
    gridColor: Color,
    dimColor: Color,
    description: String,
    modifier: Modifier = Modifier,
    right: ChartAxis? = null,
    nowIndex: Float? = null,
    height: Dp = 170.dp,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = textColor)
    val hasArrows = layers.any { it is ChartLayer.Arrows }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        val n = hourLabels.size.coerceAtLeast(1)
        val leftPad = 34.dp.toPx()
        val rightPad = if (right != null) 34.dp.toPx() else 8.dp.toPx()
        val topPad = if (hasArrows) 22.dp.toPx() else 8.dp.toPx()
        val bottomPad = 18.dp.toPx()
        val plotW = size.width - leftPad - rightPad
        val plotH = size.height - topPad - bottomPad
        val step = plotW / n
        fun x(i: Float) = leftPad + step * (i + 0.5f)
        fun y(v: Double, axis: Axis): Float {
            val r = if (axis == Axis.RIGHT && right != null) right.range else left.range
            val span = (r.endInclusive - r.start).takeIf { it > 0 } ?: 1.0
            val f = ((v - r.start) / span).coerceIn(0.0, 1.0)
            return topPad + plotH * (1 - f).toFloat()
        }

        // Grid lines and value labels: bottom, middle, top.
        listOf(0.0, 0.5, 1.0).forEach { f ->
            val gy = topPad + plotH * (1 - f).toFloat()
            drawLine(gridColor, Offset(leftPad, gy), Offset(leftPad + plotW, gy), strokeWidth = 1.dp.toPx())
            val lv = left.range.start + (left.range.endInclusive - left.range.start) * f
            val lt = measurer.measure(left.label(lv), labelStyle)
            drawText(lt, topLeft = Offset(leftPad - lt.size.width - 6.dp.toPx(), gy - lt.size.height / 2f))
            if (right != null) {
                val rv = right.range.start + (right.range.endInclusive - right.range.start) * f
                val rt = measurer.measure(right.label(rv), labelStyle)
                drawText(rt, topLeft = Offset(leftPad + plotW + 6.dp.toPx(), gy - rt.size.height / 2f))
            }
        }
        // Hour labels every six hours.
        hourLabels.forEachIndexed { i, label ->
            if (i % 6 != 0) return@forEachIndexed
            val t = measurer.measure(label, labelStyle)
            drawText(t, topLeft = Offset(x(i.toFloat()) - t.size.width / 2f, size.height - t.size.height))
        }

        layers.forEach { layer ->
            when (layer) {
                is ChartLayer.Bars -> layer.values.forEachIndexed { i, v ->
                    if (v == null || v <= 0.0) return@forEachIndexed
                    val top = y(v, layer.axis)
                    val w = step * 0.62f
                    drawRoundRect(
                        color = layer.colorFor(v),
                        topLeft = Offset(x(i.toFloat()) - w / 2, top),
                        size = Size(w, topPad + plotH - top),
                        cornerRadius = CornerRadius(w / 3, w / 3),
                    )
                }
                is ChartLayer.Band -> {
                    val path = Path()
                    val upper = layer.high.indices.mapNotNull { i -> layer.high[i]?.let { i to it } }
                    val lower = layer.low.indices.mapNotNull { i -> layer.low[i]?.let { i to it } }.reversed()
                    if (upper.isNotEmpty() && lower.isNotEmpty()) {
                        upper.forEachIndexed { k, (i, v) ->
                            if (k == 0) path.moveTo(x(i.toFloat()), y(v, Axis.LEFT)) else path.lineTo(x(i.toFloat()), y(v, Axis.LEFT))
                        }
                        lower.forEach { (i, v) -> path.lineTo(x(i.toFloat()), y(v, Axis.LEFT)) }
                        path.close()
                        drawPath(path, layer.color)
                    }
                }
                is ChartLayer.Line -> drawSeries(layer, ::x, { v -> y(v, layer.axis) }, bottom = topPad + plotH)
                is ChartLayer.Arrows -> layer.bearings.forEachIndexed { i, b ->
                    if (b == null || i % layer.every != 0) return@forEachIndexed
                    drawArrow(Offset(x(i.toFloat()), topPad / 2), b.toFloat(), layer.color)
                }
            }
        }

        if (nowIndex != null) {
            val nx = x(nowIndex)
            drawRect(dimColor, topLeft = Offset(leftPad, topPad), size = Size((nx - leftPad).coerceAtLeast(0f), plotH))
            drawLine(textColor, Offset(nx, topPad), Offset(nx, topPad + plotH), strokeWidth = 1.5.dp.toPx())
        }
    }
}

/** Draws a line through the present values, with its fill down to [bottom] (under the line) when set. */
private fun DrawScope.drawSeries(
    layer: ChartLayer.Line,
    x: (Float) -> Float,
    y: (Double) -> Float,
    bottom: Float,
) {
    val points = layer.values.indices.mapNotNull { i -> layer.values[i]?.let { Offset(x(i.toFloat()), y(it)) } }
    if (points.size < 2) return
    fun linePath() = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    if (layer.fill != null) {
        val fill = linePath().apply {
            lineTo(points.last().x, bottom)
            lineTo(points.first().x, bottom)
            close()
        }
        drawPath(fill, layer.fill)
    }
    drawPath(
        linePath(),
        layer.color,
        style = Stroke(
            width = layer.width.toPx(),
            cap = StrokeCap.Round,
            pathEffect = if (layer.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null,
        ),
    )
}

/** A small arrow at [centre] pointing towards [bearing] degrees (0 = up/north). */
private fun DrawScope.drawArrow(centre: Offset, bearing: Float, color: Color) {
    val len = 7.dp.toPx()
    rotate(bearing, pivot = centre) {
        val path = Path().apply {
            moveTo(centre.x, centre.y - len)
            lineTo(centre.x + len * 0.6f, centre.y + len * 0.7f)
            lineTo(centre.x, centre.y + len * 0.3f)
            lineTo(centre.x - len * 0.6f, centre.y + len * 0.7f)
            close()
        }
        drawPath(path, color)
    }
}
