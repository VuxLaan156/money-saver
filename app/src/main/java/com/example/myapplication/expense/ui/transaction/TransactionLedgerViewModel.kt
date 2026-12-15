package com.example.myapplication.expense.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class TransactionLedgerUiState(
    val activeLedger: LedgerType = LedgerType.LIVE,
    val transactions: List<Transaction> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TransactionLedgerViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    settingsStore: ExpenseSettingsStore,
) : ViewModel() {

    val uiState: StateFlow<TransactionLedgerUiState> = settingsStore.activeLedger.flatMapLatest { ledger ->
        repository.observeTransactions(ledger).map { items ->
            TransactionLedgerUiState(activeLedger = ledger, transactions = items)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransactionLedgerUiState(activeLedger = settingsStore.currentLedger()),
    )

}
