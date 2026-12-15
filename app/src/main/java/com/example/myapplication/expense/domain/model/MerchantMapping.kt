package com.example.myapplication.expense.domain.model

data class MerchantMapping(
    val ledger: LedgerType,
    val merchantKey: String,
    val category: ExpenseCategory,
    val updatedAt: Long,
) {
    init {
        require(merchantKey.isNotBlank()) { "merchantKey must not be blank" }
        require(category.isDefinedExpense) {
            "Personal merchant rule only accepts defined expense categories"
        }
    }
}
