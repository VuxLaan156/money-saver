package com.example.myapplication.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import kotlinx.coroutines.flow.Flow

@Dao
interface MonthlyBudgetDao {
    @Query(
        """
        SELECT * FROM monthly_budgets
        WHERE ledger = :ledger AND yearMonth = :yearMonth
        ORDER BY category ASC
        """
    )
    fun observeByLedgerAndMonth(
        ledger: LedgerType,
        yearMonth: String,
    ): Flow<List<MonthlyBudgetEntity>>

    @Query(
        """
        SELECT * FROM monthly_budgets
        WHERE ledger = :ledger AND yearMonth = :yearMonth AND category = :category
        LIMIT 1
        """
    )
    suspend fun find(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
    ): MonthlyBudgetEntity?

    @Upsert
    suspend fun upsert(entity: MonthlyBudgetEntity)

    @Query(
        """
        UPDATE monthly_budgets
        SET alertLevel = :alertLevel
        WHERE ledger = :ledger AND yearMonth = :yearMonth AND category = :category
        """
    )
    suspend fun updateAlertLevel(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
        alertLevel: BudgetAlertLevel,
    ): Int

    @Query(
        """
        DELETE FROM monthly_budgets
        WHERE ledger = :ledger AND yearMonth = :yearMonth AND category = :category
        """
    )
    suspend fun delete(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
    ): Int

    @Query("DELETE FROM monthly_budgets WHERE ledger = :ledger")
    suspend fun deleteAllByLedger(ledger: LedgerType): Int
}
