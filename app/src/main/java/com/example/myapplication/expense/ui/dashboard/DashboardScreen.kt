package com.example.myapplication.expense.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.data.local.PeriodRange
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.usecase.CategoryBreakdownItem
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.common.uiSpec
import com.example.myapplication.expense.ui.components.BudgetAlertBadge
import com.example.myapplication.expense.ui.components.CategoryDonutChart
import com.example.myapplication.expense.ui.components.CategoryIconBadge
import com.example.myapplication.expense.ui.components.EmeraldHeroSummaryCard
import com.example.myapplication.expense.ui.components.FinancialSurfaceCard
import com.example.myapplication.expense.ui.components.MoneyEmptyState
import com.example.myapplication.expense.ui.components.SpendingTrendChart
import com.example.myapplication.expense.ui.components.TransactionItemRow
import com.example.myapplication.expense.ui.components.alertBadgeStyle
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    onCategoryClick: (ExpenseCategory, PeriodRange) -> Unit,
    modifier: Modifier = Modifier,
    onViewAllTransactionsClick: () -> Unit = {},
    onTransactionClick: (Transaction) -> Unit = {},
    onViewBudgetClick: () -> Unit = {},
    onAddTransactionClick: () -> Unit = {},
    budgetAlertsBanner: (@Composable () -> Unit)? = null,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val summary = uiState.summary
    var selectedDonutCategory by remember(summary.period) { mutableStateOf<ExpenseCategory?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Header: Greeting + Demo pill + Privacy toggle
        DashboardHeader(
            greetingVi = uiState.greetingVi,
            isDemo = uiState.activeLedger == LedgerType.DEMO,
            hideAmounts = uiState.hideAmounts,
            onToggleHideAmounts = viewModel::toggleHideAmounts,
            onExitDemo = viewModel::exitDemoMode,
        )

        // 2. Period selector & Day/Month switch
        PeriodSelectorRow(
            periodLabel = summary.period.labelVi,
            granularity = uiState.granularity,
            onGranularityChange = viewModel::setGranularity,
            onStepPeriod = viewModel::stepPeriod,
            onJumpToday = viewModel::jumpToToday,
        )

        // 3. Premium Emerald Hero Cash-Flow Card
        EmeraldHeroSummaryCard(
            totalIncomeVnd = summary.totalIncomeVnd,
            totalExpenseVnd = summary.totalExpenseVnd,
            netBalanceVnd = summary.netBalanceVnd,
            hideAmounts = uiState.hideAmounts,
            periodLabel = summary.period.labelVi,
        )

        // 4. Monthly Budget Overview
        DashboardBudgetOverviewCard(
            overview = uiState.budgetOverview,
            hideAmounts = uiState.hideAmounts,
            onClick = onViewBudgetClick,
        )

        if (summary.transactionCount == 0) {
            MoneyEmptyState(
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                title = "Chưa có dữ liệu trong ${summary.period.labelVi}",
                subtitle = "Tổng thu, tổng chi và chênh lệch đang bằng 0 ₫. Nhấn nút thêm giao dịch hoặc bật Demo trong Cài đặt để trải nghiệm nhanh.",
                actionLabel = "Thêm giao dịch",
                onAction = onAddTransactionClick,
            )
        } else {
            // 5. Spending Trend Chart
            FinancialSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Xu hướng chi tiêu",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (uiState.granularity == PeriodGranularity.MONTH) "Theo ngày" else "Theo giờ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                SpendingTrendChart(
                    buckets = summary.trendBuckets,
                    granularity = uiState.granularity,
                    hideAmounts = uiState.hideAmounts,
                )
            }

            // 6. Category Breakdown (Interactive Donut + tappable breakdown list)
            FinancialSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Cơ cấu chi tiêu",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Chạm để lọc",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (summary.expenseBreakdown.isEmpty()) {
                    Text(
                        text = "Chưa có khoản chi nào trong kỳ này.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    CategoryDonutChart(
                        items = summary.expenseBreakdown,
                        totalExpenseVnd = summary.totalExpenseVnd,
                        hideAmounts = uiState.hideAmounts,
                        selectedCategory = selectedDonutCategory,
                        onSelectCategory = { cat -> selectedDonutCategory = cat },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    summary.expenseBreakdown.forEachIndexed { index, item ->
                        CategoryBreakdownRow(
                            item = item,
                            hideAmounts = uiState.hideAmounts,
                            highlighted = selectedDonutCategory == item.category,
                            onClick = { onCategoryClick(item.category, summary.period) },
                        )
                        if (index < summary.expenseBreakdown.lastIndex) {
                            HorizontalDivider(
                                color = MoneySaverTheme.colors.border.copy(alpha = 0.6f),
                                thickness = 1.dp,
                            )
                        }
                    }
                }
            }

            // 7. Recent Transactions (Latest 5)
            FinancialSurfaceCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Giao dịch gần đây",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = onViewAllTransactionsClick,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Xem tất cả")
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                uiState.recentTransactions.forEachIndexed { index, tx ->
                    TransactionItemRow(
                        transaction = tx,
                        hideAmounts = uiState.hideAmounts,
                        onClick = { onTransactionClick(tx) },
                        showDateInSubtitle = uiState.granularity == PeriodGranularity.MONTH,
                    )
                    if (index < uiState.recentTransactions.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 56.dp),
                            color = MoneySaverTheme.colors.border.copy(alpha = 0.6f),
                            thickness = 1.dp,
                        )
                    }
                }
            }
        }

        // Preserve optional injected banner hook for test harnesses if customized
        if (budgetAlertsBanner != null && uiState.budgetOverview.configuredCount == 0) {
            budgetAlertsBanner.invoke()
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun DashboardHeader(
    greetingVi: String,
    isDemo: Boolean,
    hideAmounts: Boolean,
    onToggleHideAmounts: () -> Unit,
    onExitDemo: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = greetingVi,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (isDemo) {
                    Surface(
                        onClick = onExitDemo,
                        shape = RoundedCornerShape(10.dp),
                        color = MoneySaverTheme.colors.warningContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Science,
                                contentDescription = null,
                                tint = MoneySaverTheme.colors.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "DEMO · Thoát",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MoneySaverTheme.colors.warning,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Thoát Demo",
                                tint = MoneySaverTheme.colors.warning,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            Text(
                text = "Tổng quan tài chính cá nhân",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(
            onClick = onToggleHideAmounts,
            shape = CircleShape,
            color = MoneySaverTheme.colors.cardSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MoneySaverTheme.colors.border),
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (hideAmounts) "Hiện số tiền" else "Ẩn số tiền",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun PeriodSelectorRow(
    periodLabel: String,
    granularity: PeriodGranularity,
    onGranularityChange: (PeriodGranularity) -> Unit,
    onStepPeriod: (Long) -> Unit,
    onJumpToday: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MoneySaverTheme.colors.cardSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, MoneySaverTheme.colors.border),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onStepPeriod(-1L) },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Kỳ trước",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clickable(onClick = onJumpToday)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                )
                IconButton(
                    onClick = { onStepPeriod(1L) },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Kỳ sau",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MoneySaverTheme.colors.subtleSurface,
            modifier = Modifier.padding(start = 8.dp),
        ) {
            Row(modifier = Modifier.padding(4.dp)) {
                GranularityTab(
                    label = "Ngày",
                    selected = granularity == PeriodGranularity.DAY,
                    onClick = { onGranularityChange(PeriodGranularity.DAY) },
                )
                GranularityTab(
                    label = "Tháng",
                    selected = granularity == PeriodGranularity.MONTH,
                    onClick = { onGranularityChange(PeriodGranularity.MONTH) },
                )
            }
        }
    }
}

@Composable
private fun GranularityTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) MoneySaverTheme.colors.cardSurface else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DashboardBudgetOverviewCard(
    overview: DashboardBudgetOverview,
    hideAmounts: Boolean,
    onClick: () -> Unit,
) {
    FinancialSurfaceCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column {
                    Text(
                        text = "Ngân sách tháng",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (overview.configuredCount > 0) {
                            "${overview.configuredCount} danh mục đang theo dõi"
                        } else {
                            "Chưa thiết lập hạn mức tháng"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Xem ngân sách",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (overview.configuredCount > 0 && overview.totalLimitVnd > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
            val ratio = (overview.totalSpentAgainstLimitsVnd.toFloat() / overview.totalLimitVnd.toFloat())
                .coerceIn(0f, 1f)
            val pct = ((overview.totalSpentAgainstLimitsVnd.toDouble() / overview.totalLimitVnd.toDouble()) * 100.0)
                .roundToInt()
            val animatedRatio by animateFloatAsState(
                targetValue = ratio,
                animationSpec = tween(300),
                label = "dashboardBudgetRatio",
            )
            val hasOver = overview.alerts.any { it.alertLevel == BudgetAlertLevel.OVER }
            val hasWarn = overview.alerts.isNotEmpty()
            val barColor = when {
                hasOver -> MoneySaverTheme.colors.expense
                hasWarn -> MoneySaverTheme.colors.warning
                else -> MaterialTheme.colorScheme.primary
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${VndFormatter.formatAmount(overview.totalSpentAgainstLimitsVnd, hideAmounts)} / ${VndFormatter.formatAmount(overview.totalLimitVnd, hideAmounts)}",
                    style = MaterialTheme.typography.bodyMedium.tabular.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelLarge.tabular,
                    color = barColor,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MoneySaverTheme.colors.subtleSurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedRatio)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                )
            }

            if (overview.alerts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    overview.alerts.take(3).forEach { alert ->
                        val (icon, bg, fg) = alertBadgeStyle(alert.alertLevel)
                        val detail = when (alert.alertLevel) {
                            BudgetAlertLevel.NEAR ->
                                "${alert.category.displayNameVi}: sắp chạm (còn ${VndFormatter.formatAmount(alert.remainingVnd ?: 0L, hideAmounts)})"
                            BudgetAlertLevel.REACHED ->
                                "${alert.category.displayNameVi}: đã chạm hạn mức"
                            BudgetAlertLevel.OVER ->
                                "${alert.category.displayNameVi}: vượt ${VndFormatter.formatAmount(alert.exceededVnd ?: 0L, hideAmounts)}"
                            BudgetAlertLevel.NORMAL -> ""
                        }
                        BudgetAlertBadge(
                            icon = icon,
                            text = detail,
                            background = bg,
                            contentColor = fg,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: CategoryBreakdownItem,
    hideAmounts: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val spec = item.category.uiSpec()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) spec.containerColor(MoneySaverTheme.colors.isDark) else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIconBadge(
            category = item.category,
            size = 40.dp,
            iconSize = 20.dp,
            cornerRadius = 12.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "${item.category.displayNameVi} (${item.transactionCount})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${"%.1f".format(item.sharePercent)}% tổng chi",
                style = MaterialTheme.typography.bodySmall.tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = VndFormatter.formatAmount(item.totalVnd, hideAmounts),
            style = MaterialTheme.typography.titleSmall.tabular,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
