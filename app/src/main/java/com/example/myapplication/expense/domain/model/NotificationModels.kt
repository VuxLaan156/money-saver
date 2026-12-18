package com.example.myapplication.expense.domain.model

data class NotificationEnvelope(
    val ledger: LedgerType,
    val origin: TransactionOrigin,
    val packageName: String,
    val notificationKey: String,
    val postedAtEpochMs: Long,
    val title: String,
    val text: String,
)

data class ParsedNotification(
    val sourceId: String,
    val direction: TransactionDirection,
    val amountVnd: Long,
    val occurredAt: Long,
    val sanitizedDescription: String,
    val merchantKey: String?,
    val eventFingerprint: String,
)

data class AiSettings(
    val enabled: Boolean = false,
    val sessionVersion: Long = 0L,
    val hasGeminiApiKey: Boolean = false,
)
