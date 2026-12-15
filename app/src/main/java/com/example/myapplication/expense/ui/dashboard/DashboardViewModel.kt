package com.example.myapplication.expense.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.data.local.PeriodRange
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.usecase.AggregatePeriodUseCase
import com.example.myapplication.expense.domain.usecase.PeriodSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class DashboardUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val granularity: PeriodGranularity = PeriodGranularity.MONTH,
    val summary: PeriodSummary = PeriodSummary(
        period = PeriodBoundsCalculator.forMonth(PeriodBoundsCalculator.currentVietnamYearMonth()),
        totalIncomeVnd = 0L,
        totalExpenseVnd = 0L,
        netBalanceVnd = 0L,
        expenseBreakdown = emptyList(),
        trendBuckets = emptyList(),
        transactionCount = 0,
    ),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    private val aggregatePeriodUseCase: AggregatePeriodUseCase,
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
            repository.observeTransactionsInRange(
                ledger = ledger,
                startInclusiveUtcMs = period.startInclusiveUtcMs,
                endExclusiveUtcMs = period.endExclusiveUtcMs,
            ).map { transactions ->
                DashboardUiState(
                    activeLedger = ledger,
                    granularity = period.granularity,
                    summary = aggregatePeriodUseCase.aggregate(period, transactions),
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DashboardUiState(activeLedger = settingsStore.currentLedger()),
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

    fun exitDemoMode() {
        settingsStore.setActiveLedger(LedgerType.LIVE)
    }
}
