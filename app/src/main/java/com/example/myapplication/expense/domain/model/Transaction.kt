package com.example.myapplication.expense.domain.model

import java.util.UUID

data class Transaction(
    val id: String = UUID.randomUUID().toString(),
    val ledger: LedgerType,
    val origin: TransactionOrigin,
    val sourceId: String?,
    val eventFingerprint: String?,
    val direction: TransactionDirection,
    val amountVnd: Long,
    val occurredAt: Long,
    val description: String,
    val merchantKey: String?,
    val category: ExpenseCategory,
    val categorySource: CategorySource,
    val editVersion: Int = 0,
) {
    init {
        require(amountVnd > 0L) { "amountVnd must be a positive integer VND value" }
        require(editVersion >= 0) { "editVersion must be non-negative" }
        if (direction == TransactionDirection.INCOME) {
            require(category == ExpenseCategory.INCOME) {
                "Income transaction must use ExpenseCategory.INCOME"
            }
        } else {
            require(category != ExpenseCategory.INCOME) {
                "Expense transaction cannot use ExpenseCategory.INCOME"
            }
        }
    }
}
