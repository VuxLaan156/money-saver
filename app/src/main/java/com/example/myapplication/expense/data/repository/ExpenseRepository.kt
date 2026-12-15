package com.example.myapplication.expense.data.repository

import androidx.room.withTransaction
import com.example.myapplication.expense.data.local.ExpenseDatabase
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.dao.MerchantMappingDao
import com.example.myapplication.expense.data.local.dao.MonthlyBudgetDao
import com.example.myapplication.expense.data.local.dao.ProcessedNotificationEventDao
import com.example.myapplication.expense.data.local.dao.TransactionDao
import com.example.myapplication.expense.data.local.entity.MerchantMappingEntity
import com.example.myapplication.expense.data.local.entity.MonthlyBudgetEntity
import com.example.myapplication.expense.data.local.entity.ProcessedNotificationEventEntity
import com.example.myapplication.expense.data.local.toDomain
import com.example.myapplication.expense.data.local.toEntity
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import com.example.myapplication.expense.domain.usecase.BudgetNotificationAction
import com.example.myapplication.expense.domain.usecase.EvaluateMonthlyBudgetUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.YearMonth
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

    fun observeMonthlyBudgets(
        ledger: LedgerType,
        yearMonth: String,
    ): Flow<List<MonthlyBudget>>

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
    suspend fun upsertMonthlyBudget(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
        limitVnd: Long,
    ): MonthlyBudget

    suspend fun removeMonthlyBudget(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
    ): Boolean

    suspend fun syncBudgetNotificationsForCurrentMonth() = Unit

    suspend fun resetDemoLedger()
}

