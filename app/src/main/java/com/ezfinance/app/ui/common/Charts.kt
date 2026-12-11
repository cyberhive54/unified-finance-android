package com.ezfinance.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.ezfinance.app.ui.theme.LocalAppColors
import kotlin.math.max
import kotlin.math.roundToInt

/** Chart data contracts — plain values so all transformations are JVM-testable. */

data class ChartPoint(val label: String, val value: Double)
data class TrendPoint(val label: String, val income: Double, val expenses: Double)
data class ChartBucket(val label: String, val points: List<ChartPoint>)

/** A change against an empty or tiny baseline is absent, not infinite or +100%. */
fun percentDelta(now: Double, before: Double?): Int? {
    if (before == null || before < 1.0) return null
    val raw = ((now - before) * 100.0) / before
    if (raw.isNaN() || raw.isInfinite()) return null
    val rounded = raw.roundToInt()
    // Never let a small fall round to zero and be rendered as "+0%".
    return if (rounded == 0 && raw < 0) -1 else rounded
}

/** Equal-width buckets, newest first; the remainder is deliberately outside the chart. */
fun equalBuckets(points: List<ChartPoint>, size: Int, maxBuckets: Int): List<ChartBucket> {
    require(size > 0) { "bucket size must be positive" }
    require(maxBuckets > 0) { "bucket count must be positive" }
    return points.take(size * maxBuckets).chunked(size).map { chunk ->
        ChartBucket("${chunk.last().label} – ${chunk.first().label}", chunk)
    }
}

/** Coverage is always reachable, including the zero case, and never truncates to a false 0%. */
fun coverageLabel(classified: Int, total: Int): String? {
    if (total <= 0) return null
    val percent = (classified.toDouble() * 100.0 / total).roundToInt()
    return when {
        classified == 0 -> "0% classified"
        percent == 0 -> "<1% classified"
        else -> "$percent% classified"
    }
}

private const val MAX_ARC_SWEEP = 0.92f
private const val RING_CAPACITY = 3

@Composable
private fun seriesColors(): List<androidx.compose.ui.graphics.Color> {
    val colors = LocalAppColors.current
    return listOf(
        colors.accent,
        colors.chartSecondary,
        MaterialTheme.colorScheme.tertiary,
    ).distinct()
}

@Composable
private fun chartTrack(): androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.outline

@Composable
fun TrendBars(points: List<TrendPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val incomeColor = colors[0]
    val expenseColor = if (colors.size > 1) colors[1] else colors[0]
    val maxValue = (points.maxOfOrNull { maxOf(it.income, it.expenses) } ?: 0.0).coerceAtLeast(1.0).toFloat()

    Canvas(modifier.fillMaxWidth().height(160.dp).padding(horizontal = 8.dp)) {
        val slot = size.width / points.size.coerceAtLeast(1)
        val barWidth = (slot * 0.28f).coerceAtLeast(1f)
        val radius = CornerRadius(4.dp.toPx())
        points.forEachIndexed { index, point ->
            val x = index * slot + slot / 2f - barWidth
            val incomeHeight = (point.income.toFloat() / maxValue) * size.height * 0.8f
            val expenseHeight = (point.expenses.toFloat() / maxValue) * size.height * 0.8f
            drawRoundRect(
                color = incomeColor,
                topLeft = Offset(x, size.height - incomeHeight),
                size = Size(barWidth, incomeHeight),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = expenseColor,
                topLeft = Offset(x + barWidth + 2.dp.toPx(), size.height - expenseHeight),
                size = Size(barWidth, expenseHeight),
                cornerRadius = radius,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Income", style = MaterialTheme.typography.labelSmall, color = incomeColor)
        Text("Expenses", style = MaterialTheme.typography.labelSmall, color = expenseColor)
    }
}

@Composable
fun CategoryDonut(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val total = points.sumOf { it.value }
    val track = chartTrack()
    Canvas(modifier.fillMaxWidth().height(180.dp)) {
        val diameter = minOf(size.width, size.height) * 0.85f
        val stroke = diameter * 0.085f
        val topLeft = Offset(center.x - diameter / 2f, center.y - diameter / 2f)
        val arcSize = Size(diameter, diameter)
        drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        var start = -90f
        points.forEachIndexed { index, point ->
            val sweep = if (total > 0) 360f * MAX_ARC_SWEEP * (point.value / total).toFloat() else 0f
            drawArc(
                color = colors[index % colors.size],
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Butt),
            )
            start += sweep
        }
    }
}

/** For counts that do not sum to a whole: one common angular scale, no sliced circle. */
@Composable
fun ConcentricRings(rows: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val track = chartTrack()
    val maxValue = rows.maxOf { it.value }.coerceAtLeast(1.0)
    val ordered = rows.sortedByDescending { it.value }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(180.dp)) {
            val minDimension = minOf(size.width, size.height)
            val stroke = minDimension * 0.085f
            ordered.take(RING_CAPACITY).forEachIndexed { index, row ->
                val radius = minDimension / 2f - stroke / 2f - index * stroke * 1.55f
                if (radius <= 0f) return@forEachIndexed
                val topLeft = Offset(center.x - radius, center.y - radius)
                val arcSize = Size(radius * 2f, radius * 2f)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                drawArc(
                    color = colors[index % colors.size],
                    startAngle = -90f,
                    sweepAngle = 360f * MAX_ARC_SWEEP * (row.value / maxValue).toFloat(),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Butt),
                )
            }
        }
        if (ordered.size > RING_CAPACITY) {
            Text(
                "+${ordered.size - RING_CAPACITY} more (not shown)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Account breakdown: separate bars over one shared scale, never a sliced whole. */
@Composable
fun HorizontalBars(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    val colors = seriesColors()
    val barColor = colors.getOrNull(1) ?: colors.first()
    val max = (points.maxOfOrNull { it.value } ?: 0.0).coerceAtLeast(1.0).toFloat()
    Column(modifier.fillMaxWidth()) {
        points.forEach { point ->
            Text(point.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            Canvas(Modifier.fillMaxWidth().height(14.dp).padding(vertical = 2.dp)) {
                val width = (point.value.toFloat() / max * size.width).coerceIn(0f, size.width)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset.Zero,
                    size = Size(width, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
    }
}

@Composable
fun ChartTable(points: List<ChartPoint>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        points.forEach { point ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(point.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    com.ezfinance.app.ui.common.formatAmount(point.value, com.ezfinance.app.ui.common.LocalFormatPreferences.current),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** One wrapper for every chart: title, optional coverage disclosure, and an accessible table toggle. */
@Composable
fun ChartCard(
    modifier: Modifier = Modifier,
    title: String,
    points: List<ChartPoint>,
    coverage: String? = null,
    chart: @Composable () -> Unit,
) {
    var showTable by remember { mutableStateOf(false) }
    EZCard(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        coverage?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { showTable = !showTable }) {
            Text(if (showTable) "Show chart" else "Show data table")
        }
        if (showTable) ChartTable(points) else chart()
    }
}
