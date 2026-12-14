package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionOrigin
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

enum class DemoSampleKind(val labelVi: String) {
    EXPENSE("Mẫu chi tiêu (45.000 ₫)"),
    INCOME("Mẫu thu nhập (200.000 ₫)"),
    INVALID("Mẫu không hợp lệ (OTP / Số dư)"),
}

/**
 * Generates synthetic offline notifications into the isolated DEMO ledger
 * using the exact same NotificationIngestionPipeline as live notifications (FR-008, Constitution III).
 */
@Singleton
class DemoNotificationSimulator @Inject constructor(
    private val pipeline: NotificationIngestionPipeline,
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
) {
    private val sequence = AtomicLong(1L)

    fun enterDemoMode() {
        settingsStore.setActiveLedger(LedgerType.DEMO)
    }

    fun exitDemoMode() {
        settingsStore.setActiveLedger(LedgerType.LIVE)
    }

    suspend fun emitSample(
        kind: DemoSampleKind,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): IngestionResult {
        settingsStore.setActiveLedger(LedgerType.DEMO)
        val seq = sequence.getAndIncrement()
        val envelope = buildSyntheticEnvelope(kind, seq, nowEpochMs)
        return pipeline.process(envelope)
    }

    suspend fun resetDemoData() {
        repository.resetDemoLedger()
    }

    fun buildSyntheticEnvelope(
        kind: DemoSampleKind,
        seq: Long,
        nowEpochMs: Long,
    ): NotificationEnvelope = when (kind) {
        DemoSampleKind.EXPENSE -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "demo|vcb|expense|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "VCB Digibank (Demo)",
            text = "SD TK 9999000011 -45,000 VND. SD 1,000,000 VND. Ref DEMO.$seq. Highlands Coffee Demo",
        )
        DemoSampleKind.INCOME -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.TECHCOMBANK.packageName,
            notificationKey = "demo|tcb|income|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "Techcombank Mobile (Demo)",
            text = "Tai khoan 8888000022 + 200.000 VND. So du: 1.200.000 VND. Noi dung: Gia dinh chuyen tien demo",
        )
        DemoSampleKind.INVALID -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.MOMO.packageName,
            notificationKey = "demo|momo|invalid|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "Bảo mật MoMo (Demo)",
            text = "Mã OTP xác thực của bạn là 123456. Số dư ví: 500.000đ",
        )
    }
}
