package com.example.myapplication.expense.domain.model

data class MonthlyBudget(
    val ledger: LedgerType,
    val yearMonth: String,
    val category: ExpenseCategory,
    val limitVnd: Long,
    val alertLevel: BudgetAlertLevel = BudgetAlertLevel.NORMAL,
) {
    init {
        require(YEAR_MONTH_REGEX.matches(yearMonth)) { "yearMonth must follow YYYY-MM format" }
        require(category.isDefinedExpense) {
            "Monthly budget only accepts defined expense categories"
        }
        require(limitVnd > 0L) { "limitVnd must be a positive integer VND amount" }
    }

    companion object {
        private val YEAR_MONTH_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])$""")
    }
}

data class MonthlyBudgetStatus(
    val yearMonth: String,
    val category: ExpenseCategory,
    val limitVnd: Long?,
    val spentVnd: Long,
    val alertLevel: BudgetAlertLevel,
    val remainingVnd: Long?,
    val exceededVnd: Long?,
)
