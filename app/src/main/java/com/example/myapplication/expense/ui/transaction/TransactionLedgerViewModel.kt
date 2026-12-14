package com.example.myapplication.expense.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class TransactionLedgerUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val selectedCategoryFilter: ExpenseCategory? = null,
    val transactions: List<Transaction> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionLedgerViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    settingsStore: ExpenseSettingsStore,
) : ViewModel() {

    private val categoryFilter = MutableStateFlow<ExpenseCategory?>(null)

    private val ledgerTransactions = settingsStore.activeLedger.flatMapLatest { ledger ->
        repository.observeTransactions(ledger)
    }

    val uiState: StateFlow<TransactionLedgerUiState> = combine(
        settingsStore.activeLedger,
        categoryFilter,
        ledgerTransactions,
    ) { ledger, filter, items ->
        val filtered = if (filter == null) items else items.filter { it.category == filter }
        TransactionLedgerUiState(
            activeLedger = ledger,
            selectedCategoryFilter = filter,
            transactions = filtered,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransactionLedgerUiState(activeLedger = settingsStore.currentLedger()),
    )

    fun setCategoryFilter(category: ExpenseCategory?) {
        categoryFilter.value = category
    }
}
