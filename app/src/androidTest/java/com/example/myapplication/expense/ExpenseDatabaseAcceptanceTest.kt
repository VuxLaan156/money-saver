package com.example.myapplication.expense

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.myapplication.expense.data.local.ExpenseDatabase
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.LocalExpenseRepository
import com.example.myapplication.expense.data.repository.NoOpPostIngestionHook
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.data.service.DefaultBankNotificationParser
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionOrigin
import com.example.myapplication.expense.domain.usecase.BudgetNotificationAction
import com.example.myapplication.expense.domain.usecase.ClassifyExpenseLocallyUseCase
import com.example.myapplication.expense.domain.usecase.EvaluateMonthlyBudgetUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil

/**
 * End-to-end Room instrumented acceptance tests for T016 (A1, A3, A8, A9) and T017 (A7 / SC-002 P95 <= 2s).
 * Run on Pixel 9 Emulator via: ./gradlew.bat :app:connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class ExpenseDatabaseAcceptanceTest {

    private val databaseName = "acceptance-${java.util.UUID.randomUUID()}.db"
    private lateinit var database: ExpenseDatabase
    private lateinit var repository: LocalExpenseRepository
    private lateinit var pipeline: NotificationIngestionPipeline
    private val dispatchedActions = mutableListOf<BudgetNotificationAction>()

    private val recordingNotifier = object : BudgetAlertNotifier {
        override fun hasPostNotificationPermission(): Boolean = true
        override fun dispatch(action: BudgetNotificationAction) {
            dispatchedActions.add(action)
        }
        override fun cancelForCategory(yearMonth: String, category: ExpenseCategory) {
            dispatchedActions.add(BudgetNotificationAction.CancelAlert(yearMonth, category))
        }
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.databaseBuilder(context, ExpenseDatabase::class.java, databaseName)
            .build()
        repository = LocalExpenseRepository(
            database = database,
            transactionDao = database.transactionDao(),
            processedEventDao = database.processedNotificationEventDao(),
            merchantMappingDao = database.merchantMappingDao(),
            monthlyBudgetDao = database.monthlyBudgetDao(),
            budgetEvaluator = EvaluateMonthlyBudgetUseCase(),
            budgetAlertNotifier = recordingNotifier,
        )
        pipeline = NotificationIngestionPipeline(
            parser = DefaultBankNotificationParser(),
            localCategoryResolver = ClassifyExpenseLocallyUseCase(repository),
            repository = repository,
            postIngestionHook = NoOpPostIngestionHook(),
        )
        dispatchedActions.clear()
    }

    @After
    fun tearDown() {
        database.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(databaseName)
    }

    @Test
    fun migrationPreservesExistingLedgerAndAllowsBudgetCreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-${java.util.UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, ExpenseDatabase::class.java, name)
            .addMigrations(ExpenseDatabase.MIGRATION_1_2)
            .build()

        try {
            // The v1 schema has the same ledger tables, without monthly_budgets.
            val original = open()
            try {
                val db = original.openHelper.writableDatabase
                db.execSQL("INSERT INTO merchant_mappings VALUES ('LIVE', 'cafe', 'STUDY', 123)")
                db.execSQL("DROP TABLE monthly_budgets")
                db.execSQL("DROP TABLE room_master_table")
                db.version = 1
            } finally {
                original.close()
            }
            val upgraded = open()
            try {
                val mapping = upgraded.merchantMappingDao().find(LedgerType.LIVE, "cafe")
                assertEquals(ExpenseCategory.STUDY, mapping?.category)
                val budget = com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity(
                    LedgerType.LIVE, "2026-12", ExpenseCategory.STUDY, 250_000, BudgetAlertLevel.NORMAL,
                )
                upgraded.monthlyBudgetDao().upsert(budget)
                assertEquals(budget, upgraded.monthlyBudgetDao().find(budget.ledger, budget.yearMonth, budget.category))
            } finally {
                upgraded.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun scenarioA1AndA3RoomDeduplicationPersonalLearningAndLateAiGuard() = runBlocking {
        val vcbExpense = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|101|null|1",
            postedAtEpochMs = System.currentTimeMillis(),
            title = "VCB Digibank",
            text = "SD TK 1029384756 -45,000 VND. SD 2,500,000 VND. Ref VCB.101. Highlands Coffee",
        )

        val first = pipeline.process(vcbExpense)
        assertTrue(first is IngestionResult.Inserted)
        database.close()
        setUp()
        assertEquals(IngestionResult.Duplicate, pipeline.process(vcbExpense))

        val inserted = (first as IngestionResult.Inserted).transaction
        assertEquals(ExpenseCategory.FOOD_DINING, inserted.category)

        // User edits category to STUDY -> personal rule memorized for highlands_coffee
        repository.updateManualTransaction(inserted.copy(category = ExpenseCategory.STUDY))
        assertFalse(
            repository.applyAiClassificationIfUnchanged(
                transactionId = inserted.id,
                ledger = LedgerType.LIVE,
                category = ExpenseCategory.OTHER,
                expectedEditVersion = 0,
            ),
        )

        // Next event from same merchant uses personal rule STUDY over keyword FOOD_DINING
        val second = pipeline.process(vcbExpense.copy(notificationKey = "0|com.VCB|102|null|1"))
        assertTrue(second is IngestionResult.Inserted)
        assertEquals(ExpenseCategory.STUDY, (second as IngestionResult.Inserted).transaction.category)
    }

    @Test
    fun scenarioA8AndA9RoomBudgetTransitionsAcrossEditAndDelete() = runBlocking {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING, 1_000_000L)
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION, 300_000L)

        val now = System.currentTimeMillis()
        val tx1 = repository.insertManualTransaction(
            com.example.myapplication.expense.domain.model.Transaction(
                ledger = LedgerType.LIVE,
                origin = TransactionOrigin.MANUAL,
                sourceId = null,
                eventFingerprint = null,
                direction = com.example.myapplication.expense.domain.model.TransactionDirection.EXPENSE,
                amountVnd = 800_000L,
                occurredAt = now,
                description = "Ăn uống nhóm",
                merchantKey = null,
                category = ExpenseCategory.FOOD_DINING,
                categorySource = com.example.myapplication.expense.domain.model.CategorySource.MANUAL,
            ),
        )
        assertEquals(
            BudgetAlertLevel.NEAR,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING)?.alertLevel,
        )

        // Reclassify 800k to TRANSPORTATION -> FOOD drops back to NORMAL, TRANSPORT jumps to OVER once
        repository.updateManualTransaction(tx1.copy(category = ExpenseCategory.TRANSPORTATION))
        assertEquals(
            BudgetAlertLevel.NORMAL,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING)?.alertLevel,
        )
        assertEquals(
            BudgetAlertLevel.OVER,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION)?.alertLevel,
        )

        // Delete -> TRANSPORT returns to NORMAL
        repository.deleteTransaction(tx1.id)
        assertEquals(
            BudgetAlertLevel.NORMAL,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION)?.alertLevel,
        )
    }

    @Test
    fun delayedExpenseUsesTransactionMonthAndMissingDateUsesReceiptMonth() = runBlocking {
        val month = PeriodBoundsCalculator.currentVietnamYearMonth()
        val start = month.atDay(1).atStartOfDay(PeriodBoundsCalculator.VIETNAM_ZONE)
        val previous = month.minusMonths(1).toString()
        val category = ExpenseCategory.FOOD_DINING
        val live = LedgerType.LIVE
        val budgets = database.monthlyBudgetDao()
        budgets.upsert(com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity(
            live, previous, category, 100_000, BudgetAlertLevel.NORMAL,
        ))
        repository.upsertMonthlyBudget(live, month.toString(), category, 100_000)
        val timestamp = start.minusMinutes(1).format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"))
        val receipt = NotificationEnvelope(
            ledger = live,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "delayed",
            postedAtEpochMs = start.plusMinutes(1).toInstant().toEpochMilli(),
            title = "VCB",
            text = "SD TK 9999000011 -90,000 VND luc $timestamp. Ref VCB.101. Highlands Coffee",
        )
        assertTrue(pipeline.process(receipt) is IngestionResult.Inserted)
        assertEquals(BudgetAlertLevel.NEAR, budgets.find(live, previous, category)?.alertLevel)
        assertTrue(dispatchedActions.isEmpty())
        val next = receipt.copy(notificationKey = "now", text = receipt.text.replace(" luc $timestamp", ""))
        assertTrue(pipeline.process(next) is IngestionResult.Inserted)
        assertEquals(BudgetAlertLevel.NEAR, budgets.find(live, month.toString(), category)?.alertLevel)
        assertEquals(1, dispatchedActions.size)
    }

    @Test
    fun scenarioA7Sc002Latency100SequentialEventsP95Under2Seconds() = runBlocking {
        val latenciesMs = mutableListOf<Long>()
        val baseTime = System.currentTimeMillis()

        for (i in 1..100) {
            val envelope = NotificationEnvelope(
                ledger = LedgerType.DEMO,
                origin = TransactionOrigin.SIMULATED,
                packageName = SupportedSources.VIETCOMBANK.packageName,
                notificationKey = "sc002|vcb|$i",
                postedAtEpochMs = baseTime + i * 1_000L,
                title = "VCB Digibank (SC-002)",
                text = "SD TK 9999000011 -45,000 VND. SD 1,000,000 VND. Ref SC002.$i. Highlands Coffee #$i",
            )
            val startNs = System.nanoTime()
            val result = pipeline.process(envelope)
            assertTrue(result is IngestionResult.Inserted)
            val insertedId = (result as IngestionResult.Inserted).transaction.id
            val observed = repository.observeTransactions(LedgerType.DEMO).first()
            assertTrue(observed.any { it.id == insertedId })
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            latenciesMs.add(elapsedMs)
        }

        assertEquals(100, latenciesMs.size)
        assertEquals(100, repository.observeTransactions(LedgerType.DEMO).first().size)

        val sorted = latenciesMs.sorted()
        val p95Index = (ceil(0.95 * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        val p95Ms = sorted[p95Index]
        android.util.Log.i("MoneySaverQA", "SC-002 count=${sorted.size} p95=${p95Ms}ms")
        assertTrue("SC-002 P95 latency exceeded 2000ms: ${p95Ms}ms", p95Ms <= 2_000L)
    }
}
