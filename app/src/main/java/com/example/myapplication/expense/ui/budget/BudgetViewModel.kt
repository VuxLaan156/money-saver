package com.example.myapplication.expense.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.usecase.EvaluateMonthlyBudgetUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

data class BudgetUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val selectedMonth: YearMonth = PeriodBoundsCalculator.currentVietnamYearMonth(),
    val isEditableMonth: Boolean = true,
    val canPostSystemNotifications: Boolean = true,
    val hideAmounts: Boolean = false,
    val items: List<MonthlyBudgetStatus> = emptyList(),
    val configuredCount: Int = 0,
    val totalConfiguredBudgetVnd: Long = 0L,
    val totalSpentInConfiguredBudgetsVnd: Long = 0L,
    val totalRemainingVnd: Long = 0L,
    val totalExceededVnd: Long = 0L,
    val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    private val uiPreferencesStore: UiPreferencesStore,
    private val evaluator: EvaluateMonthlyBudgetUseCase,
    private val notifier: BudgetAlertNotifier,
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(PeriodBoundsCalculator.currentVietnamYearMonth())
    private val errorMessage = MutableStateFlow<String?>(null)
    private val postPermissionGranted = MutableStateFlow(notifier.hasPostNotificationPermission())

    private val monthDataFlow = combine(
        settingsStore.activeLedger,
        selectedMonth,
    ) { ledger, month -> ledger to month }
        .flatMapLatest { (ledger, month) ->
            val range = PeriodBoundsCalculator.forMonth(month)
            combine(
                repository.observeMonthlyBudgets(ledger, range.yearMonthKey),
                repository.observeTransactionsInRange(
                    ledger = ledger,
                    startInclusiveUtcMs = range.startInclusiveUtcMs,
                    endExclusiveUtcMs = range.endExclusiveUtcMs,
                ),
            ) { budgets, transactions ->
                val budgetByCat = budgets.associateBy { it.category }
                val spentByCat = mutableMapOf<ExpenseCategory, Long>()
                for (tx in transactions) {
                    if (tx.direction == TransactionDirection.EXPENSE && tx.category.isDefinedExpense) {
                        spentByCat[tx.category] =
                            Math.addExact(spentByCat[tx.category] ?: 0L, tx.amountVnd)
                    }
                }
                val statuses = ExpenseCategory.definedExpenseCategories.map { cat ->
                    evaluator.buildStatus(
                        yearMonth = range.yearMonthKey,
                        category = cat,
                        limitVnd = budgetByCat[cat]?.limitVnd,
                        spentVnd = spentByCat[cat] ?: 0L,
                    )
                }.sortedBy { it.limitVnd == null }
                Triple(ledger, month, statuses)
            }
        }

    val uiState: StateFlow<BudgetUiState> = combine(
        monthDataFlow,
        errorMessage,
        postPermissionGranted,
        uiPreferencesStore.hideAmounts,
    ) { (ledger, month, statuses), err, hasPerm, hideAmounts ->
        val configured = statuses.filter { it.limitVnd != null }
        var totalLimit = 0L
        var totalSpent = 0L
        for (item in configured) {
            totalLimit = Math.addExact(totalLimit, item.limitVnd ?: 0L)
            totalSpent = Math.addExact(totalSpent, item.spentVnd)
        }
        val remaining = if (totalSpent <= totalLimit) Math.subtractExact(totalLimit, totalSpent) else 0L
        val exceeded = if (totalSpent > totalLimit) Math.subtractExact(totalSpent, totalLimit) else 0L

        BudgetUiState(
            activeLedger = ledger,
            selectedMonth = month,
            isEditableMonth = evaluator.isMonthEditable(month),
            canPostSystemNotifications = hasPerm,
            hideAmounts = hideAmounts,
            items = statuses,
            configuredCount = configured.size,
            totalConfiguredBudgetVnd = totalLimit,
            totalSpentInConfiguredBudgetsVnd = totalSpent,
            totalRemainingVnd = remaining,
            totalExceededVnd = exceeded,
            errorMessage = err,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BudgetUiState(
            activeLedger = settingsStore.currentLedger(),
            hideAmounts = uiPreferencesStore.hideAmounts.value,
        ),
    )

    fun stepMonth(delta: Long) {
        selectedMonth.value = selectedMonth.value.plusMonths(delta)
        errorMessage.value = null
    }

    fun jumpToCurrentMonth() {
        selectedMonth.value = PeriodBoundsCalculator.currentVietnamYearMonth()
        errorMessage.value = null
    }

    fun refreshNotificationPermission() {
        postPermissionGranted.value = notifier.hasPostNotificationPermission()
        viewModelScope.launch {
            repository.syncBudgetNotificationsForCurrentMonth()
        }
    }

    fun saveLimit(category: ExpenseCategory, rawAmount: String): Boolean {
        val month = selectedMonth.value
        if (!evaluator.isMonthEditable(month)) {
            errorMessage.value = "Chỉ có thể đặt hoặc sửa hạn mức cho tháng hiện tại và tương lai."
            return false
        }
        val parsed = evaluator.validateLimitInput(rawAmount)
        if (parsed == null) {
            errorMessage.value = "Hạn mức phải là số nguyên dương VND (không để trống, không âm, không lẻ đồng)."
            return false
        }
        errorMessage.value = null
        viewModelScope.launch {
            repository.upsertMonthlyBudget(
                ledger = settingsStore.currentLedger(),
                yearMonth = month.toString(),
                category = category,
                limitVnd = parsed,
            )
        }
        return true
    }

    fun removeLimit(category: ExpenseCategory) {
        val month = selectedMonth.value
        errorMessage.value = null
        viewModelScope.launch {
            repository.removeMonthlyBudget(
                ledger = settingsStore.currentLedger(),
                yearMonth = month.toString(),
                category = category,
            )
        }
    }

    fun clearError() {
        errorMessage.value = null
    }
}
