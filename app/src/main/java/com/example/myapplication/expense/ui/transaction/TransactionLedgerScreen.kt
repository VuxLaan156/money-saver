package com.example.myapplication.expense.ui.transaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.components.CategoryIconBadge
import com.example.myapplication.expense.ui.components.FinancialSurfaceCard
import com.example.myapplication.expense.ui.components.MoneyEmptyState
import com.example.myapplication.expense.ui.components.TransactionItemRow
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionLedgerScreen(
    modifier: Modifier = Modifier,
    initialCategoryFilter: ExpenseCategory? = null,
    period: LongRange = Long.MIN_VALUE..Long.MAX_VALUE,
    periodLabel: String? = null,
    onClearFilter: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onTransactionClick: (Transaction) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    viewModel: TransactionLedgerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showDateSheet by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<Transaction?>(null) }

    val hasExternalPeriod = !period.isEmpty() && period != (Long.MIN_VALUE..Long.MAX_VALUE)
    val effectiveTransactions = remember(uiState.transactions, initialCategoryFilter, period, hasExternalPeriod) {
        uiState.transactions.filter { tx ->
            val catOk = initialCategoryFilter == null || tx.category == initialCategoryFilter
            val periodOk = !hasExternalPeriod || tx.occurredAt in period
            catOk && periodOk
        }
    }
    val groupedDays = remember(effectiveTransactions) {
        groupTransactionsByDay(effectiveTransactions)
    }

    val activeFilterCount = listOfNotNull(
        initialCategoryFilter ?: uiState.filter.category,
        uiState.filter.direction,
        uiState.filter.datePreset.takeIf { it != LedgerDatePreset.ALL },
        periodLabel.takeIf { hasExternalPeriod },
    ).size + if (uiState.filter.searchQuery.isNotBlank()) 1 else 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Giao dịch",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (uiState.activeLedger == LedgerType.DEMO) {
                    Surface(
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
                                text = "DEMO",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MoneySaverTheme.colors.warning,
                            )
                        }
                    }
                }
            }

            if (activeFilterCount > 0) {
                TextButton(
                    onClick = {
                        viewModel.clearLocalFilters()
                        onClearFilter()
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterListOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Xóa bộ lọc")
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = uiState.filter.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text("Tìm giao dịch, cửa hàng...") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (uiState.filter.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Xóa tìm kiếm",
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MoneySaverTheme.colors.border,
                focusedContainerColor = MoneySaverTheme.colors.cardSurface,
                unfocusedContainerColor = MoneySaverTheme.colors.cardSurface,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (initialCategoryFilter != null) {
                FilterChip(
                    selected = true,
                    onClick = onClearFilter,
                    label = { Text(initialCategoryFilter.displayNameVi) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Xóa lọc danh mục",
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            if (hasExternalPeriod && !periodLabel.isNullOrBlank()) {
                FilterChip(
                    selected = true,
                    onClick = onClearFilter,
                    label = { Text(periodLabel) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Xóa lọc kỳ",
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                )
            }

            FilterChip(
                selected = uiState.filter.direction == null,
                onClick = { viewModel.onDirectionFilterChange(null) },
                label = { Text("Tất cả") },
                shape = RoundedCornerShape(12.dp),
            )
            FilterChip(
                selected = uiState.filter.direction == TransactionDirection.EXPENSE,
                onClick = {
                    val next = if (uiState.filter.direction == TransactionDirection.EXPENSE) null else TransactionDirection.EXPENSE
                    viewModel.onDirectionFilterChange(next)
                },
                label = { Text("Chi tiêu") },
                shape = RoundedCornerShape(12.dp),
            )
            FilterChip(
                selected = uiState.filter.direction == TransactionDirection.INCOME,
                onClick = {
                    val next = if (uiState.filter.direction == TransactionDirection.INCOME) null else TransactionDirection.INCOME
                    viewModel.onDirectionFilterChange(next)
                },
                label = { Text("Thu nhập") },
                shape = RoundedCornerShape(12.dp),
            )
            FilterChip(
                selected = uiState.filter.datePreset != LedgerDatePreset.ALL,
                onClick = { showDateSheet = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        if (uiState.filter.datePreset == LedgerDatePreset.ALL) "Thời gian"
                        else uiState.filter.datePreset.labelVi,
                    )
                },
                shape = RoundedCornerShape(12.dp),
            )
            FilterChip(
                selected = uiState.filter.category != null,
                onClick = { showCategorySheet = true },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(uiState.filter.category?.displayNameVi ?: "Danh mục")
                },
                shape = RoundedCornerShape(12.dp),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (groupedDays.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal),
                contentAlignment = Alignment.Center,
            ) {
                if (uiState.hasAnyTransactionsInLedger && activeFilterCount > 0) {
                    MoneyEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Không tìm thấy giao dịch",
                        subtitle = "Thử thay đổi từ khóa hoặc xóa bộ lọc đang áp dụng.",
                        actionLabel = "Xóa bộ lọc",
                        onAction = {
                            viewModel.clearLocalFilters()
                            onClearFilter()
                        },
                    )
                } else {
                    MoneyEmptyState(
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        title = "Chưa có giao dịch nào trong sổ",
                        subtitle = "Bạn có thể cấp quyền đọc thông báo ngân hàng hoặc nhấn + để thêm giao dịch thủ công.",
                        actionLabel = "Thêm giao dịch",
                        onAction = onAddClick,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = MoneySaverTheme.spacing.screenHorizontal,
                    end = MoneySaverTheme.spacing.screenHorizontal,
                    top = 4.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(groupedDays, key = { it.date.toString() }) { group ->
                    DayGroupCard(
                        group = group,
                        hideAmounts = uiState.hideAmounts,
                        onTransactionClick = onTransactionClick,
                        onRequestDelete = { tx -> pendingDeleteTx = tx },
                    )
                }
            }
        }
    }

    if (showDateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Lọc theo thời gian",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(modifier = Modifier.height(4.dp))
                LedgerDatePreset.entries.forEach { preset ->
                    val selected = uiState.filter.datePreset == preset
                    Surface(
                        onClick = {
                            viewModel.onDatePresetChange(preset)
                            showDateSheet = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MoneySaverTheme.colors.subtleSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = preset.labelVi,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showCategorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCategorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Lọc theo danh mục",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (uiState.filter.category != null) {
                        TextButton(onClick = {
                            viewModel.onCategoryFilterChange(null)
                            showCategorySheet = false
                        }) {
                            Text("Bỏ chọn")
                        }
                    }
                }
                ExpenseCategory.entries.forEach { category ->
                    val selected = uiState.filter.category == category
                    Surface(
                        onClick = {
                            viewModel.onCategoryFilterChange(if (selected) null else category)
                            showCategorySheet = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MoneySaverTheme.colors.subtleSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CategoryIconBadge(category = category, size = 36.dp, iconSize = 18.dp, cornerRadius = 10.dp)
                            Text(
                                text = category.displayNameVi,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    pendingDeleteTx?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("Xóa giao dịch?") },
            text = {
                Text(
                    "Bạn có chắc muốn xóa \"${target.description}\" (${VndFormatter.formatAmount(target.amountVnd)})? Tổng thu chi và ngân sách tháng sẽ được cập nhật ngay.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = target.id
                        pendingDeleteTx = null
                        viewModel.deleteTransaction(id) {
                            onShowMessage("Đã xóa giao dịch")
                        }
                    },
                ) {
                    Text("Xóa", color = MoneySaverTheme.colors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTx = null }) {
                    Text("Hủy")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayGroupCard(
    group: DayTransactionGroup,
    hideAmounts: Boolean,
    onTransactionClick: (Transaction) -> Unit,
    onRequestDelete: (Transaction) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MoneySaverTheme.colors.cardSurface,
        border = BorderStroke(1.dp, MoneySaverTheme.colors.border),
        shadowElevation = if (MoneySaverTheme.colors.isDark) 0.dp else 1.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Day header with daily total
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MoneySaverTheme.colors.subtleSurface.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = group.headerLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = VndFormatter.formatSignedNet(group.dailyNetVnd, hideAmounts),
                    style = MaterialTheme.typography.labelLarge.tabular,
                    color = if (group.dailyNetVnd >= 0L) MoneySaverTheme.colors.income else MoneySaverTheme.colors.expense,
                )
            }

            group.transactions.forEachIndexed { index, tx ->
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (value == SwipeToDismissBoxValue.EndToStart) {
                            onRequestDelete(tx)
                        }
                        false
                    },
                )

                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    backgroundContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MoneySaverTheme.colors.expenseContainer)
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Xóa giao dịch",
                                tint = MoneySaverTheme.colors.expense,
                            )
                        }
                    },
                ) {
                    Box(modifier = Modifier.background(MoneySaverTheme.colors.cardSurface)) {
                        TransactionItemRow(
                            transaction = tx,
                            hideAmounts = hideAmounts,
                            onClick = { onTransactionClick(tx) },
                            showDateInSubtitle = false,
                        )
                    }
                }

                if (index < group.transactions.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 72.dp),
                        color = MoneySaverTheme.colors.border.copy(alpha = 0.6f),
                        thickness = 1.dp,
                    )
                }
            }
        }
    }
}

private fun groupTransactionsByDay(items: List<Transaction>): List<DayTransactionGroup> {
    if (items.isEmpty()) return emptyList()
    val today = PeriodBoundsCalculator.currentVietnamDate()
    val sorted = items.sortedByDescending { it.occurredAt }
    val byDate = linkedMapOf<java.time.LocalDate, MutableList<Transaction>>()
    for (tx in sorted) {
        val localDate = Instant.ofEpochMilli(tx.occurredAt)
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            .toLocalDate()
        byDate.getOrPut(localDate) { mutableListOf() }.add(tx)
    }
    return byDate.entries.map { (date, txs) ->
        var income = 0L
        var expense = 0L
        for (tx in txs) {
            if (tx.direction == TransactionDirection.INCOME) {
                income = Math.addExact(income, tx.amountVnd)
            } else {
                expense = Math.addExact(expense, tx.amountVnd)
            }
        }
        DayTransactionGroup(
            date = date,
            headerLabel = VndFormatter.formatDaySectionHeader(date, today),
            dailyNetVnd = Math.subtractExact(income, expense),
            dailyExpenseVnd = expense,
            dailyIncomeVnd = income,
            transactions = txs,
        )
    }
}
