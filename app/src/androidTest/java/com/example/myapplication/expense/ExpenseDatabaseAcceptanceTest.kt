package com.example.myapplication.expense

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.myapplication.expense.data.local.ExpenseDatabase
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.LocalExpenseRepository
import com.example.myapplication.expense.data.repository.NoOpPostIngestionHook
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.data.service.AndroidBudgetAlertNotifier
import com.example.myapplication.expense.data.service.AndroidNotificationPermissionChecker
import com.example.myapplication.expense.data.service.BankNotificationService
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.data.service.DefaultBankNotificationParser
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import com.example.myapplication.expense.domain.usecase.AggregatePeriodUseCase
import com.example.myapplication.expense.domain.usecase.BudgetNotificationAction
import com.example.myapplication.expense.domain.usecase.ClassifyExpenseLocallyUseCase
import com.example.myapplication.expense.domain.usecase.EvaluateMonthlyBudgetUseCase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.OffsetDateTime
import java.time.YearMonth
import kotlin.math.ceil

/**
 * End-to-end Room & OS instrumented acceptance tests covering T007, T016 (A1–A3, A5, A8–A11),
 * T017 (A7 / SC-002 P95 <= 2s), and T020 (OS NotificationManager + concurrency + rollover).
 */
@RunWith(AndroidJUnit4::class)
class ExpenseDatabaseAcceptanceTest {

    private val databaseName = "acceptance-${java.util.UUID.randomUUID()}.db"
    private lateinit var database: ExpenseDatabase
    private lateinit var repository: LocalExpenseRepository
    private lateinit var pipeline: NotificationIngestionPipeline
    private val dispatchedActions = mutableListOf<BudgetNotificationAction>()
    private var simulatedPostPermission = true

    private val recordingNotifier = object : BudgetAlertNotifier {
        override fun hasPostNotificationPermission(): Boolean = simulatedPostPermission
        override fun dispatch(action: BudgetNotificationAction) {
            if (action is BudgetNotificationAction.PostAlert && !simulatedPostPermission) return
            dispatchedActions.add(action)
        }
        override fun cancelForCategory(yearMonth: String, category: ExpenseCategory) {
            dispatchedActions.add(BudgetNotificationAction.CancelAlert(yearMonth, category))
        }
    }

