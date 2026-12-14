package com.example.myapplication.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.myapplication.expense.data.local.entity.TransactionEntity
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT * FROM transactions
        WHERE ledger = :ledger
        ORDER BY occurredAt DESC, id DESC
        """
    )
    fun observeAllByLedger(ledger: LedgerType): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE ledger = :ledger
          AND occurredAt >= :startInclusiveUtcMs
          AND occurredAt < :endExclusiveUtcMs
        ORDER BY occurredAt DESC, id DESC
        """
    )
    fun observeInRange(
        ledger: LedgerType,
        startInclusiveUtcMs: Long,
        endExclusiveUtcMs: Long,
    ): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TransactionEntity)

    @Update
    suspend fun update(entity: TransactionEntity): Int

    @Query(
        """
        UPDATE transactions
        SET category = :newCategory,
            categorySource = :categorySource
        WHERE id = :transactionId
          AND ledger = :ledger
          AND category = :expectedCurrentCategory
          AND editVersion = :expectedEditVersion
        """
    )
    suspend fun applyAiCategoryIfUnchanged(
        transactionId: String,
        ledger: LedgerType,
        newCategory: ExpenseCategory,
        categorySource: CategorySource = CategorySource.AI,
        expectedCurrentCategory: ExpenseCategory = ExpenseCategory.UNCATEGORIZED,
        expectedEditVersion: Int,
    ): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM transactions WHERE ledger = :ledger")
    suspend fun deleteAllByLedger(ledger: LedgerType): Int

    @Query(
        """
        SELECT amountVnd FROM transactions
        WHERE ledger = :ledger
          AND direction = 'EXPENSE'
          AND category = :category
          AND occurredAt >= :startInclusiveUtcMs
          AND occurredAt < :endExclusiveUtcMs
        """
    )
    suspend fun listExpenseAmountsForCategoryInRange(
        ledger: LedgerType,
        category: ExpenseCategory,
        startInclusiveUtcMs: Long,
        endExclusiveUtcMs: Long,
    ): List<Long>
}
