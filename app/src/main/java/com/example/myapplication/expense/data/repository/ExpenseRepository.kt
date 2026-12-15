package com.example.myapplication.expense.data.repository

import androidx.room.withTransaction
import com.example.myapplication.expense.data.local.ExpenseDatabase
import com.example.myapplication.expense.data.local.dao.MerchantMappingDao
import com.example.myapplication.expense.data.local.dao.ProcessedNotificationEventDao
import com.example.myapplication.expense.data.local.dao.TransactionDao
import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.data.local.entity.ProcessedNotificationEventEntity
import com.example.myapplication.expense.data.local.toDomain
import com.example.myapplication.expense.data.local.toEntity
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

sealed interface IngestionResult {
    data class Inserted(val transaction: Transaction) : IngestionResult
    data object Duplicate : IngestionResult
    data object Ignored : IngestionResult
}

interface ExpenseRepository {
    fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>>
    fun observeTransactionsInRange(
        ledger: LedgerType,
        startInclusiveUtcMs: Long,
        endExclusiveUtcMs: Long,
    ): Flow<List<Transaction>>

    suspend fun getTransactionById(id: String): Transaction?
    suspend fun findMerchantMapping(ledger: LedgerType, merchantKey: String): MerchantMapping?
    suspend fun ingestParsedNotification(
        ledger: LedgerType,
        origin: TransactionOrigin,
        parsed: ParsedNotification,
        category: ExpenseCategory,
        categorySource: CategorySource,
        processedAt: Long = System.currentTimeMillis(),
    ): IngestionResult

    suspend fun insertManualTransaction(transaction: Transaction): Transaction
    suspend fun updateManualTransaction(transaction: Transaction): Transaction
    suspend fun applyAiClassificationIfUnchanged(
        transactionId: String,
        ledger: LedgerType,
        category: ExpenseCategory,
        expectedEditVersion: Int,
    ): Boolean

    suspend fun deleteTransaction(id: String): Boolean
    suspend fun resetDemoLedger()
}

