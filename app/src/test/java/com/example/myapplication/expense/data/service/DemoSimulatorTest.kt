package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.remote.AiClassificationCoordinator
import com.example.myapplication.expense.data.remote.ClassifyApiService
import com.example.myapplication.expense.data.remote.ClassifyRequestDto
import com.example.myapplication.expense.data.remote.ClassifyResponseDto
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.AiSettings
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import com.example.myapplication.expense.domain.usecase.ClassifyExpenseLocallyUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSimulatorTest {

    private class FakeSettings : ExpenseSettingsStore {
        private val ai = MutableStateFlow(AiSettings(enabled = true, sessionVersion = 1L))
        private val ledger = MutableStateFlow(LedgerType.LIVE)
        override val aiSettings: Flow<AiSettings> = ai.asStateFlow()
        override val activeLedger: Flow<LedgerType> = ledger.asStateFlow()
        override fun currentAiSettings(): AiSettings = ai.value
        override fun setAiEnabled(enabled: Boolean): AiSettings {
            val next = AiSettings(enabled, ai.value.sessionVersion + 1L)
            ai.value = next
            return next
        }
        override fun currentLedger(): LedgerType = ledger.value
        override fun setActiveLedger(ledger: LedgerType) {
            this.ledger.value = ledger
        }
    }

    private class FakeLedgerRepo : ExpenseRepository {
        private val items = MutableStateFlow<List<Transaction>>(emptyList())
        private val processed = mutableSetOf<Triple<LedgerType, String, String>>()
        private val mappings = mutableMapOf<Pair<LedgerType, String>, MerchantMapping>()

        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> =
            items.map { list -> list.filter { it.ledger == ledger } }

        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = items.map { list ->
            list.filter { it.ledger == ledger && it.occurredAt in startInclusiveUtcMs until endExclusiveUtcMs }
        }

        override suspend fun getTransactionById(id: String): Transaction? = items.value.firstOrNull { it.id == id }
        override suspend fun findMerchantMapping(ledger: LedgerType, merchantKey: String): MerchantMapping? =
            mappings[ledger to merchantKey]
        override suspend fun ingestParsedNotification(
            ledger: LedgerType,
            origin: TransactionOrigin,
            parsed: ParsedNotification,
            category: ExpenseCategory,
            categorySource: CategorySource,
            processedAt: Long,
        ): IngestionResult {
            val key = Triple(ledger, parsed.sourceId, parsed.eventFingerprint)
            if (!processed.add(key)) return IngestionResult.Duplicate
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
            items.value = items.value + tx
            return IngestionResult.Inserted(tx)
        }

        override suspend fun insertManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun updateManualTransaction(transaction: Transaction): Transaction {
            val existing = items.value.firstOrNull { it.id == transaction.id } ?: return transaction
            val updated = transaction.copy(
                editVersion = existing.editVersion + 1,
                categorySource = CategorySource.MANUAL,
            )
            items.value = items.value.map { if (it.id == updated.id) updated else it }
            val key = updated.merchantKey
            if (!key.isNullOrBlank() && updated.category.isDefinedExpense) {
                mappings[updated.ledger to key] = MerchantMapping(
                    ledger = updated.ledger,
                    merchantKey = key,
                    category = updated.category,
                    updatedAt = System.currentTimeMillis(),
                )
            }
            return updated
        }
        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean = false
        override suspend fun deleteTransaction(id: String): Boolean = false
        override suspend fun resetDemoLedger() {
            items.value = items.value.filterNot { it.ledger == LedgerType.DEMO }
            processed.removeAll { it.first == LedgerType.DEMO }
        }

        override fun observeMonthlyBudgets(ledger: LedgerType, yearMonth: String): Flow<List<MonthlyBudget>> =
            budgets.map { list -> list.filter { it.ledger == ledger && it.yearMonth == yearMonth } }

        private val budgets = MutableStateFlow<List<MonthlyBudget>>(emptyList())

        override suspend fun upsertMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
            limitVnd: Long,
        ): MonthlyBudget {
            val item = MonthlyBudget(ledger, yearMonth, category, limitVnd)
            budgets.value = budgets.value.filterNot {
                it.ledger == ledger && it.yearMonth == yearMonth && it.category == category
            } + item
            return item
        }

        override suspend fun removeMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
        ): Boolean = false

        fun currentDemoBudgets(): List<MonthlyBudget> = budgets.value.filter { it.ledger == LedgerType.DEMO }
    }

    @Test
    fun scenarioA6DemoSamplesStayIsolatedFromLiveAndTriggerZeroAiCalls() = runTest {
        val settings = FakeSettings()
        val repo = FakeLedgerRepo()
        var aiCalls = 0
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                aiCalls++
                return ClassifyResponseDto("OTHER")
            }
        }
        val aiCoordinator = AiClassificationCoordinator(settings, repo, api)
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = aiCoordinator,
        )
        val simulator = DemoNotificationSimulator(pipeline, repo, settings)

        val expResult = simulator.emitSample(DemoSampleKind.EXPENSE, 1_765_684_800_000L)
        val incResult = simulator.emitSample(DemoSampleKind.INCOME, 1_765_684_900_000L)
        val invResult = simulator.emitSample(DemoSampleKind.INVALID, 1_765_685_000_000L)

        assertTrue(expResult is IngestionResult.Inserted)
        assertTrue(incResult is IngestionResult.Inserted)
        assertEquals(IngestionResult.Ignored, invResult)

        assertEquals(2, repo.observeTransactions(LedgerType.DEMO).first().size)
        assertEquals(0, repo.observeTransactions(LedgerType.LIVE).first().size)
        assertEquals(0, aiCalls)

        simulator.exitDemoMode()
        assertEquals(LedgerType.LIVE, settings.currentLedger())

        simulator.resetDemoData()
        assertEquals(0, repo.observeTransactions(LedgerType.DEMO).first().size)
    }

    @Test
    fun generateMonthlySampleDatasetCoversStudentMerchantsAndBudgetsWithZeroAiCalls() = runTest {
        val settings = FakeSettings()
        val repo = FakeLedgerRepo()
        var aiCalls = 0
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                aiCalls++
                return ClassifyResponseDto("OTHER")
            }
        }
        val aiCoordinator = AiClassificationCoordinator(settings, repo, api)
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = aiCoordinator,
        )
        val simulator = DemoNotificationSimulator(pipeline, repo, settings)

        val result = simulator.generateMonthlySampleDataset(nowEpochMs = 1_765_784_800_000L)
        assertTrue(result.insertedCount >= 18)
        assertEquals(5, result.budgetCount)

        val demoTxs = repo.observeTransactions(LedgerType.DEMO).first()
        assertEquals(result.insertedCount, demoTxs.size)
        assertEquals(0, repo.observeTransactions(LedgerType.LIVE).first().size)
        assertEquals(0, aiCalls)

        val descriptions = demoTxs.joinToString(" | ") { it.description.lowercase() }
        assertTrue(descriptions.contains("highlands"))
        assertTrue(descriptions.contains("grab"))
        assertTrue(descriptions.contains("shopee"))
        assertTrue(descriptions.contains("winmart"))
        assertTrue(descriptions.contains("học phí"))
        assertTrue(descriptions.contains("tiền điện"))
        assertTrue(descriptions.contains("tiền trọ"))
        assertTrue(descriptions.contains("gia đình gửi tiền"))
        assertTrue(descriptions.contains("lương làm thêm"))

        val categories = demoTxs.map { it.category }.toSet()
        assertTrue(ExpenseCategory.FOOD_DINING in categories)
        assertTrue(ExpenseCategory.TRANSPORTATION in categories)
        assertTrue(ExpenseCategory.SHOPPING in categories)
        assertTrue(ExpenseCategory.STUDY in categories)
        assertTrue(ExpenseCategory.UTILITIES in categories)
        assertTrue(ExpenseCategory.UNCATEGORIZED in categories)
        assertTrue(ExpenseCategory.INCOME in categories)

        val incomeSum = demoTxs.filter { it.direction == TransactionDirection.INCOME }.sumOf { it.amountVnd }
        val expenseSum = demoTxs.filter { it.direction == TransactionDirection.EXPENSE }.sumOf { it.amountVnd }
        assertEquals(7_500_000L, incomeSum)
        assertEquals(6_800_000L, expenseSum)
        assertEquals(5, repo.currentDemoBudgets().size)
    }

    @Test
    fun videoDemoFlowLearnsUnknownShopAfterUserCategorySelection() = runTest {
        val settings = FakeSettings()
        val repo = FakeLedgerRepo()
        var aiCalls = 0
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                aiCalls++
                return ClassifyResponseDto("OTHER")
            }
        }
        val aiCoordinator = AiClassificationCoordinator(settings, repo, api)
        val pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repo),
            repository = repo,
            postIngestionHook = aiCoordinator,
        )
        val simulator = DemoNotificationSimulator(pipeline, repo, settings)

        // Step 1: Known food merchant (-30.000đ) -> auto categorized as FOOD_DINING
        val catResult = simulator.simulateCategorizedTransferVideoStep(
            nowEpochMs = 1_765_784_800_000L,
            bankPreviewDelayMs = 0L,
        )
        assertTrue(catResult is IngestionResult.Inserted)
        assertEquals(ExpenseCategory.FOOD_DINING, (catResult as IngestionResult.Inserted).transaction.category)

        // Step 2: Unknown local shop ("Tiệm cô Lan") -> UNCATEGORIZED + safe merchantKey
        val firstLocal = simulator.simulateLocalShopTransferVideoStep(
            nowEpochMs = 1_765_784_900_000L,
            bankPreviewDelayMs = 0L,
        )
        assertTrue(firstLocal is IngestionResult.Inserted)
        val localTx = (firstLocal as IngestionResult.Inserted).transaction
        assertEquals(ExpenseCategory.UNCATEGORIZED, localTx.category)
        assertEquals("shop_tiem_co_lan", localTx.merchantKey)

        // User chooses FOOD_DINING (simulating notification quick-action or editor)
        repo.updateManualTransaction(localTx.copy(category = ExpenseCategory.FOOD_DINING))

        // Step 3: Next time "Tiệm cô Lan" arrives -> automatically FOOD_DINING via MEMORY
        val secondLocal = simulator.simulateLocalShopTransferVideoStep(
            nowEpochMs = 1_765_785_000_000L,
            bankPreviewDelayMs = 0L,
        )
        assertTrue(secondLocal is IngestionResult.Inserted)
        val learnedTx = (secondLocal as IngestionResult.Inserted).transaction
        assertEquals(ExpenseCategory.FOOD_DINING, learnedTx.category)
        assertEquals(CategorySource.MEMORY, learnedTx.categorySource)
        assertEquals(0, aiCalls)
    }
}
