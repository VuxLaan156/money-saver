package com.example.myapplication.expense.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.usecase.CategoryBreakdownItem
import com.example.myapplication.expense.domain.usecase.TrendBucketItem
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.common.uiSpec
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.common.shape.CorneredShape
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun SpendingTrendChart(
    buckets: List<TrendBucketItem>,
    granularity: PeriodGranularity,
    hideAmounts: Boolean,
    modifier: Modifier = Modifier,
) {
    val nonZeroExpenseBuckets = remember(buckets) {
        buckets.filter { it.expenseVnd > 0L }
    }
    var selectedBucketIndex by remember(buckets) {
        mutableStateOf(nonZeroExpenseBuckets.lastOrNull()?.bucketIndex)
    }

    if (nonZeroExpenseBuckets.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = "Chưa có khoản chi nào để vẽ biểu đồ xu hướng",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(nonZeroExpenseBuckets) {
        modelProducer.runTransaction {
            columnSeries {
                series(
                    x = nonZeroExpenseBuckets.map { it.bucketIndex },
                    y = nonZeroExpenseBuckets.map { it.expenseVnd.toDouble() },
                )
            }
        }
    }

    val minIdx = nonZeroExpenseBuckets.minOf { it.bucketIndex }
    val maxIdx = nonZeroExpenseBuckets.maxOf { it.bucketIndex }
    val rangeProvider = remember(minIdx, maxIdx, granularity) {
        val minBound = if (maxIdx - minIdx < 4) {
            (minIdx - 2).coerceAtLeast(if (granularity == PeriodGranularity.DAY) 0 else 1)
        } else {
            minIdx
        }
        val maxBound = if (maxIdx - minIdx < 4) {
            (minBound + 5).coerceAtMost(if (granularity == PeriodGranularity.DAY) 23 else 31)
        } else {
            maxIdx
        }
        CartesianLayerRangeProvider.fixed(
            minX = minBound.toDouble(),
            maxX = maxBound.toDouble(),
        )
    }

    val startAxisFormatter = remember(hideAmounts) {
        CartesianValueFormatter { _, value, _ ->
            if (hideAmounts) "••" else VndFormatter.formatCompactVnd(value.roundToInt().toLong())
        }
    }
    val bottomAxisFormatter = remember(granularity) {
        CartesianValueFormatter { _, value, _ ->
            val v = value.roundToInt()
            when (granularity) {
                PeriodGranularity.DAY -> "${v}h"
                PeriodGranularity.MONTH -> "N$v"
            }
        }
    }

    val barColor = MaterialTheme.colorScheme.primary
    val columnLayer = rememberColumnCartesianLayer(
        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
            rememberLineComponent(
                fill = fill(barColor),
                thickness = 12.dp,
                shape = CorneredShape.rounded(topLeftPercent = 40, topRightPercent = 40),
            ),
        ),
        rangeProvider = rangeProvider,
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CartesianChartHost(
            chart = rememberCartesianChart(
                columnLayer,
                startAxis = VerticalAxis.rememberStart(
                    valueFormatter = startAxisFormatter,
                ),
                bottomAxis = HorizontalAxis.rememberBottom(
                    valueFormatter = bottomAxisFormatter,
                ),
            ),
            modelProducer = modelProducer,
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp),
        )

        // Interactive bucket selector pills so every data point is inspectable accurately
        val pillsScrollState = rememberScrollState()
        LaunchedEffect(nonZeroExpenseBuckets) {
            if (nonZeroExpenseBuckets.isNotEmpty()) {
                pillsScrollState.scrollTo(pillsScrollState.maxValue)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(pillsScrollState),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            nonZeroExpenseBuckets.forEach { bucket ->
                val selected = bucket.bucketIndex == selectedBucketIndex
                val chipTitle = when (granularity) {
                    PeriodGranularity.DAY -> bucket.label
                    PeriodGranularity.MONTH -> "Ngày ${bucket.label}"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MoneySaverTheme.colors.subtleSurface,
                        )
                        .clickable { selectedBucketIndex = bucket.bucketIndex }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = chipTitle,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val activeBucket = nonZeroExpenseBuckets.firstOrNull { it.bucketIndex == selectedBucketIndex }
            ?: nonZeroExpenseBuckets.last()
        val prefix = when (granularity) {
            PeriodGranularity.DAY -> "Lúc ${activeBucket.label}"
            PeriodGranularity.MONTH -> "Ngày ${activeBucket.label}"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MoneySaverTheme.colors.subtleSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = VndFormatter.formatAmount(activeBucket.expenseVnd, hideAmounts),
                style = MaterialTheme.typography.titleSmall.tabular,
                color = MoneySaverTheme.colors.expense,
            )
        }
    }
}

@Composable
fun CategoryDonutChart(
    items: List<CategoryBreakdownItem>,
    totalExpenseVnd: Long,
    hideAmounts: Boolean,
    selectedCategory: ExpenseCategory?,
    onSelectCategory: (ExpenseCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty() || totalExpenseVnd <= 0L) return

    val sweepProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 450),
        label = "donutSweep",
    )

    val slices = remember(items, totalExpenseVnd) {
        var currentAngle = -90f
        items.map { item ->
            val rawSweep = ((item.totalVnd.toDouble() / totalExpenseVnd.toDouble()) * 360.0).toFloat()
            val sweep = rawSweep.coerceAtLeast(2f)
            val start = currentAngle
            currentAngle += rawSweep
            Triple(item, start, sweep)
        }
    }

    val activeItem = items.firstOrNull { it.category == selectedCategory }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp),
        contentAlignment = Alignment.Center,
    ) {
        val trackColor = MoneySaverTheme.colors.subtleSurface
        Box(
            modifier = Modifier
                .size(196.dp)
                .pointerInput(slices, selectedCategory) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val radius = hypot(dx, dy)
                        val outerR = minOf(size.width, size.height) / 2f
                        val innerR = outerR * 0.45f
                        if (radius in innerR..outerR) {
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            // Convert to our -90 start coordinate system in [0, 360)
                            val normalizedTap = ((angle + 90f) + 360f) % 360f
                            val tapped = slices.firstOrNull { (_, start, sweep) ->
                                val relStart = ((start + 90f) + 360f) % 360f
                                normalizedTap >= relStart && normalizedTap <= relStart + sweep
                            }?.first
                            if (tapped != null) {
                                onSelectCategory(
                                    if (selectedCategory == tapped.category) null else tapped.category,
                                )
                            }
                        } else {
                            onSelectCategory(null)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeBase = 24.dp.toPx()
                val strokeActive = 30.dp.toPx()
                val inset = strokeActive / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeBase),
                )

                slices.forEach { (item, startAngle, rawSweep) ->
                    val isSelected = item.category == selectedCategory
                    val gap = if (slices.size > 1) 2.5f else 0f
                    val drawnSweep = (rawSweep - gap).coerceAtLeast(1.5f) * sweepProgress
                    val color = item.category.uiSpec().color
                    val alpha = if (selectedCategory == null || isSelected) 1f else 0.40f
                    drawArc(
                        color = color.copy(alpha = alpha),
                        startAngle = startAngle,
                        sweepAngle = drawnSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = if (isSelected) strokeActive else strokeBase,
                            cap = StrokeCap.Butt,
                        ),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = activeItem?.category?.displayNameVi ?: "Tổng chi",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = VndFormatter.formatAmount(activeItem?.totalVnd ?: totalExpenseVnd, hideAmounts),
                    style = MaterialTheme.typography.titleSmall.tabular.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                if (activeItem != null) {
                    Text(
                        text = "${"%.1f".format(activeItem.sharePercent)}%",
                        style = MaterialTheme.typography.labelSmall.tabular,
                        color = activeItem.category.uiSpec().color,
                    )
                }
            }
        }
    }
}
