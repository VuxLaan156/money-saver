package com.example.myapplication.expense.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.data.local.PeriodRange
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.usecase.AggregatePeriodUseCase
import com.example.myapplication.expense.domain.usecase.EvaluateMonthlyBudgetUseCase
import com.example.myapplication.expense.domain.usecase.PeriodSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.YearMonth
import javax.inject.Inject

data class DashboardBudgetOverview(
    val configuredCount: Int = 0,
    val totalLimitVnd: Long = 0L,
    val totalSpentAgainstLimitsVnd: Long = 0L,
    val alerts: List<MonthlyBudgetStatus> = emptyList(),
)

data class DashboardUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val granularity: PeriodGranularity = PeriodGranularity.MONTH,
    val hideAmounts: Boolean = false,
    val greetingVi: String = "Chào bạn",
    val summary: PeriodSummary = PeriodSummary(
        period = PeriodBoundsCalculator.forMonth(PeriodBoundsCalculator.currentVietnamYearMonth()),
        totalIncomeVnd = 0L,
        totalExpenseVnd = 0L,
        netBalanceVnd = 0L,
        expenseBreakdown = emptyList(),
        trendBuckets = emptyList(),
        transactionCount = 0,
    ),
    val budgetOverview: DashboardBudgetOverview = DashboardBudgetOverview(),
    val recentTransactions: List<Transaction> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    private val uiPreferencesStore: UiPreferencesStore,
    private val aggregatePeriodUseCase: AggregatePeriodUseCase,
    private val evaluateMonthlyBudgetUseCase: EvaluateMonthlyBudgetUseCase,
) : ViewModel() {

    private val granularity = MutableStateFlow(PeriodGranularity.MONTH)
    private val anchorDate = MutableStateFlow(PeriodBoundsCalculator.currentVietnamDate())

    private val selectedPeriod: StateFlow<PeriodRange> = combine(granularity, anchorDate) { gran, date ->
        when (gran) {
            PeriodGranularity.DAY -> PeriodBoundsCalculator.forDay(date)
            PeriodGranularity.MONTH -> PeriodBoundsCalculator.forMonth(YearMonth.from(date))
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PeriodBoundsCalculator.forMonth(PeriodBoundsCalculator.currentVietnamYearMonth()),
    )

    val uiState: StateFlow<DashboardUiState> = combine(
        settingsStore.activeLedger,
        selectedPeriod,
    ) { ledger, period -> ledger to period }
        .flatMapLatest { (ledger, period) ->
            val monthRange = PeriodBoundsCalculator.forMonth(YearMonth.parse(period.yearMonthKey))
            combine(
                repository.observeTransactionsInRange(
                    ledger = ledger,
                    startInclusiveUtcMs = period.startInclusiveUtcMs,
                    endExclusiveUtcMs = period.endExclusiveUtcMs,
                ),
                repository.observeMonthlyBudgets(ledger, period.yearMonthKey),
                repository.observeTransactionsInRange(
                    ledger = ledger,
                    startInclusiveUtcMs = monthRange.startInclusiveUtcMs,
                    endExclusiveUtcMs = monthRange.endExclusiveUtcMs,
                ),
                uiPreferencesStore.hideAmounts,
            ) { periodTx, monthBudgets, monthTx, hideAmounts ->
                val summary = aggregatePeriodUseCase.aggregate(period, periodTx)
                val recent = periodTx.sortedByDescending { it.occurredAt }.take(5)

                val spentByCat = mutableMapOf<ExpenseCategory, Long>()
                for (tx in monthTx) {
                    if (tx.direction == TransactionDirection.EXPENSE && tx.category.isDefinedExpense) {
                        spentByCat[tx.category] = Math.addExact(spentByCat[tx.category] ?: 0L, tx.amountVnd)
                    }
                }

                var totalLimit = 0L
                var totalSpentInLimits = 0L
                val alerts = mutableListOf<MonthlyBudgetStatus>()
                for (budget in monthBudgets) {
                    val spent = spentByCat[budget.category] ?: 0L
                    totalLimit = Math.addExact(totalLimit, budget.limitVnd)
                    totalSpentInLimits = Math.addExact(totalSpentInLimits, spent)
                    val status = evaluateMonthlyBudgetUseCase.buildStatus(
                        yearMonth = period.yearMonthKey,
                        category = budget.category,
                        limitVnd = budget.limitVnd,
                        spentVnd = spent,
                    )
                    if (status.alertLevel != BudgetAlertLevel.NORMAL) {
                        alerts.add(status)
                    }
                }
                alerts.sortByDescending { it.alertLevel.severity }

                DashboardUiState(
                    activeLedger = ledger,
                    granularity = period.granularity,
                    hideAmounts = hideAmounts,
                    greetingVi = computeGreetingVi(),
                    summary = summary,
                    budgetOverview = DashboardBudgetOverview(
                        configuredCount = monthBudgets.size,
                        totalLimitVnd = totalLimit,
                        totalSpentAgainstLimitsVnd = totalSpentInLimits,
                        alerts = alerts,
                    ),
                    recentTransactions = recent,
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DashboardUiState(
                activeLedger = settingsStore.currentLedger(),
                hideAmounts = uiPreferencesStore.hideAmounts.value,
                greetingVi = computeGreetingVi(),
            ),
        )

    fun setGranularity(next: PeriodGranularity) {
        granularity.value = next
    }

    fun stepPeriod(delta: Long) {
        anchorDate.value = when (granularity.value) {
            PeriodGranularity.DAY -> anchorDate.value.plusDays(delta)
            PeriodGranularity.MONTH -> anchorDate.value.plusMonths(delta)
        }
    }

    fun jumpToToday() {
        anchorDate.value = PeriodBoundsCalculator.currentVietnamDate()
    }

    fun toggleHideAmounts() {
        uiPreferencesStore.toggleHideAmounts()
    }

    fun exitDemoMode() {
        settingsStore.setActiveLedger(LedgerType.LIVE)
    }

    private fun computeGreetingVi(): String {
        val hour = Instant.now().atZone(PeriodBoundsCalculator.VIETNAM_ZONE).hour
        return when (hour) {
            in 5..11 -> "Chào buổi sáng"
            in 12..17 -> "Chào buổi chiều"
            else -> "Chào buổi tối"
        }
    }
}
