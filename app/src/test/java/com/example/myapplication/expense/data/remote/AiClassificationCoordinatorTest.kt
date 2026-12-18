package com.example.myapplication.expense.data.remote

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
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
import com.example.myapplication.expense.di.ExpenseNetworkModule
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiClassificationCoordinatorTest {

    private class FakeSettingsStore(
        enabled: Boolean = false,
        private var apiKey: String? = null,
    ) : ExpenseSettingsStore {
        private val ai = MutableStateFlow(
            AiSettings(enabled = enabled, sessionVersion = 0L, hasGeminiApiKey = !apiKey.isNullOrBlank()),
        )
        private val ledger = MutableStateFlow(LedgerType.LIVE)

        override val aiSettings: Flow<AiSettings> = ai.asStateFlow()
        override val activeLedger: Flow<LedgerType> = ledger.asStateFlow()
        override fun currentAiSettings(): AiSettings = ai.value
        override fun setAiEnabled(enabled: Boolean): AiSettings {
            val next = ai.value.copy(enabled = enabled, sessionVersion = ai.value.sessionVersion + 1L)
            ai.value = next
            return next
        }
        override fun currentGeminiApiKey(): String? = apiKey
        override fun setGeminiApiKey(apiKey: String?): AiSettings {
            this.apiKey = apiKey?.trim()?.takeIf { it.isNotEmpty() }
            val hasKey = this.apiKey != null
            val next = AiSettings(enabled = hasKey, sessionVersion = ai.value.sessionVersion + 1L, hasGeminiApiKey = hasKey)
            ai.value = next
            return next
        }
        override fun currentLedger(): LedgerType = ledger.value
        override fun setActiveLedger(ledger: LedgerType) {
            this.ledger.value = ledger
        }
    }

    private class FakeRepo(initial: Transaction) : ExpenseRepository {
        var stored: Transaction? = initial

        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> = emptyFlow()
        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = emptyFlow()
        override suspend fun getTransactionById(id: String): Transaction? = stored?.takeIf { it.id == id }
        override suspend fun findMerchantMapping(ledger: LedgerType, merchantKey: String): MerchantMapping? = null
        override suspend fun ingestParsedNotification(
            ledger: LedgerType,
            origin: TransactionOrigin,
            parsed: ParsedNotification,
            category: ExpenseCategory,
            categorySource: CategorySource,
            processedAt: Long,
        ): IngestionResult = IngestionResult.Ignored
        override suspend fun insertManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun updateManualTransaction(transaction: Transaction): Transaction {
            stored = transaction.copy(editVersion = transaction.editVersion + 1)
            return stored!!
        }
        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean {
            val current = stored ?: return false
            if (current.id != transactionId ||
                current.ledger != ledger ||
                current.category != ExpenseCategory.UNCATEGORIZED ||
                current.editVersion != expectedEditVersion
            ) {
                return false
            }
            stored = current.copy(category = category, categorySource = CategorySource.AI)
            return true
        }
        override suspend fun deleteTransaction(id: String): Boolean {
            if (stored?.id == id) {
                stored = null
                return true
            }
            return false
        }
        override suspend fun resetDemoLedger() = Unit
        override fun observeMonthlyBudgets(ledger: LedgerType, yearMonth: String): Flow<List<MonthlyBudget>> = emptyFlow()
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
    }

    private fun sampleUncategorizedTx(
        ledger: LedgerType = LedgerType.LIVE,
        description: String = "Mua dụng cụ thí nghiệm",
    ) = Transaction(
        id = "tx-1",
        ledger = ledger,
        origin = TransactionOrigin.NOTIFICATION,
        sourceId = "VIETCOMBANK",
        eventFingerprint = "fp-1",
        direction = TransactionDirection.EXPENSE,
        amountVnd = 55_000L,
        occurredAt = 1_765_684_800_000L,
        description = description,
        merchantKey = null,
        category = ExpenseCategory.UNCATEGORIZED,
        categorySource = CategorySource.UNCLASSIFIED,
        editVersion = 0,
    )

    @Test
    fun sendsZeroRequestsWhenAiDisabledOrInDemoMode() = runTest {
        var apiCalls = 0
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                apiCalls++
                return ClassifyResponseDto("STUDY")
            }
        }

        val disabledSettings = FakeSettingsStore(enabled = false)
        val liveTx = sampleUncategorizedTx(LedgerType.LIVE)
        val coordinatorDisabled = AiClassificationCoordinator(disabledSettings, FakeRepo(liveTx), api)
        assertFalse(coordinatorDisabled.classifySingleNow(liveTx))
        assertEquals(0, apiCalls)

        val enabledSettings = FakeSettingsStore(enabled = true)
        val demoTx = sampleUncategorizedTx(LedgerType.DEMO)
        val coordinatorDemo = AiClassificationCoordinator(enabledSettings, FakeRepo(demoTx), api)
        assertFalse(coordinatorDemo.classifySingleNow(demoTx))
        assertEquals(0, apiCalls)
    }

    @Test
    fun retrofitSendsOnlyCleanDescriptionAndRejectsUnsafeInput() = kotlinx.coroutines.runBlocking {
        val bodies = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            bodies.add(buffer.readUtf8())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body("""{"category":"STUDY"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val api = ExpenseNetworkModule.provideClassifyApiService(client, ExpenseNetworkModule.provideJson())
        val tx = sampleUncategorizedTx(description = "Mua sách. SD 500,000 VND")
        val coordinator = AiClassificationCoordinator(FakeSettingsStore(true), FakeRepo(tx), api)
        assertFalse(coordinator.classifySingleNow(tx.copy(description = "Email user@example.com")))
        assertFalse(coordinator.classifySingleNow(tx.copy(description = "Mua hàng 45.000đ")))
        assertTrue(coordinator.classifySingleNow(tx))
        assertEquals(listOf("""{"description":"Mua sách"}"""), bodies)
    }

    @Test
    fun invalidatesInFlightResultWhenAiToggledOffAndBackOn() = runTest {
        val settings = FakeSettingsStore(enabled = true)
        val tx = sampleUncategorizedTx()
        val repo = FakeRepo(tx)
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                settings.setAiEnabled(false)
                settings.setAiEnabled(true)
                return ClassifyResponseDto("STUDY")
            }
        }

        val coordinator = AiClassificationCoordinator(settings, repo, api)
        assertFalse(coordinator.classifySingleNow(tx))
        assertEquals(ExpenseCategory.UNCATEGORIZED, repo.stored?.category)
    }

    @Test
    fun networkFailureAndTimeoutKeepExpenseUncategorized() = runTest {
        val tx = sampleUncategorizedTx()
        val repo = FakeRepo(tx)
        var attempts = 0
        val api = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                attempts++
                if (attempts == 1) throw java.io.IOException("Offline")
                kotlinx.coroutines.delay(AiClassificationCoordinator.REQUEST_TIMEOUT_MS + 1)
                return ClassifyResponseDto("STUDY")
            }
        }
        val coordinator = AiClassificationCoordinator(FakeSettingsStore(true), repo, api)
        repeat(2) { assertFalse(coordinator.classifySingleNow(tx)) }
        assertEquals(2, attempts)
        assertEquals(ExpenseCategory.UNCATEGORIZED, repo.stored?.category)
    }

    @Test
    fun lateAiReplyDoesNotOverwriteManualEditOrRecreateDeletedTransaction() = runTest {
        val settings = FakeSettingsStore(enabled = true)
        val tx = sampleUncategorizedTx()
        val repo = FakeRepo(tx)
        val apiEdited = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                repo.updateManualTransaction(tx.copy(category = ExpenseCategory.OTHER))
                return ClassifyResponseDto("STUDY")
            }
        }

        val coordinatorEdited = AiClassificationCoordinator(settings, repo, apiEdited)
        assertFalse(coordinatorEdited.classifySingleNow(tx))
        assertEquals(ExpenseCategory.OTHER, repo.stored?.category)

        val repoDeleted = FakeRepo(tx)
        val apiDeleted = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                repoDeleted.deleteTransaction(tx.id)
                return ClassifyResponseDto("STUDY")
            }
        }
        val coordinatorDeleted = AiClassificationCoordinator(settings, repoDeleted, apiDeleted)
        assertFalse(coordinatorDeleted.classifySingleNow(tx))
        assertEquals(null, repoDeleted.stored)
    }

    @Test
    fun appliesValidCategoryWhenConditionsHoldAndIgnoresOutOfEnum() = runTest {
        val settings = FakeSettingsStore(enabled = true)
        val tx = sampleUncategorizedTx()
        val repoInvalid = FakeRepo(tx)
        val apiInvalid = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto =
                ClassifyResponseDto("NOT_A_REAL_CATEGORY")
        }
        assertFalse(AiClassificationCoordinator(settings, repoInvalid, apiInvalid).classifySingleNow(tx))
        assertEquals(ExpenseCategory.UNCATEGORIZED, repoInvalid.stored?.category)

        val repoValid = FakeRepo(tx)
        val apiValid = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto =
                ClassifyResponseDto("STUDY")
        }
        assertTrue(AiClassificationCoordinator(settings, repoValid, apiValid).classifySingleNow(tx))
        assertEquals(ExpenseCategory.STUDY, repoValid.stored?.category)
        assertEquals(CategorySource.AI, repoValid.stored?.categorySource)
    }

    @Test
    fun usesDirectGeminiServiceWhenByokApiKeyConfiguredWithoutCallingBackend() = runTest {
        var backendCalls = 0
        var directCalls = 0
        val backendApi = object : ClassifyApiService {
            override suspend fun classify(request: ClassifyRequestDto): ClassifyResponseDto {
                backendCalls++
                return ClassifyResponseDto("OTHER")
            }
        }
        val directGemini = object : GeminiDirectService {
            override suspend fun classifyExpense(apiKey: String, sanitizedDescription: String): ExpenseCategory {
                directCalls++
                assertEquals("AIzaUserKey", apiKey)
                return ExpenseCategory.STUDY
            }

            override suspend fun generateFinancialInsights(
                apiKey: String,
                report: com.example.myapplication.expense.domain.usecase.DailyFinancialReport,
                categoryTotalsVnd: Map<ExpenseCategory, Long>,
                budgetLimitsVnd: Map<ExpenseCategory, Long>,
            ): GeminiFinancialInsights? = null
        }

        val tx = sampleUncategorizedTx()
        val repo = FakeRepo(tx)
        val settings = FakeSettingsStore(enabled = true, apiKey = "AIzaUserKey")
        val coordinator = AiClassificationCoordinator(settings, repo, backendApi, directGemini)

        assertTrue(coordinator.classifySingleNow(tx))
        assertEquals(1, directCalls)
        assertEquals(0, backendCalls)
        assertEquals(ExpenseCategory.STUDY, repo.stored?.category)
        assertEquals(CategorySource.AI, repo.stored?.categorySource)
    }
}
