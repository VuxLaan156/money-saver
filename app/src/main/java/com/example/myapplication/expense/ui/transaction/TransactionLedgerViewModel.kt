package com.example.myapplication.expense.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.data.service.NotificationTextSanitizer
import com.example.myapplication.expense.ui.common.VndFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

enum class LedgerDatePreset(val labelVi: String) {
    ALL("Tất cả thời gian"),
    TODAY("Hôm nay"),
    THIS_MONTH("Tháng này"),
    LAST_MONTH("Tháng trước"),
}

data class DayTransactionGroup(
    val date: LocalDate,
    val headerLabel: String,
    val dailyNetVnd: Long,
    val dailyExpenseVnd: Long,
    val dailyIncomeVnd: Long,
    val transactions: List<Transaction>,
)

data class LedgerFilterState(
    val searchQuery: String = "",
    val direction: TransactionDirection? = null,
    val category: ExpenseCategory? = null,
    val datePreset: LedgerDatePreset = LedgerDatePreset.ALL,
)

data class TransactionLedgerUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val hideAmounts: Boolean = false,
    val transactions: List<Transaction> = emptyList(),
    val groupedDays: List<DayTransactionGroup> = emptyList(),
    val totalIncomeVnd: Long = 0L,
    val totalExpenseVnd: Long = 0L,
    val filter: LedgerFilterState = LedgerFilterState(),
    val hasAnyTransactionsInLedger: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionLedgerViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    settingsStore: ExpenseSettingsStore,
    private val uiPreferencesStore: UiPreferencesStore,
) : ViewModel() {

    private val filterState = MutableStateFlow(LedgerFilterState())

    val uiState: StateFlow<TransactionLedgerUiState> = combine(
        settingsStore.activeLedger.flatMapLatest { ledger ->
            repository.observeTransactions(ledger).combine(MutableStateFlow(ledger)) { items, l -> l to items }
        },
        filterState,
        uiPreferencesStore.hideAmounts,
    ) { (ledger, allItems), filter, hideAmounts ->
        val filtered = applyFilters(allItems, filter)
        val grouped = groupByDay(filtered)
        var totalIncome = 0L
        var totalExpense = 0L
        for (tx in filtered) {
            if (tx.direction == TransactionDirection.INCOME) {
                totalIncome = Math.addExact(totalIncome, tx.amountVnd)
            } else {
                totalExpense = Math.addExact(totalExpense, tx.amountVnd)
            }
        }
        TransactionLedgerUiState(
            activeLedger = ledger,
            hideAmounts = hideAmounts,
            transactions = filtered,
            groupedDays = grouped,
            totalIncomeVnd = totalIncome,
            totalExpenseVnd = totalExpense,
            filter = filter,
            hasAnyTransactionsInLedger = allItems.isNotEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransactionLedgerUiState(
            activeLedger = settingsStore.currentLedger(),
            hideAmounts = uiPreferencesStore.hideAmounts.value,
        ),
    )

    fun onSearchQueryChange(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun onDirectionFilterChange(direction: TransactionDirection?) {
        filterState.value = filterState.value.copy(direction = direction)
    }

    fun onCategoryFilterChange(category: ExpenseCategory?) {
        filterState.value = filterState.value.copy(category = category)
    }

    fun onDatePresetChange(preset: LedgerDatePreset) {
        filterState.value = filterState.value.copy(datePreset = preset)
    }

    fun clearLocalFilters() {
        filterState.value = LedgerFilterState()
    }

    fun deleteTransaction(id: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            if (repository.deleteTransaction(id)) {
                onDeleted()
            }
        }
    }

    private fun applyFilters(
        items: List<Transaction>,
        filter: LedgerFilterState,
    ): List<Transaction> {
        val queryNorm = NotificationTextSanitizer.normalizeAscii(filter.searchQuery)
        val dateRange = when (filter.datePreset) {
            LedgerDatePreset.ALL -> null
            LedgerDatePreset.TODAY -> {
                val r = PeriodBoundsCalculator.forDay(PeriodBoundsCalculator.currentVietnamDate())
                r.startInclusiveUtcMs until r.endExclusiveUtcMs
            }
            LedgerDatePreset.THIS_MONTH -> {
                val r = PeriodBoundsCalculator.forMonth(PeriodBoundsCalculator.currentVietnamYearMonth())
                r.startInclusiveUtcMs until r.endExclusiveUtcMs
            }
            LedgerDatePreset.LAST_MONTH -> {
                val r = PeriodBoundsCalculator.forMonth(
                    PeriodBoundsCalculator.currentVietnamYearMonth().minusMonths(1L),
                )
                r.startInclusiveUtcMs until r.endExclusiveUtcMs
            }
        }

        return items.filter { tx ->
            if (filter.direction != null && tx.direction != filter.direction) return@filter false
            if (filter.category != null && tx.category != filter.category) return@filter false
            if (dateRange != null && tx.occurredAt !in dateRange) return@filter false
            if (queryNorm.isNotBlank()) {
                val descNorm = NotificationTextSanitizer.normalizeAscii(tx.description)
                val catNorm = NotificationTextSanitizer.normalizeAscii(tx.category.displayNameVi)
                if (!descNorm.contains(queryNorm) && !catNorm.contains(queryNorm)) return@filter false
            }
            true
        }
    }

    private fun groupByDay(items: List<Transaction>): List<DayTransactionGroup> {
        if (items.isEmpty()) return emptyList()
        val today = PeriodBoundsCalculator.currentVietnamDate()
        val sorted = items.sortedByDescending { it.occurredAt }
        val byDate = linkedMapOf<LocalDate, MutableList<Transaction>>()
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
}
