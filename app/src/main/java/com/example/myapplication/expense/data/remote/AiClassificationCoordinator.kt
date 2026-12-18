package com.example.myapplication.expense.data.remote

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.PostIngestionHook
import com.example.myapplication.expense.data.service.NotificationTextSanitizer
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bounded background AI classification coordinator (FR-006, SC-003, SC-005).
 *
 * Guarantees:
 * - Never sends DEMO transactions or INCOME transactions.
 * - Never sends when AI toggle is OFF or description fails safety check.
 * - Re-checks AI toggle and sessionVersion both before sending and before applying result.
 * - Applies category conditionally only if transaction still exists, is UNCATEGORIZED, and editVersion matches.
 * - Does not retry failed/offline requests automatically (plan.md).
 */
@Singleton
class AiClassificationCoordinator @Inject constructor(
    private val settingsStore: ExpenseSettingsStore,
    private val repository: ExpenseRepository,
    private val apiService: ClassifyApiService,
    private val geminiDirectService: GeminiDirectService,
) : PostIngestionHook {

    constructor(
        settingsStore: ExpenseSettingsStore,
        repository: ExpenseRepository,
        apiService: ClassifyApiService,
    ) : this(
        settingsStore = settingsStore,
        repository = repository,
        apiService = apiService,
        geminiDirectService = NoOpGeminiDirectService,
    )

    private data class ClassificationJob(
        val transactionId: String,
        val ledger: LedgerType,
        val sanitizedDescription: String,
        val expectedEditVersion: Int,
        val capturedSessionVersion: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<ClassificationJob>(
        capacity = MAX_QUEUE_SIZE,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    private val _pendingTransactionIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingTransactionIds: StateFlow<Set<String>> = _pendingTransactionIds.asStateFlow()

    init {
        scope.launch {
            for (job in queue) {
                executeJob(job)
            }
        }
    }

    override fun onTransactionIngested(transaction: Transaction) {
        enqueueIfEligible(transaction)
    }

    fun enqueueIfEligible(transaction: Transaction): Boolean {
        val job = buildEligibleJob(transaction) ?: return false
        return queue.trySend(job).isSuccess
    }

    /**
     * Exposed for deterministic unit testing of toggle/session/timeout/late-reply edge cases.
     */
    suspend fun classifySingleNow(transaction: Transaction): Boolean {
        val job = buildEligibleJob(transaction) ?: return false
        return executeJob(job)
    }

    private fun buildEligibleJob(transaction: Transaction): ClassificationJob? {
        if (transaction.ledger != LedgerType.LIVE) return null
        if (transaction.direction != TransactionDirection.EXPENSE) return null
        if (transaction.category != ExpenseCategory.UNCATEGORIZED) return null

        val settings = settingsStore.currentAiSettings()
        if (!settings.enabled) return null

        val sanitized = NotificationTextSanitizer.sanitizeDescription(transaction.description)
        if (!NotificationTextSanitizer.isSafeForAiClassification(sanitized)) return null

        return ClassificationJob(
            transactionId = transaction.id,
            ledger = transaction.ledger,
            sanitizedDescription = sanitized,
            expectedEditVersion = transaction.editVersion,
            capturedSessionVersion = settings.sessionVersion,
        )
    }

    private suspend fun executeJob(job: ClassificationJob): Boolean {
        // Re-verify before network send (FR-006).
        val beforeSend = settingsStore.currentAiSettings()
        if (!beforeSend.enabled || beforeSend.sessionVersion != job.capturedSessionVersion) {
            return false
        }

        _pendingTransactionIds.update { it + job.transactionId }
        return try {
            val apiKey = settingsStore.currentGeminiApiKey()?.takeIf { it.isNotBlank() }
            val resolvedCategory = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                runCatching {
                    if (apiKey != null) {
                        geminiDirectService.classifyExpense(
                            apiKey = apiKey,
                            sanitizedDescription = job.sanitizedDescription,
                        )
                    } else {
                        val response = apiService.classify(ClassifyRequestDto(description = job.sanitizedDescription))
                        ExpenseCategory.fromApiName(response.category)
                    }
                }.getOrNull()
            } ?: return false

            // Re-verify after network reply (invalidates in-flight results if AI was toggled off/on).
            val afterReply = settingsStore.currentAiSettings()
            if (!afterReply.enabled || afterReply.sessionVersion != job.capturedSessionVersion) {
                return false
            }

            if (!resolvedCategory.isDefinedExpense) return false

            repository.applyAiClassificationIfUnchanged(
                transactionId = job.transactionId,
                ledger = job.ledger,
                category = resolvedCategory,
                expectedEditVersion = job.expectedEditVersion,
            )
        } finally {
            _pendingTransactionIds.update { it - job.transactionId }
        }
    }

    companion object {
        const val MAX_QUEUE_SIZE = 32
        const val REQUEST_TIMEOUT_MS = 5_000L
    }
}
