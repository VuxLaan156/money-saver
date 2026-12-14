package com.example.myapplication.expense.data.local.entity

import androidx.room.Entity
import com.example.myapplication.expense.domain.model.LedgerType

@Entity(
    tableName = "processed_notification_events",
    primaryKeys = ["ledger", "sourceId", "eventFingerprint"],
)
data class ProcessedNotificationEventEntity(
    val ledger: LedgerType,
    val sourceId: String,
    val eventFingerprint: String,
    val processedAt: Long,
)
