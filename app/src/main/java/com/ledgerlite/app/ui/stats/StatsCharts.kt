package com.ledgerlite.app.ui.stats

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.components.YAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.DefaultAxisValueFormatter
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet
import com.ledgerlite.app.domain.parser.MoneyParser
import com.ledgerlite.app.domain.stats.PieSlice
import com.ledgerlite.app.domain.stats.TimeBucket
import com.ledgerlite.app.domain.stats.TimeChartPoint
import kotlin.math.ceil

/**
 * MPAndroidChart 4.0.0 is a Kotlin-first rewrite: configuration uses properties
 * (isTouchEnabled, holeRadius, axisMinimum...) rather than the 3.x Java setters.
 * This file is the only place where Long cents become Float — immediately before
 * drawing. Every sum/filter/percentage is computed earlier in Long/BigDecimal.
 *
 * Colors come from the active Material 3 dynamic palette, so light/dark and
 * wallpaper-based color changes remain legible. Opaque blends avoid low-contrast
 * transparent slices.
 */
@Composable
fun ledgerChartPalette(): List<Color> {
    val scheme = MaterialTheme.colorScheme
    return listOf(
        scheme.primary,
        scheme.tertiary,
        scheme.secondary,
        lerp(scheme.primary, scheme.tertiary, 0.52f),
        lerp(scheme.secondary, scheme.primary, 0.55f),
        lerp(scheme.tertiary, scheme.secondary, 0.50f),
        scheme.error,
        lerp(scheme.outline, scheme.primary, 0.35f),
    )
}

/** Index stride so at most about six x-axis labels are drawn on a dense time series. */
internal fun labelStride(count: Int, maxLabels: Int = 6): Int =
    if (count <= maxLabels) 1 else ceil(count.toDouble() / maxLabels.toDouble()).toInt().coerceAtLeast(1)

@Composable
fun PieSpendChart(
    data: StatsChartData.Pie,
    palette: List<Color>,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(236.dp),
        factory = { context ->
            PieChart(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isTouchEnabled = false
                isHighlightPerTapEnabled = false
                setExtraOffsets(0f, 2f, 0f, 2f)
            }
        },
        update = { chart ->
            val entries = data.slices.mapIndexed { _, slice ->
                PieEntry<Nothing>(
                    MoneyParser.centsToChartFloat(slice.totalCents),
                    slice.label,
                    null,
                    null,
                )
            }
            val dataSet = PieDataSet<Nothing>(entries, "").apply {
                colors = palette.map { it.toArgb() }
                sliceSpace = 2f
                selectionShift = 0f
                isDrawValuesEnabled = false
            }
            chart.apply {
                description.isEnabled = false
                legend.isEnabled = false
                isDrawEntryLabelsEnabled = false
                isUsePercentValuesEnabled = false
                isDrawHoleEnabled = true
                holeRadius = 70f
                transparentCircleRadius = 0f
                holeColor = AndroidColor.TRANSPARENT
                isDrawCenterTextEnabled = true
                centerText = "${MoneyParser.formatCents(data.positiveTotalCents)}\n正支出"
                centerTextSize = 14f
                centerTextColor = onSurface.toArgb()
                isRotationEnabled = false
                minAngleForSlices = 0f
                noDataText = ""
                this.data = PieData(dataSet)
                invalidate()
            }
        },
    )
}

@Composable
fun TimeBarChart(
    points: List<TimeChartPoint>,
    bucket: TimeBucket,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(252.dp),
        factory = { context ->
            BarChart(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isTouchEnabled = false
                isScaleEnabled = false
                isDragEnabled = false
                isPinchZoomEnabled = false
                isDrawGridBackgroundEnabled = false
                isDrawBordersEnabled = false
                isFitBarsEnabled = true
            }
        },
        update = { chart ->
            val labels = points.map { it.shortLabel }
            val entries = points.mapIndexed { index, point ->
                BarEntry<Nothing>(
                    index.toFloat(),
                    MoneyParser.centsToChartFloat(point.currentCents),
                    null,
                    null,
                )
            }
            val axisRange = ChartAxisRange.fromCents(points.map { it.currentCents })
            val dataSet = BarDataSet<Nothing>(entries, "净支出").apply {
                color = scheme.primary.toArgb()
                isDrawValuesEnabled = false
                barCornerRadius = 6f
                barBorderWidth = 0f
                highlightAlpha = 0
            }
            chart.apply {
                description.isEnabled = false
                legend.isEnabled = false
                isDrawValueAboveBarEnabled = false
                isDrawBarShadowEnabled = false
                noDataText = ""
                data = BarData(dataSet)
                configureBarAxes(
                    chart = this,
                    labels = labels,
                    axisRange = axisRange,
                    axisColor = scheme.onSurfaceVariant.toArgb(),
                    gridColor = scheme.outlineVariant.copy(alpha = 0.55f).toArgb(),
                    rotateLabels = false,
                )
                invalidate()
            }
        },
    )
}

