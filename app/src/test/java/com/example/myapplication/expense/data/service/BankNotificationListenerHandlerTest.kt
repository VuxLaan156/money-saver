package com.example.myapplication.expense.data.service

import android.content.Intent
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.LocalCategoryResolver
import com.example.myapplication.expense.data.repository.NoOpPostIngestionHook
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionOrigin
import com.example.myapplication.expense.domain.usecase.ClassifyExpenseLocallyUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationListenerHandlerTest {

    private class FakePermissionChecker(var enabled: Boolean) : NotificationPermissionChecker {
        override fun isNotificationListenerEnabled(): Boolean = enabled
        override fun createNotificationListenerSettingsIntent(): Intent = Intent()
    }

    private class FakeRepo : ExpenseRepository {
        private val txs = MutableStateFlow<List<Transaction>>(emptyList())
        private val processed = mutableSetOf<Triple<LedgerType, String, String>>()

        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> =
            txs.map { list -> list.filter { it.ledger == ledger } }

        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = txs.map { list ->
            list.filter { it.ledger == ledger && it.occurredAt in startInclusiveUtcMs until endExclusiveUtcMs }
        }

        override suspend fun getTransactionById(id: String): Transaction? = txs.value.firstOrNull { it.id == id }
        override suspend fun findMerchantMapping(ledger: LedgerType, merchantKey: String): MerchantMapping? = null
        override suspend fun ingestParsedNotification(
            ledger: LedgerType,
            origin: TransactionOrigin,
            parsed: ParsedNotification,
            category: ExpenseCategory,
            categorySource: CategorySource,
            processedAt: Long,
        ): IngestionResult {
            if (!processed.add(Triple(ledger, parsed.sourceId, parsed.eventFingerprint))) {
                return IngestionResult.Duplicate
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
            txs.value = txs.value + tx
            return IngestionResult.Inserted(tx)
        }

        override suspend fun insertManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun updateManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean = false
        override suspend fun deleteTransaction(id: String): Boolean = false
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
        override suspend fun resetDemoLedger() = Unit
    }

    @Test
    fun deniesPayloadReadWhenPermissionDisabledOrSourceUnverified() = runTest {
        val repo = FakeRepo()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        val permission = FakePermissionChecker(enabled = false)
        // Production default: SupportedSources.findVerifiedByPackage.
        val handler = BankNotificationListenerHandler(permission, pipeline)

        var payloadReads = 0
        for (source in listOf(SupportedSources.VIETCOMBANK, SupportedSources.VIETINBANK)) {
            val deniedResult = handler.handleNotification(
                packageName = source.packageName,
                notificationKey = "0|${source.packageName}|1",
                postedAtEpochMs = 1_765_684_800_000L,
                readPayload = {
                    payloadReads++
                    source.displayName to "SD TK 12345678 -45,000 VND. Highlands Coffee"
                },
            )
            assertEquals(IngestionResult.Ignored, deniedResult)
        }
        assertEquals(0, payloadReads)

        // Even with permission enabled, unknown/unlisted apps must NOT have payload read.
        permission.enabled = true
        for (pkg in listOf("vn.com.vng.zalopay", "com.example.unknown")) {
            val res = handler.handleNotification(
                packageName = pkg,
                notificationKey = "0|$pkg|2",
                postedAtEpochMs = 1_765_684_800_000L,
                readPayload = {
                    payloadReads++
                    "App" to "Thanh toán 45.000đ"
                },
            )
            assertEquals(IngestionResult.Ignored, res)
        }
        assertEquals(0, payloadReads)
        assertEquals(0, repo.observeTransactions(LedgerType.LIVE).first().size)
    }

    @Test
    fun productionDefaultIngestsVerifiedVietinBankAndDeduplicatesReplay() = runTest {
        val repo = FakeRepo()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        val permission = FakePermissionChecker(enabled = true)
        val handler = BankNotificationListenerHandler(permission, pipeline)

        val first = handler.handleNotification(
            packageName = SupportedSources.VIETINBANK.packageName,
            notificationKey = "0|com.vietinbank.ipay|101",
            postedAtEpochMs = 1_765_686_600_000L,
            readPayload = {
                "VietinBank iPay" to "Thời gian: 14/12/2026 11:30:00|Tài khoản: 108870123456|Giao dịch: -45,000 VND|Số dư cuối: 2,500,000 VND|Nội dung: Highlands Coffee Nguyen Trai"
            },
        )
        assertTrue(first is IngestionResult.Inserted)
        val insertedTx = (first as IngestionResult.Inserted).transaction
        assertEquals(SupportedSources.VIETINBANK.sourceId, insertedTx.sourceId)
        assertEquals(LedgerType.LIVE, insertedTx.ledger)

        val replay = handler.handleNotification(
            packageName = SupportedSources.VIETINBANK.packageName,
            notificationKey = "0|com.vietinbank.ipay|101",
            postedAtEpochMs = 1_765_686_600_000L,
            readPayload = {
                "VietinBank iPay" to "Thời gian: 14/12/2026 11:30:00|Tài khoản: 108870123456|Giao dịch: -45,000 VND|Số dư cuối: 2,500,000 VND|Nội dung: Highlands Coffee Nguyen Trai"
            },
        )
        assertEquals(IngestionResult.Duplicate, replay)
        assertEquals(1, repo.observeTransactions(LedgerType.LIVE).first().size)
    }

    @Test
    fun realMultilineVietinBankExpenseAutoClassifiesFoodByKeywordRule() = runTest {
        val repo = FakeRepo()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        val permission = FakePermissionChecker(enabled = true)
        val handler = BankNotificationListenerHandler(permission, pipeline)

        val result = handler.handleNotification(
            packageName = SupportedSources.VIETINBANK.packageName,
            notificationKey = "0|com.vietinbank.ipay|102",
            postedAtEpochMs = 1_765_902_000_000L,
            readPayload = {
                "Biến động số dư" to (
                    "Thời gian: 16/12/2026 23:20\n" +
                        "Tài khoản: 107800000001\n" +
                        "Giao dịch: -64,000 VND\n" +
                        "Số dư hiện tại: 104 VND\n" +
                        "Nội dung: 106C61216ZAD7X8U 6350ICBVC2EZ9W1U\n" +
                        "NGUYEN VAN B Chuyen tien an pho; tai iPay"
                    )
            },
        )
        assertTrue(result is IngestionResult.Inserted)
        val tx = (result as IngestionResult.Inserted).transaction
        assertEquals(SupportedSources.VIETINBANK.sourceId, tx.sourceId)
        assertEquals(64_000L, tx.amountVnd)
        assertEquals(ExpenseCategory.FOOD_DINING, tx.category)
        assertEquals(CategorySource.KEYWORD, tx.categorySource)
        assertEquals("NGUYEN VAN B Chuyen tien an pho", tx.description)
    }

    @Test
    fun realVietinBankPushWithSdcBalanceIngestsAndAutoClassifies() = runTest {
        val repo = FakeRepo()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        val permission = FakePermissionChecker(enabled = true)
        val handler = BankNotificationListenerHandler(permission, pipeline)

        val result = handler.handleNotification(
            packageName = SupportedSources.VIETINBANK.packageName,
            notificationKey = "0|com.vietinbank.ipay|103",
            postedAtEpochMs = 1_765_905_060_000L,
            readPayload = {
                "Tin biến động số dư" to (
                    "VietinBank:17/12/2026 00:11\n" +
                        "TK:107800000001\n" +
                        "GD:-12,000 VND\n" +
                        "SDC:37,104 VND\n" +
                        "ND:106C61217RYY7M2C\n" +
                        "6351ICBVC2EZH4UI NGUYEN VAN B\n" +
                        "Chuyen tien an pho;\n" +
                        "tai iPay"
                    )
            },
        )
        assertTrue(result is IngestionResult.Inserted)
        val tx = (result as IngestionResult.Inserted).transaction
        assertEquals(SupportedSources.VIETINBANK.sourceId, tx.sourceId)
        assertEquals(12_000L, tx.amountVnd)
        assertEquals(ExpenseCategory.FOOD_DINING, tx.category)
        assertEquals(CategorySource.KEYWORD, tx.categorySource)
        assertEquals("NGUYEN VAN B Chuyen tien an pho", tx.description)
    }

    @Test
    fun scenarioA2GrantAndRevokeControlsVerifiedSourceIngestion() = runTest {
        val repo = FakeRepo()
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        val permission = FakePermissionChecker(enabled = false)
        val testAllowlist = mapOf(SupportedSources.VIETCOMBANK.packageName to SupportedSources.VIETCOMBANK)
        val handler = BankNotificationListenerHandler(
            permissionChecker = permission,
            ingestionPipeline = pipeline,
            verifiedSourceLookup = { pkg -> testAllowlist[pkg] },
        )

        var payloadReads = 0
        // 1. Permission disabled -> ignored without reading payload
        assertEquals(
            IngestionResult.Ignored,
            handler.handleNotification(
                packageName = SupportedSources.VIETCOMBANK.packageName,
                notificationKey = "0|com.VCB|10",
                postedAtEpochMs = 1_765_684_800_000L,
                readPayload = {
                    payloadReads++
                    "VCB Digibank" to "SD TK 9999000011 -45,000 VND. Ref VCB.10. Highlands Coffee"
                },
            ),
        )
        assertEquals(0, payloadReads)

        // 2. Grant permission -> verified source ingests once, replay deduplicates
        permission.enabled = true
        val first = handler.handleNotification(
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|11",
            postedAtEpochMs = 1_765_684_860_000L,
            readPayload = {
                payloadReads++
                "VCB Digibank" to "SD TK 9999000011 -45,000 VND. Ref VCB.11. Highlands Coffee"
            },
        )
        assertTrue(first is IngestionResult.Inserted)
        assertEquals(1, payloadReads)

        val replay = handler.handleNotification(
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|11",
            postedAtEpochMs = 1_765_684_860_000L,
            readPayload = {
                payloadReads++
                "VCB Digibank" to "SD TK 9999000011 -45,000 VND. Ref VCB.11. Highlands Coffee"
            },
        )
        assertEquals(IngestionResult.Duplicate, replay)

        // 3. Revoke permission -> new notification is ignored without reading payload
        permission.enabled = false
        val afterRevoke = handler.handleNotification(
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|12",
            postedAtEpochMs = 1_765_684_920_000L,
            readPayload = {
                payloadReads++
                "VCB Digibank" to "SD TK 9999000011 -55,000 VND. Ref VCB.12. Cơm tấm"
            },
        )
        assertEquals(IngestionResult.Ignored, afterRevoke)
        assertEquals(2, payloadReads)
        assertEquals(1, repo.observeTransactions(LedgerType.LIVE).first().size)
    }
}
