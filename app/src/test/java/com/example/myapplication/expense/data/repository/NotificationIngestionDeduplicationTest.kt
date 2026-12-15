package com.example.myapplication.expense.data.repository

import com.example.myapplication.expense.data.service.DefaultBankNotificationParser
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionOrigin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationIngestionDeduplicationTest {

    private class InMemoryExpenseRepository : ExpenseRepository {
        private val mutex = Mutex()
        private val transactions = MutableStateFlow<List<Transaction>>(emptyList())
        private val processedKeys = mutableSetOf<Triple<LedgerType, String, String>>()
        private val mappings = mutableMapOf<Pair<LedgerType, String>, MerchantMapping>()

        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> =
            transactions.map { list -> list.filter { it.ledger == ledger } }

        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = transactions.map { list ->
            list.filter {
                it.ledger == ledger &&
                    it.occurredAt >= startInclusiveUtcMs &&
                    it.occurredAt < endExclusiveUtcMs
            }
        }

        override suspend fun getTransactionById(id: String): Transaction? =
            transactions.value.firstOrNull { it.id == id }

        override suspend fun findMerchantMapping(
            ledger: LedgerType,
            merchantKey: String,
        ): MerchantMapping? = mappings[ledger to merchantKey]

        override suspend fun ingestParsedNotification(
            ledger: LedgerType,
            origin: TransactionOrigin,
            parsed: ParsedNotification,
            category: ExpenseCategory,
            categorySource: CategorySource,
            processedAt: Long,
        ): IngestionResult = mutex.withLock {
            val key = Triple(ledger, parsed.sourceId, parsed.eventFingerprint)
            if (!processedKeys.add(key)) {
                return@withLock IngestionResult.Duplicate
            }
            val tx = Transaction(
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
            transactions.value = transactions.value + tx
            IngestionResult.Inserted(tx)
        }

        override suspend fun insertManualTransaction(transaction: Transaction): Transaction = mutex.withLock {
            transactions.value = transactions.value + transaction
            transaction
        }

        override suspend fun updateManualTransaction(transaction: Transaction): Transaction = mutex.withLock {
            val updated = transaction.copy(editVersion = transaction.editVersion + 1)
            transactions.value = transactions.value.map { if (it.id == updated.id) updated else it }
            updated
        }

        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean = false

        override suspend fun deleteTransaction(id: String): Boolean = mutex.withLock {
            // Keep processedKeys intact so replays after delete do NOT re-insert (FR-003).
            val before = transactions.value.size
            transactions.value = transactions.value.filterNot { it.id == id }
            transactions.value.size < before
        }

        override suspend fun resetDemoLedger(): Unit = mutex.withLock {
            transactions.value = transactions.value.filterNot { it.ledger == LedgerType.DEMO }
            processedKeys.removeAll { it.first == LedgerType.DEMO }
            mappings.keys.removeAll { it.first == LedgerType.DEMO }
        }

        override fun observeMonthlyBudgets(ledger: LedgerType, yearMonth: String): Flow<List<MonthlyBudget>> =
            kotlinx.coroutines.flow.emptyFlow()

        override suspend fun upsertMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
            limitVnd: Long,
        ): MonthlyBudget = MonthlyBudget(ledger, yearMonth, category, limitVnd)

        override suspend fun removeMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
        ): Boolean = false

        fun count(ledger: LedgerType): Int = transactions.value.count { it.ledger == ledger }
    }

    @Test
    fun concurrentAndPostDeleteReplayCreateOnlyOneRecordWhileDistinctEventsCreateTwo() = runTest {
        val repo = InMemoryExpenseRepository()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = DefaultLocalCategoryResolver(),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )

        val firstEvent = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = "com.VCB",
            notificationKey = "0|com.VCB|1001|null|10001",
            postedAtEpochMs = 1_765_684_800_000L,
            title = "VCB Digibank",
            text = "SD TK 1029384756 -45,000 VND luc 14-12-2026 11:00:00. SD 2,500,000 VND. Ref VCB.1. Highlands Coffee",
        )

        // Concurrent replays of the exact same notification
        val results = (1..5).map { async { pipeline.process(firstEvent) } }.awaitAll()
        assertEquals(1, results.count { it is IngestionResult.Inserted })
        assertEquals(4, results.count { it is IngestionResult.Duplicate })
        assertEquals(1, repo.count(LedgerType.LIVE))

        // Delete the transaction, then replay again: must NOT be recreated
        val insertedId = (results.first { it is IngestionResult.Inserted } as IngestionResult.Inserted).transaction.id
        assertTrue(repo.deleteTransaction(insertedId))
        assertEquals(0, repo.count(LedgerType.LIVE))
        assertEquals(IngestionResult.Duplicate, pipeline.process(firstEvent))
        assertEquals(0, repo.count(LedgerType.LIVE))

        // Two distinct events with identical amount & description must produce 2 records
        val secondEvent = firstEvent.copy(
            notificationKey = "0|com.VCB|1002|null|10001",
            postedAtEpochMs = 1_765_684_900_000L,
        )
        val thirdEvent = firstEvent.copy(
            notificationKey = "0|com.VCB|1003|null|10001",
            postedAtEpochMs = 1_765_685_000_000L,
        )
        assertTrue(pipeline.process(secondEvent) is IngestionResult.Inserted)
        assertTrue(pipeline.process(thirdEvent) is IngestionResult.Inserted)
        assertEquals(2, repo.count(LedgerType.LIVE))
    }
}