@Composable
fun CategoryBarChart(
    bars: List<PieSlice>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(252.dp),
        factory = { context ->
            BarChart(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isTouchEnabled = false
                isScaleEnabled = false
                isDragEnabled = false
                isPinchZoomEnabled = false
                isDrawGridBackgroundEnabled = false
                isDrawBordersEnabled = false
                isFitBarsEnabled = true
            }
        },
        update = { chart ->
            val labels = bars.map { shortenAxisLabel(it.label) }
            val entries = bars.mapIndexed { index, bar ->
                BarEntry<Nothing>(
                    index.toFloat(),
                    MoneyParser.centsToChartFloat(bar.totalCents),
                    null,
                    null,
                )
            }
            val axisRange = ChartAxisRange.fromCents(bars.map { it.totalCents })
            val dataSet = BarDataSet<Nothing>(entries, "净支出").apply {
                color = scheme.primary.toArgb()
                isDrawValuesEnabled = false
                barCornerRadius = 6f
                barBorderWidth = 0f
                highlightAlpha = 0
            }
            chart.apply {
                description.isEnabled = false
                legend.isEnabled = false
                isDrawValueAboveBarEnabled = false
                isDrawBarShadowEnabled = false
                noDataText = ""
                data = BarData(dataSet)
                configureBarAxes(
                    chart = this,
                    labels = labels,
                    axisRange = axisRange,
                    axisColor = scheme.onSurfaceVariant.toArgb(),
                    gridColor = scheme.outlineVariant.copy(alpha = 0.55f).toArgb(),
                    rotateLabels = labels.size > 4 || labels.any { it.length >= 4 },
                )
                invalidate()
            }
        },
    )
}

@Composable
fun TrendLineChart(
    data: StatsChartData.Line,
    palette: List<Color>,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(252.dp),
        factory = { context ->
            LineChart(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                isTouchEnabled = false
                isScaleEnabled = false
                isDragEnabled = false
                isPinchZoomEnabled = false
                isDrawGridBackgroundEnabled = false
                isDrawBordersEnabled = false
                isDrawMarkersEnabled = false
            }
        },
        update = { chart ->
            val points = data.points
            val labels = points.map { it.shortLabel }
            val currentEntries = points.mapIndexed { index, point ->
                Entry<Nothing>(
                    index.toFloat(),
                    MoneyParser.centsToChartFloat(point.currentCents),
                    null,
                    null,
                )
            }
            val dataSets = mutableListOf<ILineDataSet<*>>()
            val primary = palette.first()
            dataSets += LineDataSet<Nothing>(currentEntries, "本期").apply {
                color = primary.toArgb()
                lineWidth = 2.4f
                isDrawCirclesEnabled = points.size <= 16
                circleRadius = 3.2f
                circleHoleRadius = 1.5f
                circleColors = listOf(primary.toArgb())
                circleHoleColor = scheme.surfaceContainerLow.toArgb()
                isDrawValuesEnabled = false
                isDrawFilledEnabled = false
                mode = LineDataSet.Mode.LINEAR
            }
            if (data.comparePrevious) {
                val previousEntries = points.mapIndexedNotNull { index, point ->
                    point.previousCents?.let { cents ->
                        Entry<Nothing>(
                            index.toFloat(),
                            MoneyParser.centsToChartFloat(cents),
                            null,
                            null,
                        )
                    }
                }
                dataSets += LineDataSet<Nothing>(previousEntries, "上期").apply {
                    color = palette[1].toArgb()
                    lineWidth = 1.8f
                    isDrawCirclesEnabled = false
                    isDrawValuesEnabled = false
                    isDrawFilledEnabled = false
                    mode = LineDataSet.Mode.LINEAR
                    enableDashedLine(9f, 5f, 0f)
                }
            }
            if (data.movingAverage) {
                val averageEntries = points.mapIndexedNotNull { index, point ->
                    point.movingAverageCents?.let { cents ->
                        Entry<Nothing>(
                            index.toFloat(),
                            MoneyParser.centsToChartFloat(cents),
                            null,
                            null,
                        )
                    }
                }
                dataSets += LineDataSet<Nothing>(averageEntries, "均线").apply {
                    color = palette[2].toArgb()
                    lineWidth = 2.0f
                    isDrawCirclesEnabled = false
                    isDrawValuesEnabled = false
                    isDrawFilledEnabled = false
                    mode = LineDataSet.Mode.LINEAR
                    enableDashedLine(4f, 4f, 0f)
                }
            }

            val allCents = buildList {
                addAll(points.map { it.currentCents })
                if (data.comparePrevious) points.forEach { point -> point.previousCents?.let(::add) }
                if (data.movingAverage) points.forEach { point -> point.movingAverageCents?.let(::add) }
            }
            val axisRange = ChartAxisRange.fromCents(allCents)
            chart.apply {
                description.isEnabled = false
                legend.isEnabled = false
                noDataText = ""
                this.data = LineData(dataSets)
                configureLineAxes(
                    chart = this,
                    labels = labels,
                    axisRange = axisRange,
                    axisColor = scheme.onSurfaceVariant.toArgb(),
                    gridColor = scheme.outlineVariant.copy(alpha = 0.55f).toArgb(),
                )
                invalidate()
            }
        },
    )
}

