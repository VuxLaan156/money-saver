package com.example.myapplication.expense.data.local.entity

import androidx.room.Entity
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType

@Entity(
    tableName = "monthly_budgets",
    primaryKeys = ["ledger", "yearMonth", "category"],
)
data class MonthlyBudgetEntity(
    val ledger: LedgerType,
    val yearMonth: String,
    val category: ExpenseCategory,
    val limitVnd: Long,
    val alertLevel: BudgetAlertLevel,
)
