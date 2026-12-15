package com.example.myapplication.expense.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.data.local.PeriodRange
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.usecase.CategoryBreakdownItem
import com.example.myapplication.expense.domain.usecase.TrendBucketItem
import com.example.myapplication.expense.ui.common.VndFormatter
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries

@Composable
fun DashboardScreen(
    onCategoryClick: (ExpenseCategory, PeriodRange) -> Unit,
    modifier: Modifier = Modifier,
    budgetAlertsBanner: (@Composable () -> Unit)? = null,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = uiState.summary

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (uiState.activeLedger == LedgerType.DEMO) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Đang ở chế độ DEMO (sổ tách biệt, không gửi AI)",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::exitDemoMode) {
                        Text("Thoát Demo")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Tổng quan thu chi",
                style = MaterialTheme.typography.headlineSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = uiState.granularity == PeriodGranularity.DAY,
                    onClick = { viewModel.setGranularity(PeriodGranularity.DAY) },
                    label = { Text("Ngày") },
                )
                FilterChip(
                    selected = uiState.granularity == PeriodGranularity.MONTH,
                    onClick = { viewModel.setGranularity(PeriodGranularity.MONTH) },
                    label = { Text("Tháng") },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.stepPeriod(-1L) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Kỳ trước")
            }
            TextButton(onClick = viewModel::jumpToToday) {
                Text(
                    text = summary.period.labelVi,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            IconButton(onClick = { viewModel.stepPeriod(1L) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Kỳ sau")
            }
        }

        SummaryMetricsRow(
            totalIncomeVnd = summary.totalIncomeVnd,
            totalExpenseVnd = summary.totalExpenseVnd,
            netBalanceVnd = summary.netBalanceVnd,
        )

        budgetAlertsBanner?.invoke()

        if (summary.transactionCount == 0) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Chưa có dữ liệu trong ${summary.period.labelVi}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Tổng thu, tổng chi và chênh lệch đều bằng 0 ₫. Bạn có thể thêm giao dịch thủ công hoặc chạy mẫu trong chế độ Demo.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            if (summary.trendBuckets.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Xu hướng chi tiêu theo thời gian",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        ExpenseTrendChart(buckets = summary.trendBuckets)
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Cơ cấu chi theo danh mục (chạm để xem chi tiết)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (summary.expenseBreakdown.isEmpty()) {
                        Text(
                            text = "Không có khoản chi trong kỳ này.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        summary.expenseBreakdown.forEach { item ->
                            CategoryBreakdownRow(
                                item = item,
                                onClick = { onCategoryClick(item.category, uiState.summary.period) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricsRow(
    totalIncomeVnd: Long,
    totalExpenseVnd: Long,
    netBalanceVnd: Long,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricCard(
                label = "Tổng thu",
                value = VndFormatter.formatAmount(totalIncomeVnd),
                modifier = Modifier.weight(1f),
            )
            MetricCard(
                label = "Tổng chi",
                value = VndFormatter.formatAmount(totalExpenseVnd),
                modifier = Modifier.weight(1f),
            )
        }
        MetricCard(
            label = "Chênh lệch (Thu - Chi)",
            value = if (netBalanceVnd >= 0L) {
                "+${VndFormatter.formatAmount(netBalanceVnd)}"
            } else {
                "-${VndFormatter.formatAmount(-netBalanceVnd)}"
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ExpenseTrendChart(buckets: List<TrendBucketItem>) {
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(buckets) {
        if (buckets.isNotEmpty()) {
            modelProducer.runTransaction {
                columnSeries {
                    series(
                        x = buckets.map { it.bucketIndex },
                        y = buckets.map { it.expenseVnd.toDouble() / 1_000.0 },
                    )
                }
            }
        }
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(),
        ),
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
    )
    Text(
        text = "Đơn vị cột: nghìn VND",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CategoryBreakdownRow(
    item: CategoryBreakdownItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${item.category.displayNameVi} (${item.transactionCount})",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "${VndFormatter.formatAmount(item.totalVnd)} (${"%.1f".format(item.sharePercent)}%)",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        LinearProgressIndicator(
            progress = { (item.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
