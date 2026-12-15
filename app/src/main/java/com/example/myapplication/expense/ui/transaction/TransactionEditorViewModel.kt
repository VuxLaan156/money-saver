package com.example.myapplication.expense.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.service.NotificationTextSanitizer
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

data class TransactionEditorUiState(
    val editingTransactionId: String? = null,
    val direction: TransactionDirection = TransactionDirection.EXPENSE,
    val amountInput: String = "",
    val descriptionInput: String = "",
    val category: ExpenseCategory = ExpenseCategory.FOOD_DINING,
    val occurredAt: Long = System.currentTimeMillis(),
    val existingTransaction: Transaction? = null,
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
)

@HiltViewModel
class TransactionEditorViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionEditorUiState())
    val uiState: StateFlow<TransactionEditorUiState> = _uiState.asStateFlow()

    private var loadedTransactionKey: String? = "__INIT__"

    fun loadForEdit(transactionId: String?) {
        if (loadedTransactionKey == transactionId) return
        loadedTransactionKey = transactionId
        if (transactionId == null) {
            _uiState.value = TransactionEditorUiState(occurredAt = System.currentTimeMillis())
            return
        }
        viewModelScope.launch {
            val existing = repository.getTransactionById(transactionId) ?: return@launch
            _uiState.value = TransactionEditorUiState(
                editingTransactionId = existing.id,
                direction = existing.direction,
                amountInput = existing.amountVnd.toString(),
                descriptionInput = existing.description,
                category = existing.category,
                occurredAt = existing.occurredAt,
                existingTransaction = existing,
            )
        }
    }

    fun onDirectionChange(direction: TransactionDirection) {
        _uiState.update { state ->
            val nextCategory = when (direction) {
                TransactionDirection.INCOME -> ExpenseCategory.INCOME
                TransactionDirection.EXPENSE ->
                    if (state.category == ExpenseCategory.INCOME) {
                        ExpenseCategory.FOOD_DINING
                    } else {
                        state.category
                    }
            }
            state.copy(direction = direction, category = nextCategory, errorMessage = null)
        }
    }

    fun onAmountChange(raw: String) {
        _uiState.update { it.copy(amountInput = raw, errorMessage = null) }
    }

    fun applyQuickAmount(amountVnd: Long) {
        _uiState.update { it.copy(amountInput = amountVnd.toString(), errorMessage = null) }
    }

    fun onDescriptionChange(raw: String) {
        _uiState.update { it.copy(descriptionInput = raw, errorMessage = null) }
    }

    fun onCategoryChange(category: ExpenseCategory) {
        _uiState.update { state ->
            if (state.direction == TransactionDirection.INCOME) {
                state.copy(category = ExpenseCategory.INCOME, errorMessage = null)
            } else {
                state.copy(category = category, errorMessage = null)
            }
        }
    }

    fun onOccurredAtChange(epochMs: Long) {
        _uiState.update { it.copy(occurredAt = epochMs, errorMessage = null) }
    }

    fun updateVietnamDate(newDate: LocalDate) {
        val currentZoned = Instant.ofEpochMilli(_uiState.value.occurredAt)
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
        val updated = LocalDateTime.of(newDate, currentZoned.toLocalTime())
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            .toInstant()
            .toEpochMilli()
        onOccurredAtChange(updated)
    }

    fun updateVietnamTime(hour: Int, minute: Int) {
        val currentZoned = Instant.ofEpochMilli(_uiState.value.occurredAt)
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
        val updated = LocalDateTime.of(currentZoned.toLocalDate(), LocalTime.of(hour, minute))
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            .toInstant()
            .toEpochMilli()
        onOccurredAtChange(updated)
    }

    fun save() {
        val state = _uiState.value
        if (state.isSubmitting) return

        val parsedAmount = parsePositiveVndInteger(state.amountInput)
        if (parsedAmount == null) {
            _uiState.update { it.copy(errorMessage = "Số tiền VND phải là số nguyên dương.") }
            return
        }
        val cleanDescription = NotificationTextSanitizer.sanitizeDescription(state.descriptionInput)
        if (cleanDescription.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập mô tả giao dịch.") }
            return
        }

        val resolvedCategory = if (state.direction == TransactionDirection.INCOME) {
            ExpenseCategory.INCOME
        } else {
            state.category
        }

        val merchantKey = if (state.direction == TransactionDirection.EXPENSE) {
            NotificationTextSanitizer.extractReliableMerchantKey(cleanDescription)
        } else {
            null
        }

        _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching {
                val existing = state.existingTransaction
                if (existing == null) {
                    val newTx = Transaction(
                        ledger = settingsStore.currentLedger(),
                        origin = TransactionOrigin.MANUAL,
                        sourceId = null,
                        eventFingerprint = null,
                        direction = state.direction,
                        amountVnd = parsedAmount,
                        occurredAt = state.occurredAt,
                        description = cleanDescription,
                        merchantKey = merchantKey,
                        category = resolvedCategory,
                        categorySource = if (state.direction == TransactionDirection.INCOME) {
                            CategorySource.INCOME
                        } else {
                            CategorySource.MANUAL
                        },
                    )
                    repository.insertManualTransaction(newTx)
                } else {
                    val updated = existing.copy(
                        direction = state.direction,
                        amountVnd = parsedAmount,
                        occurredAt = state.occurredAt,
                        description = cleanDescription,
                        merchantKey = merchantKey,
                        category = resolvedCategory,
                    )
                    repository.updateManualTransaction(updated)
                }
            }.onSuccess {
                _uiState.update { it.copy(isSubmitting = false, saved = true, errorMessage = null) }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = "Không thể lưu giao dịch. Vui lòng thử lại.",
                    )
                }
            }
        }
    }

    fun delete() {
        val state = _uiState.value
        val id = state.editingTransactionId ?: return
        if (state.isSubmitting) return
        _uiState.update { it.copy(isSubmitting = true) }
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _uiState.update { it.copy(isSubmitting = false, deleted = true) }
        }
    }

    companion object {
        fun parsePositiveVndInteger(input: String): Long? {
            val value = input.trim()
            if (!Regex("""[0-9]+|[0-9]{1,3}([., ])[0-9]{3}(?:\1[0-9]{3})*""").matches(value)) return null
            val trimmed = value.filter { it.isDigit() }
            val amount = trimmed.toLongOrNull() ?: return null
            return amount.takeIf { it > 0L }
        }
    }
}
