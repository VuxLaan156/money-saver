package com.example.myapplication.expense.domain.model

enum class LedgerType {
    LIVE,
    DEMO,
}

enum class TransactionOrigin {
    NOTIFICATION,
    MANUAL,
    SIMULATED,
}

enum class TransactionDirection {
    INCOME,
    EXPENSE,
}

enum class ExpenseCategory(val displayNameVi: String, val isDefinedExpense: Boolean) {
    FOOD_DINING("Ăn uống", true),
    TRANSPORTATION("Di chuyển", true),
    SHOPPING("Mua sắm", true),
    STUDY("Học tập", true),
    UTILITIES("Tiện ích", true),
    OTHER("Khác", true),
    UNCATEGORIZED("Chưa phân loại", false),
    INCOME("Thu nhập", false);

    companion object {
        val definedExpenseCategories: List<ExpenseCategory> =
            entries.filter { it.isDefinedExpense }

        val selectableExpenseCategories: List<ExpenseCategory> =
            entries.filter { it != INCOME }

        fun fromApiName(raw: String): ExpenseCategory? = when (raw.trim().uppercase()) {
            "FOOD_DINING" -> FOOD_DINING
            "TRANSPORTATION" -> TRANSPORTATION
            "SHOPPING" -> SHOPPING
            "STUDY" -> STUDY
            "UTILITIES" -> UTILITIES
            "OTHER" -> OTHER
            "UNCATEGORIZED" -> UNCATEGORIZED
            else -> null
        }
    }
}

enum class CategorySource {
    INCOME,
    MEMORY,
    KEYWORD,
    AI,
    MANUAL,
    UNCLASSIFIED,
}

enum class BudgetAlertLevel(val severity: Int, val displayNameVi: String) {
    NORMAL(0, "Bình thường"),
    NEAR(1, "Sắp chạm hạn mức"),
    REACHED(2, "Đã chạm hạn mức"),
    OVER(3, "Vượt hạn mức"),
}
