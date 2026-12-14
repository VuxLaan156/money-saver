package com.example.myapplication.expense.data.local

import androidx.room.TypeConverter
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin

class ExpenseTypeConverters {
    @TypeConverter
    fun fromLedgerType(value: LedgerType): String = value.name

    @TypeConverter
    fun toLedgerType(value: String): LedgerType = LedgerType.valueOf(value)

    @TypeConverter
    fun fromTransactionOrigin(value: TransactionOrigin): String = value.name

    @TypeConverter
    fun toTransactionOrigin(value: String): TransactionOrigin = TransactionOrigin.valueOf(value)

    @TypeConverter
    fun fromTransactionDirection(value: TransactionDirection): String = value.name

    @TypeConverter
    fun toTransactionDirection(value: String): TransactionDirection =
        TransactionDirection.valueOf(value)

    @TypeConverter
    fun fromExpenseCategory(value: ExpenseCategory): String = value.name

    @TypeConverter
    fun toExpenseCategory(value: String): ExpenseCategory = ExpenseCategory.valueOf(value)

    @TypeConverter
    fun fromCategorySource(value: CategorySource): String = value.name

    @TypeConverter
    fun toCategorySource(value: String): CategorySource = CategorySource.valueOf(value)

    @TypeConverter
    fun fromBudgetAlertLevel(value: BudgetAlertLevel): String = value.name

    @TypeConverter
    fun toBudgetAlertLevel(value: String): BudgetAlertLevel = BudgetAlertLevel.valueOf(value)
}