private data class ChartAxisRange(
    val minCents: Long,
    val maxCents: Long,
    val axisMinYuan: Float,
    val axisMaxYuan: Float,
    val decimals: Int,
) {
    companion object {
        fun fromCents(values: List<Long>): ChartAxisRange {
            val low = minOf(0L, values.minOrNull() ?: 0L)
            val high = maxOf(0L, values.maxOrNull() ?: 0L)
            val pad = ((high - low) / 12L).coerceAtLeast(1L)
            val maxAxis = if (high > 0L) high + pad else 100L
            val minAxis = if (low < 0L) low - pad else 0L
            val decimals = if (maxAxis < 1_000L) 1 else 0
            return ChartAxisRange(
                minCents = minAxis,
                maxCents = maxAxis,
                axisMinYuan = MoneyParser.centsToChartFloat(minAxis),
                axisMaxYuan = MoneyParser.centsToChartFloat(maxAxis),
                decimals = decimals,
            )
        }
    }
}

private fun configureBarAxes(
    chart: BarChart,
    labels: List<String>,
    axisRange: ChartAxisRange,
    axisColor: Int,
    gridColor: Int,
    rotateLabels: Boolean,
) {
    chart.apply {
        xAxis.configureXAxis(labels, axisColor, rotateLabels)
        axisLeft.configureYAxis(axisRange, axisColor, gridColor)
        axisRight.isEnabled = false
        extraBottomOffset = if (rotateLabels) 8f else 4f
        extraLeftOffset = 2f
        extraRightOffset = 6f
        extraTopOffset = 6f
    }
}

private fun configureLineAxes(
    chart: LineChart,
    labels: List<String>,
    axisRange: ChartAxisRange,
    axisColor: Int,
    gridColor: Int,
) {
    chart.apply {
        xAxis.configureXAxis(labels, axisColor, rotateLabels = false)
        xAxis.axisMinimum = 0f
        xAxis.axisMaximum = maxOf(1, labels.size - 1).toFloat()
        axisLeft.configureYAxis(axisRange, axisColor, gridColor)
        axisRight.isEnabled = false
        extraBottomOffset = 4f
        extraLeftOffset = 2f
        extraRightOffset = 6f
        extraTopOffset = 6f
    }
}

private fun XAxis.configureXAxis(labels: List<String>, axisColor: Int, rotateLabels: Boolean) {
    val stride = labelStride(labels.size)
    val sparse = labels.mapIndexed { index, label -> if (index % stride == 0) label else "" }
    isDrawLabelsEnabled = true
    isDrawGridLinesEnabled = false
    isDrawAxisLineEnabled = false
    granularity = 1f
    isGranularityEnabled = true
    labelCount = minOf(labels.size.coerceAtLeast(2), 31)
    isForceLabelsEnabled = false
    valueFormatter = IndexAxisValueFormatter(sparse)
    position = XAxis.XAxisPosition.BOTTOM
    textColor = axisColor
    textSize = 10f
    labelRotationAngle = if (rotateLabels) -28f else 0f
    axisMinimum = 0f
}

private fun YAxis.configureYAxis(
    axisRange: ChartAxisRange,
    axisColor: Int,
    gridColor: Int,
) {
    isDrawAxisLineEnabled = false
    isDrawGridLinesEnabled = true
    this.gridColor = gridColor
    gridLineWidth = 0.7f
    isDrawLabelsEnabled = true
    textColor = axisColor
    textSize = 10f
    labelCount = 4
    isForceLabelsEnabled = false
    valueFormatter = DefaultAxisValueFormatter(axisRange.decimals)
    axisMinimum = axisRange.axisMinYuan
    axisMaximum = axisRange.axisMaxYuan
    isDrawZeroLineEnabled = axisRange.minCents < 0L
    zeroLineColor = gridColor
    zeroLineWidth = 1f
}

private fun shortenAxisLabel(label: String): String =
    if (label.length > 5) label.take(4) + "…" else label
