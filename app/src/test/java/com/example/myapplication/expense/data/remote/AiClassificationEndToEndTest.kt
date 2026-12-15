package com.example.myapplication.expense.data.remote

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.di.ExpenseNetworkModule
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
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

class AiClassificationEndToEndTest {

    private class FakeSettings(initialEnabled: Boolean) : ExpenseSettingsStore {
        private val ai = MutableStateFlow(AiSettings(enabled = initialEnabled, sessionVersion = 1L))
        private val ledger = MutableStateFlow(LedgerType.LIVE)
        override val aiSettings: Flow<AiSettings> = ai.asStateFlow()
        override val activeLedger: Flow<LedgerType> = ledger.asStateFlow()
        override fun currentAiSettings(): AiSettings = ai.value
        override fun setAiEnabled(enabled: Boolean): AiSettings {
            val next = AiSettings(enabled = enabled, sessionVersion = ai.value.sessionVersion + 1L)
            ai.value = next
            return next
        }
        override fun currentLedger(): LedgerType = ledger.value
        override fun setActiveLedger(ledger: LedgerType) {
            this.ledger.value = ledger
        }
    }

    private class InMemoryRepo(initial: Transaction) : ExpenseRepository {
        var current: Transaction? = initial
        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> = emptyFlow()
        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = emptyFlow()
        override suspend fun getTransactionById(id: String): Transaction? = current?.takeIf { it.id == id }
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
        override suspend fun updateManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean {
            val tx = current ?: return false
            if (tx.id != transactionId ||
                tx.ledger != ledger ||
                tx.category != ExpenseCategory.UNCATEGORIZED ||
                tx.editVersion != expectedEditVersion
            ) {
                return false
            }
            current = tx.copy(category = category, categorySource = CategorySource.AI)
            return true
        }
        override suspend fun deleteTransaction(id: String): Boolean = false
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
        override suspend fun resetDemoLedger() = Unit
    }

    private fun uncategorizedTx(
        ledger: LedgerType = LedgerType.LIVE,
        description: String = "Mua giao trinh ngoai ngu",
    ) = Transaction(
        id = "tx-http-1",
        ledger = ledger,
        origin = TransactionOrigin.NOTIFICATION,
        sourceId = "VIETCOMBANK",
        eventFingerprint = "fp-http-1",
        direction = TransactionDirection.EXPENSE,
        amountVnd = 85_000L,
        occurredAt = 1_765_684_800_000L,
        description = description,
        merchantKey = null,
        category = ExpenseCategory.UNCATEGORIZED,
        categorySource = CategorySource.UNCLASSIFIED,
        editVersion = 0,
    )

    @Test
    fun scenarioA4AndSc005RetrofitHttpServerRoundTripAndPrivacyGuarantees() = runBlocking {
        val capturedBodies = CopyOnWriteArrayList<String>()
        var nextStatus = 200
        var nextResponseJson = """{"category":"STUDY"}"""
        var onServerReceive: (() -> Unit)? = null

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/classify") { exchange ->
            val body = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            capturedBodies.add(body)
            onServerReceive?.invoke()
            val bytes = nextResponseJson.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(nextStatus, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}/"
            val client = OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build()
            val api = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(ExpenseNetworkModule.provideJson().asConverterFactory("application/json".toMediaType()))
                .build()
                .create(ClassifyApiService::class.java)

            // 1. AI disabled -> 0 requests
            val settingsOff = FakeSettings(false)
            val repoOff = InMemoryRepo(uncategorizedTx())
            assertFalse(AiClassificationCoordinator(settingsOff, repoOff, api).classifySingleNow(uncategorizedTx()))
            assertEquals(0, capturedBodies.size)

            // 2. Demo ledger -> 0 requests even when AI enabled
            val settingsOn = FakeSettings(true)
            val repoDemo = InMemoryRepo(uncategorizedTx(ledger = LedgerType.DEMO))
            assertFalse(AiClassificationCoordinator(settingsOn, repoDemo, api).classifySingleNow(uncategorizedTx(ledger = LedgerType.DEMO)))
            assertEquals(0, capturedBodies.size)

            // 3. HTTP 503 -> remains UNCATEGORIZED
            nextStatus = 503
            nextResponseJson = """{"code":"PROVIDER_UNAVAILABLE"}"""
            val repo503 = InMemoryRepo(uncategorizedTx())
            assertFalse(AiClassificationCoordinator(settingsOn, repo503, api).classifySingleNow(uncategorizedTx()))
            assertEquals(ExpenseCategory.UNCATEGORIZED, repo503.current?.category)

            // 4. Out-of-enum response -> remains UNCATEGORIZED
            nextStatus = 200
            nextResponseJson = """{"category":"CRYPTO_GAMBLING"}"""
            val repoBadEnum = InMemoryRepo(uncategorizedTx())
            assertFalse(AiClassificationCoordinator(settingsOn, repoBadEnum, api).classifySingleNow(uncategorizedTx()))
            assertEquals(ExpenseCategory.UNCATEGORIZED, repoBadEnum.current?.category)

            // 5. Toggle AI off while request is in-flight -> reply discarded
            nextStatus = 200
            nextResponseJson = """{"category":"STUDY"}"""
            val settingsToggle = FakeSettings(true)
            val repoToggle = InMemoryRepo(uncategorizedTx())
            onServerReceive = { settingsToggle.setAiEnabled(false) }
            assertFalse(AiClassificationCoordinator(settingsToggle, repoToggle, api).classifySingleNow(uncategorizedTx()))
            assertEquals(ExpenseCategory.UNCATEGORIZED, repoToggle.current?.category)
            onServerReceive = null

            // 6. Valid LIVE request -> sends strictly {"description":"..."} and updates to STUDY
            val repoOk = InMemoryRepo(uncategorizedTx())
            assertTrue(AiClassificationCoordinator(settingsOn, repoOk, api).classifySingleNow(uncategorizedTx()))
            assertEquals(ExpenseCategory.STUDY, repoOk.current?.category)
            assertEquals(CategorySource.AI, repoOk.current?.categorySource)
            assertTrue(capturedBodies.all { it == """{"description":"Mua giao trinh ngoai ngu"}""" })
        } finally {
            server.stop(0)
        }
    }
}
