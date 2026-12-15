package com.example.myapplication.expense.data.repository

import com.example.myapplication.expense.data.service.BankNotificationParser
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves initial local category prior to atomic Room insertion.
 * Extended in Part 3 (US2) with personal merchant rules + Vietnamese keyword dictionary.
 */
interface LocalCategoryResolver {
    suspend fun resolve(
        envelope: NotificationEnvelope,
        parsed: ParsedNotification,
    ): Pair<ExpenseCategory, CategorySource>
}

@Singleton
class DefaultLocalCategoryResolver @Inject constructor() : LocalCategoryResolver {
    override suspend fun resolve(
        envelope: NotificationEnvelope,
        parsed: ParsedNotification,
    ): Pair<ExpenseCategory, CategorySource> {
        return if (parsed.direction == TransactionDirection.INCOME) {
            ExpenseCategory.INCOME to CategorySource.INCOME
        } else {
            ExpenseCategory.UNCATEGORIZED to CategorySource.UNCLASSIFIED
        }
    }
}

/**
 * Post-commit hook invoked only after a new transaction is durably persisted to Room.
 * Extended in Part 3 (AI classification queue) and Part 5 (budget alert evaluation).
 */
interface PostIngestionHook {
    fun onTransactionIngested(transaction: Transaction)
}

@Singleton
class NoOpPostIngestionHook @Inject constructor() : PostIngestionHook {
    override fun onTransactionIngested(transaction: Transaction) = Unit
}

@Singleton
class NotificationIngestionPipeline @Inject constructor(
    private val parser: BankNotificationParser,
    private val localCategoryResolver: LocalCategoryResolver,
    private val repository: ExpenseRepository,
    private val postIngestionHook: PostIngestionHook,
) {
    suspend fun process(envelope: NotificationEnvelope): IngestionResult {
        val parsed = parser.parse(envelope) ?: return IngestionResult.Ignored
        val (category, categorySource) = localCategoryResolver.resolve(envelope, parsed)
        val result = repository.ingestParsedNotification(
            ledger = envelope.ledger,
            origin = envelope.origin,
            parsed = parsed,
            category = category,
            categorySource = categorySource,
            processedAt = envelope.postedAtEpochMs,
        )
        if (result is IngestionResult.Inserted) {
            postIngestionHook.onTransactionIngested(result.transaction)
        }
        return result
    }
}