@Singleton
open class LocalExpenseRepository @Inject constructor(
    protected val database: ExpenseDatabase,
    protected val transactionDao: TransactionDao,
    protected val processedEventDao: ProcessedNotificationEventDao,
    protected val merchantMappingDao: MerchantMappingDao,
    protected val monthlyBudgetDao: MonthlyBudgetDao,
    protected val budgetEvaluator: EvaluateMonthlyBudgetUseCase,
    protected val budgetAlertNotifier: BudgetAlertNotifier,
) : ExpenseRepository {

    private val alertDispatchMutex = Mutex()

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

    override fun observeMonthlyBudgets(
        ledger: LedgerType,
        yearMonth: String,
    ): Flow<List<MonthlyBudget>> = monthlyBudgetDao
        .observeByLedgerAndMonth(ledger, yearMonth)
        .map { list -> list.map { it.toDomain() } }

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
            ),
        )
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        val inserted = database.withTransaction {
            val insertedRow = processedEventDao.insertIgnore(
                ProcessedNotificationEventEntity(
                    ledger = candidate.ledger,
                    sourceId = parsed.sourceId,
                    eventFingerprint = parsed.eventFingerprint,
                    processedAt = processedAt,
                ),
            )
            if (insertedRow == -1L) {
                false
            } else {
                transactionDao.insert(candidate.toEntity())
                if (candidate.direction == TransactionDirection.EXPENSE && candidate.category.isDefinedExpense) {
                    val ym = PeriodBoundsCalculator.yearMonthKeyForEpochMs(candidate.occurredAt)
                    recomputeAffectedBudgetsInTx(
                        ledger = candidate.ledger,
                        targets = setOf(ym to candidate.category),
                        outActions = pendingActions,
                    )
                }
                true
            }
        }
        dispatchBudgetActionsSafely(pendingActions)
        return if (inserted) IngestionResult.Inserted(candidate) else IngestionResult.Duplicate
    }

    override suspend fun insertManualTransaction(transaction: Transaction): Transaction {
        val normalized = normalizeDirectionAndCategory(transaction)
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        database.withTransaction {
            transactionDao.insert(normalized.toEntity())
            if (normalized.direction == TransactionDirection.EXPENSE && normalized.category.isDefinedExpense) {
                val ym = PeriodBoundsCalculator.yearMonthKeyForEpochMs(normalized.occurredAt)
                recomputeAffectedBudgetsInTx(
                    ledger = normalized.ledger,
                    targets = setOf(ym to normalized.category),
                    outActions = pendingActions,
                )
            }
        }
        dispatchBudgetActionsSafely(pendingActions)
        return normalized
    }

    override suspend fun updateManualTransaction(transaction: Transaction): Transaction {
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        val updated = database.withTransaction {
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
                    ),
                )
            }

            // Recompute both old and new (yearMonth, category) pairs atomically (BR-12, A9).
            val affected = linkedSetOf<Pair<String, ExpenseCategory>>()
            if (existing.direction == TransactionDirection.EXPENSE && existing.category.isDefinedExpense) {
                affected.add(PeriodBoundsCalculator.yearMonthKeyForEpochMs(existing.occurredAt) to existing.category)
            }
            if (normalized.direction == TransactionDirection.EXPENSE && normalized.category.isDefinedExpense) {
                affected.add(PeriodBoundsCalculator.yearMonthKeyForEpochMs(normalized.occurredAt) to normalized.category)
            }
            recomputeAffectedBudgetsInTx(
                ledger = normalized.ledger,
                targets = affected,
                outActions = pendingActions,
            )
            normalized
        }
        dispatchBudgetActionsSafely(pendingActions)
        return updated
    }

    override suspend fun applyAiClassificationIfUnchanged(
        transactionId: String,
        ledger: LedgerType,
        category: ExpenseCategory,
        expectedEditVersion: Int,
    ): Boolean {
        if (ledger != LedgerType.LIVE || !category.isDefinedExpense) return false
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        val applied = database.withTransaction {
            val existing = transactionDao.findById(transactionId) ?: return@withTransaction false
            val count = transactionDao.applyAiCategoryIfUnchanged(
                transactionId = transactionId,
                ledger = ledger,
                newCategory = category,
                categorySource = CategorySource.AI,
                expectedCurrentCategory = ExpenseCategory.UNCATEGORIZED,
                expectedEditVersion = expectedEditVersion,
            )
            if (count > 0) {
                val ym = PeriodBoundsCalculator.yearMonthKeyForEpochMs(existing.occurredAt)
                recomputeAffectedBudgetsInTx(
                    ledger = ledger,
                    targets = setOf(ym to category),
                    outActions = pendingActions,
                )
                true
            } else {
                false
            }
        }
        dispatchBudgetActionsSafely(pendingActions)
        return applied
    }

    override suspend fun deleteTransaction(id: String): Boolean {
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        val deleted = database.withTransaction {
            val existing = transactionDao.findById(id) ?: return@withTransaction false
            // Keep processed_notification_events entry intact so replayed notifications
            // do not recreate a user-deleted transaction (data-model.md).
            val removed = transactionDao.deleteById(id) > 0
            if (removed && existing.direction == TransactionDirection.EXPENSE && existing.category.isDefinedExpense) {
                val ym = PeriodBoundsCalculator.yearMonthKeyForEpochMs(existing.occurredAt)
                recomputeAffectedBudgetsInTx(
                    ledger = existing.ledger,
                    targets = setOf(ym to existing.category),
                    outActions = pendingActions,
                )
            }
            removed
        }
        dispatchBudgetActionsSafely(pendingActions)
        return deleted
    }

    override suspend fun upsertMonthlyBudget(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
        limitVnd: Long,
    ): MonthlyBudget {
        val ymParsed = YearMonth.parse(yearMonth)
        require(budgetEvaluator.isMonthEditable(ymParsed)) {
            "Chỉ cho phép đặt hạn mức cho tháng hiện tại và các tháng tương lai (BR-09)."
        }
        val pendingActions = mutableListOf<BudgetNotificationAction>()
        val saved = database.withTransaction {
            val existing = monthlyBudgetDao.find(ledger, yearMonth, category)
            val initialLevel = existing?.alertLevel ?: BudgetAlertLevel.NORMAL
            val baseBudget = MonthlyBudget(
                ledger = ledger,
                yearMonth = yearMonth,
                category = category,
                limitVnd = limitVnd,
                alertLevel = initialLevel,
            )
            monthlyBudgetDao.upsert(baseBudget.toEntity())
            recomputeAffectedBudgetsInTx(
                ledger = ledger,
                targets = setOf(yearMonth to category),
                outActions = pendingActions,
            )
            monthlyBudgetDao.find(ledger, yearMonth, category)!!.toDomain()
        }
        dispatchBudgetActionsSafely(pendingActions)
        return saved
    }

    override suspend fun removeMonthlyBudget(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
    ): Boolean {
        val removed = database.withTransaction {
            monthlyBudgetDao.delete(ledger, yearMonth, category) > 0
        }
        if (removed && ledger == LedgerType.LIVE) {
            alertDispatchMutex.withLock {
                val latest = monthlyBudgetDao.find(LedgerType.LIVE, yearMonth, category)
                if (latest == null) {
                    budgetAlertNotifier.cancelForCategory(yearMonth, category)
                }
            }
        }
        return removed
    }

    override suspend fun syncBudgetNotificationsForCurrentMonth() {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()
        alertDispatchMutex.withLock {
            budgetAlertNotifier.cancelStaleMonthAlerts(currentMonth)
        }
    }

    /**
     * Re-verifies the committed Room budget state under a mutex immediately before dispatching
     * OS notifications so concurrent edits/deletes never emit stale alerts (plan.md #7, T020).
     */
    private suspend fun dispatchBudgetActionsSafely(actions: List<BudgetNotificationAction>) {
        if (actions.isEmpty()) return
        alertDispatchMutex.withLock {
            val currentVietnamMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()
            budgetAlertNotifier.cancelStaleMonthAlerts(currentVietnamMonth)
            for (action in actions) {
                when (action) {
                    is BudgetNotificationAction.PostAlert -> {
                        if (action.yearMonth != currentVietnamMonth) {
                            budgetAlertNotifier.cancelForCategory(action.yearMonth, action.category)
                            continue
                        }
                        val latest = monthlyBudgetDao.find(LedgerType.LIVE, action.yearMonth, action.category)
                        if (latest == null || latest.alertLevel == BudgetAlertLevel.NORMAL) {
                            budgetAlertNotifier.cancelForCategory(action.yearMonth, action.category)
                        } else if (latest.alertLevel != action.alertLevel || latest.limitVnd != action.limitVnd) {
                            val latestSpent = computeCategorySpentInMonth(
                                ledger = LedgerType.LIVE,
                                yearMonth = action.yearMonth,
                                category = action.category,
                            )
                            val refreshedLevel = budgetEvaluator.computeAlertLevel(latestSpent, latest.limitVnd)
                            if (refreshedLevel == BudgetAlertLevel.NORMAL) {
                                budgetAlertNotifier.cancelForCategory(action.yearMonth, action.category)
                            } else {
                                budgetAlertNotifier.dispatch(
                                    BudgetNotificationAction.PostAlert(
                                        yearMonth = action.yearMonth,
                                        category = action.category,
                                        limitVnd = latest.limitVnd,
                                        spentVnd = latestSpent,
                                        alertLevel = refreshedLevel,
                                    ),
                                )
                            }
                        } else {
                            budgetAlertNotifier.dispatch(action)
                        }
                    }
                    is BudgetNotificationAction.CancelAlert -> {
                        val latest = monthlyBudgetDao.find(LedgerType.LIVE, action.yearMonth, action.category)
                        if (latest == null || latest.alertLevel == BudgetAlertLevel.NORMAL || action.yearMonth != currentVietnamMonth) {
                            budgetAlertNotifier.dispatch(action)
                        }
                    }
                }
            }
        }
    }

    private suspend fun computeCategorySpentInMonth(
        ledger: LedgerType,
        yearMonth: String,
        category: ExpenseCategory,
    ): Long {
        val range = PeriodBoundsCalculator.forMonth(YearMonth.parse(yearMonth))
        val amounts = transactionDao.listExpenseAmountsForCategoryInRange(
            ledger = ledger,
            category = category,
            startInclusiveUtcMs = range.startInclusiveUtcMs,
            endExclusiveUtcMs = range.endExclusiveUtcMs,
        )
        var spent = 0L
        for (amt in amounts) {
            spent = Math.addExact(spent, amt)
        }
        return spent
    }

    override suspend fun resetDemoLedger() {
        database.withTransaction {
            transactionDao.deleteAllByLedger(LedgerType.DEMO)
            processedEventDao.deleteAllByLedger(LedgerType.DEMO)
            merchantMappingDao.deleteAllByLedger(LedgerType.DEMO)
            monthlyBudgetDao.deleteAllByLedger(LedgerType.DEMO)
        }
    }

    private suspend fun recomputeAffectedBudgetsInTx(
        ledger: LedgerType,
        targets: Set<Pair<String, ExpenseCategory>>,
        outActions: MutableList<BudgetNotificationAction>,
    ) {
        if (targets.isEmpty()) return
        val currentVietnamMonth = PeriodBoundsCalculator.currentVietnamYearMonth().toString()

        for ((yearMonth, category) in targets) {
            val budgetEntity = monthlyBudgetDao.find(ledger, yearMonth, category) ?: continue
            val range = PeriodBoundsCalculator.forMonth(YearMonth.parse(yearMonth))
            val amounts = transactionDao.listExpenseAmountsForCategoryInRange(
                ledger = ledger,
                category = category,
                startInclusiveUtcMs = range.startInclusiveUtcMs,
                endExclusiveUtcMs = range.endExclusiveUtcMs,
            )
            var spent = 0L
            for (amt in amounts) {
                spent = Math.addExact(spent, amt)
            }
            val transition = budgetEvaluator.evaluateTransition(
                budget = budgetEntity.toDomain(),
                spentVnd = spent,
                currentVietnamYearMonth = currentVietnamMonth,
            )
            if (transition.newLevel != budgetEntity.alertLevel) {
                monthlyBudgetDao.updateAlertLevel(
                    ledger = ledger,
                    yearMonth = yearMonth,
                    category = category,
                    alertLevel = transition.newLevel,
                )
            }
            transition.notificationAction?.let(outActions::add)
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
}
