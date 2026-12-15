package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSource
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionOrigin
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure testable handler for BankNotificationService (FR-001, Constitution I, A2).
 * Enforces permission and allowlist checks BEFORE invoking readPayload().
 */
@Singleton
class BankNotificationListenerHandler(
    private val permissionChecker: NotificationPermissionChecker,
    private val ingestionPipeline: NotificationIngestionPipeline,
    private val verifiedSourceLookup: (String) -> SupportedSource? = SupportedSources::findVerifiedByPackage,
    private val feedbackNotifier: TransactionFeedbackNotifier = NoOpTransactionFeedbackNotifier,
) {
    @Inject
    constructor(
        permissionChecker: NotificationPermissionChecker,
        ingestionPipeline: NotificationIngestionPipeline,
        feedbackNotifier: TransactionFeedbackNotifier,
    ) : this(
        permissionChecker = permissionChecker,
        ingestionPipeline = ingestionPipeline,
        verifiedSourceLookup = SupportedSources::findVerifiedByPackage,
        feedbackNotifier = feedbackNotifier,
    )

    suspend fun handleNotification(
        packageName: String?,
        notificationKey: String,
        postedAtEpochMs: Long,
        readPayload: () -> Pair<String, String>?,
    ): IngestionResult {
        if (!permissionChecker.isNotificationListenerEnabled()) {
            return IngestionResult.Ignored
        }
        val pkg = packageName ?: return IngestionResult.Ignored
        // Constitution I: verify allowlist BEFORE inspecting notification extras.
        if (verifiedSourceLookup(pkg) == null) {
            return IngestionResult.Ignored
        }

        val (title, body) = readPayload() ?: return IngestionResult.Ignored
        if (title.isBlank() && body.isBlank()) {
            return IngestionResult.Ignored
        }

        val envelope = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = pkg,
            notificationKey = notificationKey,
            postedAtEpochMs = postedAtEpochMs,
            title = title,
            text = body,
        )
        val result = ingestionPipeline.process(envelope)
        if (result is IngestionResult.Inserted) {
            feedbackNotifier.notifyTransactionRecorded(result.transaction)
        }
        return result
    }
}