    @Before
    fun setUp() {
        simulatedPostPermission = true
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
                val budget = MonthlyBudgetEntity(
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
    fun scenarioA1FullMatrixSixEventsProduceExactlyThreeRecords() = runBlocking {
        val baseMs = 1_765_684_800_000L
        val expense1 = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|a1-1",
            postedAtEpochMs = baseMs,
            title = "VCB Digibank",
            text = "SD TK 1029384756 -45,000 VND. SD 2,500,000 VND. Ref A1.1. Highlands Coffee",
        )
        val replay1 = expense1.copy()
        val income = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.TECHCOMBANK.packageName,
            notificationKey = "0|tcb|a1-2",
            postedAtEpochMs = baseMs + 10_000L,
            title = "Techcombank",
            text = "Tai khoan 8888000022 + 200.000 VND. So du: 1.200.000 VND. Noi dung: Gia dinh gui tien",
        )
        val expense2SameAmountSameSource = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|a1-3",
            postedAtEpochMs = baseMs + 20_000L,
            title = "VCB Digibank",
            text = "SD TK 1029384756 -45,000 VND. SD 2,455,000 VND. Ref A1.2. Highlands Coffee",
        )
        val balanceOnly = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.MB_BANK.packageName,
            notificationKey = "0|mb|a1-4",
            postedAtEpochMs = baseMs + 30_000L,
            title = "MB Bank",
            text = "So du tai khoan hien tai la 1.500.000 VND",
        )
        val otpNoise = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.MOMO.packageName,
            notificationKey = "0|momo|a1-5",
            postedAtEpochMs = baseMs + 40_000L,
            title = "MoMo",
            text = "Ma OTP xac thuc giao dich cua ban la 987654",
        )

        assertTrue(pipeline.process(expense1) is IngestionResult.Inserted)
        assertEquals(IngestionResult.Duplicate, pipeline.process(replay1))
        assertTrue(pipeline.process(income) is IngestionResult.Inserted)
        assertTrue(pipeline.process(expense2SameAmountSameSource) is IngestionResult.Inserted)
        assertEquals(IngestionResult.Ignored, pipeline.process(balanceOnly))
        assertEquals(IngestionResult.Ignored, pipeline.process(otpNoise))

        val records = repository.observeTransactions(LedgerType.LIVE).first()
        assertEquals(3, records.size)
        assertEquals(1, records.count { it.direction == TransactionDirection.INCOME && it.amountVnd == 200_000L })
        assertEquals(2, records.count { it.direction == TransactionDirection.EXPENSE && it.amountVnd == 45_000L })
    }

    @Test
    fun scenarioA2AndroidNotificationListenerGrantAndRevoke() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val checker = AndroidNotificationPermissionChecker(context)
        val component = ComponentName(context, BankNotificationService::class.java).flattenToString()
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation

        val initiallyEnabled = checker.isNotificationListenerEnabled()
        try {
            uiAutomation.executeShellCommand("cmd notification allow_listener $component").close()
            val deadlineGrant = System.currentTimeMillis() + 3_000L
            while (!checker.isNotificationListenerEnabled() && System.currentTimeMillis() < deadlineGrant) {
                Thread.sleep(50)
            }
            assertTrue("Notification listener permission should be granted via shell cmd", checker.isNotificationListenerEnabled())

            uiAutomation.executeShellCommand("cmd notification disallow_listener $component").close()
            val deadlineRevoke = System.currentTimeMillis() + 3_000L
            while (checker.isNotificationListenerEnabled() && System.currentTimeMillis() < deadlineRevoke) {
                Thread.sleep(50)
            }
            assertFalse("Notification listener permission should be revoked via shell cmd", checker.isNotificationListenerEnabled())

            // Manual transaction works even when permission is revoked
            val manual = repository.insertManualTransaction(
                manualExpense(amountVnd = 35_000L, occurredAt = System.currentTimeMillis(), category = ExpenseCategory.FOOD_DINING, description = "Bữa sáng"),
            )
            assertEquals(1, repository.observeTransactions(LedgerType.LIVE).first().count { it.id == manual.id })
        } finally {
            if (!initiallyEnabled) {
                uiAutomation.executeShellCommand("cmd notification disallow_listener $component").close()
            }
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

        // Late AI reply after transaction deletion must NOT recreate record
        val uncat = repository.insertManualTransaction(
            manualExpense(
                amountVnd = 25_000L,
                occurredAt = System.currentTimeMillis(),
                category = ExpenseCategory.UNCATEGORIZED,
                description = "Quán cô Ba",
            ),
        )
        assertTrue(repository.deleteTransaction(uncat.id))
        assertFalse(
            repository.applyAiClassificationIfUnchanged(
                transactionId = uncat.id,
                ledger = LedgerType.LIVE,
                category = ExpenseCategory.FOOD_DINING,
                expectedEditVersion = 0,
            ),
        )
        assertEquals(null, repository.getTransactionById(uncat.id))
    }

    @Test
    fun scenarioA5RoomPeriodBoundsAndUncategorized() = runBlocking {
        val decRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2026, 12))
        val janRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2027, 1))
        val febRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2027, 2))
        val aggregator = AggregatePeriodUseCase()

        repository.insertManualTransaction(
            Transaction(
                ledger = LedgerType.LIVE,
                origin = TransactionOrigin.MANUAL,
                sourceId = null,
                eventFingerprint = null,
                direction = TransactionDirection.INCOME,
                amountVnd = 200_000L,
                occurredAt = OffsetDateTime.parse("2026-12-10T09:00:00+07:00").toInstant().toEpochMilli(),
                description = "Gia đình gửi tiền",
                merchantKey = null,
                category = ExpenseCategory.INCOME,
                categorySource = CategorySource.INCOME,
            ),
        )
        repository.insertManualTransaction(
            manualExpense(
                amountVnd = 45_000L,
                occurredAt = OffsetDateTime.parse("2026-12-15T10:30:00+07:00").toInstant().toEpochMilli(),
                category = ExpenseCategory.FOOD_DINING,
                description = "Highlands Coffee",
            ),
        )
        repository.insertManualTransaction(
            manualExpense(
                amountVnd = 10_000L,
                occurredAt = OffsetDateTime.parse("2026-12-31T23:59:59+07:00").toInstant().toEpochMilli(),
                category = ExpenseCategory.UNCATEGORIZED,
                description = "Khoản chưa phân loại",
            ),
        )
        repository.insertManualTransaction(
            manualExpense(
                amountVnd = 30_000L,
                occurredAt = OffsetDateTime.parse("2027-01-01T00:00:00+07:00").toInstant().toEpochMilli(),
                category = ExpenseCategory.TRANSPORTATION,
                description = "Grab đầu năm",
            ),
        )

        val decTx = repository.observeTransactionsInRange(LedgerType.LIVE, decRange.startInclusiveUtcMs, decRange.endExclusiveUtcMs).first()
        val decSummary = aggregator.aggregate(decRange, decTx)
        assertEquals(200_000L, decSummary.totalIncomeVnd)
        assertEquals(55_000L, decSummary.totalExpenseVnd)
        assertEquals(145_000L, decSummary.netBalanceVnd)
        assertEquals(2, decSummary.expenseBreakdown.size)

        val janTx = repository.observeTransactionsInRange(LedgerType.LIVE, janRange.startInclusiveUtcMs, janRange.endExclusiveUtcMs).first()
        val janSummary = aggregator.aggregate(janRange, janTx)
        assertEquals(30_000L, janSummary.totalExpenseVnd)

        val febTx = repository.observeTransactionsInRange(LedgerType.LIVE, febRange.startInclusiveUtcMs, febRange.endExclusiveUtcMs).first()
        val febSummary = aggregator.aggregate(febRange, febTx)
        assertEquals(0L, febSummary.totalIncomeVnd)
        assertEquals(0L, febSummary.totalExpenseVnd)
        assertEquals(0L, febSummary.netBalanceVnd)
    }

    @Test
    fun scenarioA8RoomCumulativeAlertsAcrossReopen() = runBlocking {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING, 1_000_000L)
        val now = System.currentTimeMillis()

        // 799,999 -> NORMAL (0 alerts)
        repository.insertManualTransaction(manualExpense(799_999L, now, ExpenseCategory.FOOD_DINING, "Mục 1"))
        assertEquals(0, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })

        // 800,000 -> NEAR (1 alert)
        repository.insertManualTransaction(manualExpense(1L, now + 1, ExpenseCategory.FOOD_DINING, "Mục 2"))
        assertEquals(1, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })

        // 900,000 -> still NEAR (1 alert)
        repository.insertManualTransaction(manualExpense(100_000L, now + 2, ExpenseCategory.FOOD_DINING, "Mục 3"))
        assertEquals(1, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })

        // 1,000,000 -> REACHED (2 alerts)
        repository.insertManualTransaction(manualExpense(100_000L, now + 3, ExpenseCategory.FOOD_DINING, "Mục 4"))
        assertEquals(2, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })

        // 1,050,000 via notification -> OVER (3 alerts)
        val lastEnvelope = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "0|com.VCB|a8-last",
            postedAtEpochMs = now + 4,
            title = "VCB",
            text = "SD TK 1029384756 -50,000 VND. Ref A8.1. Highlands Coffee",
        )
        assertTrue(pipeline.process(lastEnvelope) is IngestionResult.Inserted)
        assertEquals(3, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })
        val lastAlert = dispatchedActions.last() as BudgetNotificationAction.PostAlert
        assertEquals(BudgetAlertLevel.OVER, lastAlert.alertLevel)
        assertEquals(50_000L, lastAlert.spentVnd - lastAlert.limitVnd)

        // Replay + reopen Room DB -> stays at 3
        assertEquals(IngestionResult.Duplicate, pipeline.process(lastEnvelope))
        database.close()
        setUp()
        assertEquals(IngestionResult.Duplicate, pipeline.process(lastEnvelope))
        assertEquals(0, dispatchedActions.count { it is BudgetNotificationAction.PostAlert })
        assertEquals(
            BudgetAlertLevel.OVER,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING)?.alertLevel,
        )
    }

    @Test
    fun scenarioA8AndA9RoomBudgetTransitionsAcrossEditAndDelete() = runBlocking {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING, 1_000_000L)
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION, 300_000L)

        val now = System.currentTimeMillis()
        val tx1 = repository.insertManualTransaction(
            manualExpense(800_000L, now, ExpenseCategory.FOOD_DINING, "Ăn uống nhóm"),
        )
        val tx2 = repository.insertManualTransaction(
            manualExpense(250_000L, now + 1, ExpenseCategory.FOOD_DINING, "Ăn uống thêm"),
        )
        assertEquals(
            BudgetAlertLevel.OVER,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING)?.alertLevel,
        )

        dispatchedActions.clear()
        // Reclassify 800k to TRANSPORTATION -> FOOD drops back to NORMAL (250k), TRANSPORT jumps to OVER (500k exceeded) once
        repository.updateManualTransaction(tx1.copy(category = ExpenseCategory.TRANSPORTATION))
        assertEquals(
            BudgetAlertLevel.NORMAL,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.FOOD_DINING)?.alertLevel,
        )
        assertEquals(
            BudgetAlertLevel.OVER,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION)?.alertLevel,
        )
        val postAlerts = dispatchedActions.filterIsInstance<BudgetNotificationAction.PostAlert>()
        assertEquals(1, postAlerts.size)
        assertEquals(ExpenseCategory.TRANSPORTATION, postAlerts.single().category)
        assertEquals(500_000L, postAlerts.single().spentVnd - postAlerts.single().limitVnd)

        // Delete 800k -> TRANSPORT returns to 0 (NORMAL) & cancels alert; 250k FOOD remains
        dispatchedActions.clear()
        repository.deleteTransaction(tx1.id)
        assertEquals(
            BudgetAlertLevel.NORMAL,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth, ExpenseCategory.TRANSPORTATION)?.alertLevel,
        )
        assertTrue(dispatchedActions.any { it is BudgetNotificationAction.CancelAlert && it.category == ExpenseCategory.TRANSPORTATION })
        assertEquals(250_000L, repository.getTransactionById(tx2.id)?.amountVnd)
    }

    @Test
    fun scenarioA10RoomRemoveLimitNextMonthDemoAndDeniedPermission() = runBlocking {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth()
        val nextMonth = currentMonth.plusMonths(1)
        val now = System.currentTimeMillis()

        val tx = repository.insertManualTransaction(
            manualExpense(250_000L, now, ExpenseCategory.FOOD_DINING, "Ăn uống A10"),
        )
        // Denied notification permission -> Room alertLevel still NEAR, OS dispatch suppressed
        simulatedPostPermission = false
        repository.upsertMonthlyBudget(LedgerType.LIVE, currentMonth.toString(), ExpenseCategory.FOOD_DINING, 300_000L)
        assertEquals(
            BudgetAlertLevel.NEAR,
            database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonth.toString(), ExpenseCategory.FOOD_DINING)?.alertLevel,
        )
        assertTrue(dispatchedActions.isEmpty())

        // Remove limit keeps transaction intact
        assertTrue(repository.removeMonthlyBudget(LedgerType.LIVE, currentMonth.toString(), ExpenseCategory.FOOD_DINING))
        assertEquals(tx.id, repository.getTransactionById(tx.id)?.id)
        assertTrue(repository.observeMonthlyBudgets(LedgerType.LIVE, nextMonth.toString()).first().isEmpty())

        // Demo ledger never emits OS notifications
        simulatedPostPermission = true
        repository.upsertMonthlyBudget(LedgerType.DEMO, currentMonth.toString(), ExpenseCategory.FOOD_DINING, 300_000L)
        repository.insertManualTransaction(
            manualExpense(260_000L, now, ExpenseCategory.FOOD_DINING, "Demo chi", ledger = LedgerType.DEMO),
        )
        assertTrue(dispatchedActions.none { it is BudgetNotificationAction.PostAlert })
    }

    @Test
    fun scenarioT020RealNotificationManagerReplaceCancelRolloverAndConcurrency() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val realNotifier = AndroidBudgetAlertNotifier(context)
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }

        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth()
        val currentMonthStr = currentMonth.toString()
        val prevMonthStr = currentMonth.minusMonths(1).toString()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val realRepo = LocalExpenseRepository(
            database = database,
            transactionDao = database.transactionDao(),
            processedEventDao = database.processedNotificationEventDao(),
            merchantMappingDao = database.merchantMappingDao(),
            monthlyBudgetDao = database.monthlyBudgetDao(),
            budgetEvaluator = EvaluateMonthlyBudgetUseCase(),
            budgetAlertNotifier = realNotifier,
        )

        try {
            realRepo.upsertMonthlyBudget(LedgerType.LIVE, currentMonthStr, ExpenseCategory.FOOD_DINING, 1_000_000L)
            val now = System.currentTimeMillis()

            // 1. Real OS notification replacement (NEAR -> OVER stays 1 active notification for same category)
            val txNear = realRepo.insertManualTransaction(
                manualExpense(850_000L, now, ExpenseCategory.FOOD_DINING, "Ăn 1"),
            )
            val foodTag = AndroidBudgetAlertNotifier.notificationTagFor(currentMonthStr, ExpenseCategory.FOOD_DINING)
            val activeNear = awaitActiveNotifications(manager, expectedCount = 1) {
                it.tag == foodTag
            }
            assertEquals(1, activeNear.size)

            val txOver = realRepo.insertManualTransaction(
                manualExpense(250_000L, now + 1, ExpenseCategory.FOOD_DINING, "Ăn 2"),
            )
            val activeOver = awaitActiveNotifications(manager, expectedCount = 1) {
                it.tag == foodTag
            }
            assertEquals(1, activeOver.size)

            // 2. Stale month rollover cancellation revokes prior month's notification
            realNotifier.cancelStaleMonthAlerts(currentMonth.plusMonths(1).toString())
            val afterRollover = awaitActiveNotifications(manager, expectedCount = 0) {
                it.tag?.startsWith(AndroidBudgetAlertNotifier.NOTIFICATION_TAG_PREFIX) == true
            }
            assertEquals(0, afterRollover.size)

            // 3. Concurrent inserts & deletes must never leave stale OS alert when final Room level is NORMAL
            realRepo.deleteTransaction(txNear.id)
            realRepo.deleteTransaction(txOver.id)
            val concurrentTxIds = (1..4).map { idx ->
                async {
                    realRepo.insertManualTransaction(
                        manualExpense(300_000L, now + idx, ExpenseCategory.FOOD_DINING, "Concurrent $idx"),
                    ).id
                }
            }.awaitAll()
            concurrentTxIds.map { id -> async { realRepo.deleteTransaction(id) } }.awaitAll()

            assertEquals(
                BudgetAlertLevel.NORMAL,
                database.monthlyBudgetDao().find(LedgerType.LIVE, currentMonthStr, ExpenseCategory.FOOD_DINING)?.alertLevel,
            )
            val remainingTagged = awaitActiveNotifications(manager, expectedCount = 0) {
                it.tag?.startsWith(AndroidBudgetAlertNotifier.NOTIFICATION_TAG_PREFIX) == true
            }
            assertEquals(0, remainingTagged.size)
        } finally {
            realNotifier.cancelForCategory(currentMonthStr, ExpenseCategory.FOOD_DINING)
            realNotifier.cancelForCategory(prevMonthStr, ExpenseCategory.FOOD_DINING)
        }
    }

    @Test
    fun delayedExpenseUsesTransactionMonthAndMissingDateUsesReceiptMonth() = runBlocking {
        val month = PeriodBoundsCalculator.currentVietnamYearMonth()
        val start = month.atDay(1).atStartOfDay(PeriodBoundsCalculator.VIETNAM_ZONE)
        val previous = month.minusMonths(1).toString()
        val category = ExpenseCategory.FOOD_DINING
        val live = LedgerType.LIVE
        val budgets = database.monthlyBudgetDao()
        budgets.upsert(
            MonthlyBudgetEntity(
                live, previous, category, 100_000, BudgetAlertLevel.NORMAL,
            ),
        )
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

    private suspend fun awaitActiveNotifications(
        manager: NotificationManager,
        expectedCount: Int,
        timeoutMs: Long = 2_000L,
        predicate: (android.service.notification.StatusBarNotification) -> Boolean,
    ): List<android.service.notification.StatusBarNotification> {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val matched = manager.activeNotifications.filter(predicate)
            if (matched.size == expectedCount || System.currentTimeMillis() >= deadline) {
                return matched
            }
            delay(25L)
        }
    }

    private fun manualExpense(
        amountVnd: Long,
        occurredAt: Long,
        category: ExpenseCategory,
        description: String,
        ledger: LedgerType = LedgerType.LIVE,
    ) = Transaction(
        ledger = ledger,
        origin = TransactionOrigin.MANUAL,
        sourceId = null,
        eventFingerprint = null,
        direction = TransactionDirection.EXPENSE,
        amountVnd = amountVnd,
        occurredAt = occurredAt,
        description = description,
        merchantKey = null,
        category = category,
        categorySource = if (category == ExpenseCategory.UNCATEGORIZED) {
            CategorySource.UNCLASSIFIED
        } else {
            CategorySource.MANUAL
        },
    )
}