@Singleton
open class LocalExpenseRepository @Inject constructor(
    protected val database: ExpenseDatabase,
    protected val transactionDao: TransactionDao,
    protected val processedEventDao: ProcessedNotificationEventDao,
    protected val merchantMappingDao: MerchantMappingDao,
) : ExpenseRepository {

    override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> =
        transactionDao.observeAllByLedger(ledger).map { list -> list.map { it.toDomain() } }

    override fun observeTransactionsInRange(
        ledger: LedgerType,
        startInclusiveUtcMs: Long,
        endExclusiveUtcMs: Long,
    ): Flow<List<Transaction>> = transactionDao.observeInRange(
        ledger = ledger,
        startInclusiveUtcMs = startInclusiveUtcMs,
        endExclusiveUtcMs = endExclusiveUtcMs,
    ).map { list -> list.map { it.toDomain() } }

    override suspend fun getTransactionById(id: String): Transaction? =
        transactionDao.findById(id)?.toDomain()

    override suspend fun findMerchantMapping(
        ledger: LedgerType,
        merchantKey: String,
    ): MerchantMapping? = merchantMappingDao.find(ledger, merchantKey)?.toDomain()

    override suspend fun ingestParsedNotification(
        ledger: LedgerType,
        origin: TransactionOrigin,
        parsed: ParsedNotification,
        category: ExpenseCategory,
        categorySource: CategorySource,
        processedAt: Long,
    ): IngestionResult {
        val candidate = normalizeDirectionAndCategory(
            Transaction(
                ledger = ledger,
                origin = origin,
                sourceId = parsed.sourceId,
                eventFingerprint = parsed.eventFingerprint,
                direction = parsed.direction,
                amountVnd = parsed.amountVnd,
                occurredAt = parsed.occurredAt,
                description = parsed.sanitizedDescription,
                merchantKey = parsed.merchantKey,
                category = category,
                categorySource = categorySource,
            )
        )
        val inserted = recordNotificationAtomically(
            transaction = candidate,
            sourceId = parsed.sourceId,
            eventFingerprint = parsed.eventFingerprint,
            processedAt = processedAt,
        )
        return if (inserted) IngestionResult.Inserted(candidate) else IngestionResult.Duplicate
    }

    override suspend fun insertManualTransaction(transaction: Transaction): Transaction {
        val normalized = normalizeDirectionAndCategory(transaction)
        transactionDao.insert(normalized.toEntity())
        return normalized
    }

    override suspend fun updateManualTransaction(transaction: Transaction): Transaction {
        return database.withTransaction {
            val existing = transactionDao.findById(transaction.id)
                ?: throw IllegalArgumentException("Transaction not found: ${transaction.id}")
            val normalized = normalizeDirectionAndCategory(transaction).copy(
                editVersion = existing.editVersion + 1,
                categorySource = if (transaction.direction == TransactionDirection.INCOME) {
                    CategorySource.INCOME
                } else {
                    CategorySource.MANUAL
                },
            )
            transactionDao.update(normalized.toEntity())
            val key = normalized.merchantKey
            if (normalized.direction == TransactionDirection.EXPENSE &&
                existing.category != normalized.category &&
                !key.isNullOrBlank() &&
                normalized.category.isDefinedExpense
            ) {
                merchantMappingDao.upsert(
                    MerchantMappingEntity(
                        ledger = normalized.ledger,
                        merchantKey = key,
                        category = normalized.category,
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            }
            normalized
        }
    }

    override suspend fun deleteTransaction(id: String): Boolean {
        // Keep processed_notification_events entry intact so replayed notifications
        // do not recreate a user-deleted transaction (data-model.md).
        return transactionDao.deleteById(id) > 0
    }

    override suspend fun applyAiClassificationIfUnchanged(
        transactionId: String,
        ledger: LedgerType,
        category: ExpenseCategory,
        expectedEditVersion: Int,
    ): Boolean {
        if (ledger != LedgerType.LIVE || !category.isDefinedExpense) return false
        return transactionDao.applyAiCategoryIfUnchanged(
            transactionId = transactionId,
            ledger = ledger,
            newCategory = category,
            categorySource = CategorySource.AI,
            expectedCurrentCategory = ExpenseCategory.UNCATEGORIZED,
            expectedEditVersion = expectedEditVersion,
        ) > 0
    }

    override suspend fun resetDemoLedger() {
        database.withTransaction {
            transactionDao.deleteAllByLedger(LedgerType.DEMO)
            processedEventDao.deleteAllByLedger(LedgerType.DEMO)
            merchantMappingDao.deleteAllByLedger(LedgerType.DEMO)
        }
    }

    protected fun normalizeDirectionAndCategory(transaction: Transaction): Transaction {
        return when (transaction.direction) {
            TransactionDirection.INCOME -> transaction.copy(
                category = ExpenseCategory.INCOME,
                categorySource = CategorySource.INCOME,
            )
            TransactionDirection.EXPENSE -> {
                val safeCategory = if (transaction.category == ExpenseCategory.INCOME) {
                    ExpenseCategory.UNCATEGORIZED
                } else {
                    transaction.category
                }
                transaction.copy(category = safeCategory)
            }
        }
    }

    protected suspend fun recordNotificationAtomically(
        transaction: Transaction,
        sourceId: String,
        eventFingerprint: String,
        processedAt: Long,
    ): Boolean {
        return database.withTransaction {
            val insertedRow = processedEventDao.insertIgnore(
                ProcessedNotificationEventEntity(
                    ledger = transaction.ledger,
                    sourceId = sourceId,
                    eventFingerprint = eventFingerprint,
                    processedAt = processedAt,
                )
            )
            if (insertedRow == -1L) {
                false
            } else {
                transactionDao.insert(transaction.toEntity())
                true
            }
        }
    }
}
