package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionOrigin
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

enum class DemoSampleKind(val labelVi: String) {
    EXPENSE("Mẫu chi tiêu (45.000 ₫)"),
    INCOME("Mẫu thu nhập (200.000 ₫)"),
    INVALID("Mẫu không hợp lệ (OTP / Số dư)"),
}

enum class DemoMerchantPreset(val labelVi: String) {
    HIGHLANDS_COFFEE("Highlands Coffee · -45.000 ₫"),
    GRAB("Grab · -38.000 ₫"),
    SHOPEE("Shopee · -320.000 ₫"),
    WINMART("WinMart · -230.000 ₫"),
    TUITION("Học phí · -1.200.000 ₫"),
    ELECTRICITY("Tiền điện · -280.000 ₫"),
    RENT("Tiền trọ · -2.500.000 ₫"),
    FAMILY_TRANSFER("Gia đình gửi tiền · +4.500.000 ₫"),
    PART_TIME_SALARY("Lương làm thêm · +3.000.000 ₫"),
}

data class DemoDatasetResult(
    val insertedCount: Int,
    val budgetCount: Int,
)

/**
 * Generates synthetic offline notifications into the isolated DEMO ledger
 * using the exact same NotificationIngestionPipeline as live notifications (FR-008, Constitution III).
 */
@Singleton
class DemoNotificationSimulator @Inject constructor(
    private val pipeline: NotificationIngestionPipeline,
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    private val feedbackNotifier: TransactionFeedbackNotifier = NoOpTransactionFeedbackNotifier,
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

    suspend fun emitPreset(
        preset: DemoMerchantPreset,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): IngestionResult {
        settingsStore.setActiveLedger(LedgerType.DEMO)
        val seq = sequence.getAndIncrement()
        val envelope = buildPresetEnvelope(preset, seq, nowEpochMs)
        return pipeline.process(envelope)
    }

    suspend fun resetDemoData() {
        repository.resetDemoLedger()
    }

    /**
     * Step 1 for demo recording: emits a simulated bank alert (-30.000đ Cơm tấm Sài Gòn),
     * waits briefly, then records via the pipeline and posts Money Saver's categorized notification.
     */
    suspend fun simulateCategorizedTransferVideoStep(
        nowEpochMs: Long = System.currentTimeMillis(),
        bankPreviewDelayMs: Long = 1_200L,
    ): IngestionResult {
        settingsStore.setActiveLedger(LedgerType.DEMO)
        val seq = sequence.getAndIncrement()
        val body = "SD TK 9999000011 -30,000 VND. SD 2,170,000 VND. Ref DEMO.$seq. Cơm tấm Sài Gòn"
        feedbackNotifier.postSimulatedBankNotification("VCB Digibank (Demo)", body)
        if (bankPreviewDelayMs > 0L) delay(bankPreviewDelayMs)
        val envelope = NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "demo|video|cat|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "VCB Digibank (Demo)",
            text = body,
        )
        val result = pipeline.process(envelope)
        if (result is IngestionResult.Inserted) {
            feedbackNotifier.notifyTransactionRecorded(result.transaction)
        }
        return result
    }

    /**
     * Step 2 & 3 for demo recording: emits a simulated bank alert for an unknown local shop ("Tiệm cô Lan").
     * - First time: Money Saver saves as UNCATEGORIZED and posts an interactive notification with quick-pick actions.
     * - After the user picks a category (from notification or app), next occurrence auto-categorizes via MEMORY.
     */
    suspend fun simulateLocalShopTransferVideoStep(
        nowEpochMs: Long = System.currentTimeMillis(),
        bankPreviewDelayMs: Long = 1_200L,
    ): IngestionResult {
        settingsStore.setActiveLedger(LedgerType.DEMO)
        val seq = sequence.getAndIncrement()
        val body = "SD TK 9999000011 -35,000 VND. SD 2,135,000 VND. Ref DEMO.$seq. Tiệm cô Lan"
        feedbackNotifier.postSimulatedBankNotification("VCB Digibank (Demo)", body)
        if (bankPreviewDelayMs > 0L) delay(bankPreviewDelayMs)
        val envelope = NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "demo|video|local|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "VCB Digibank (Demo)",
            text = body,
        )
        val result = pipeline.process(envelope)
        if (result is IngestionResult.Inserted) {
            feedbackNotifier.notifyTransactionRecorded(result.transaction)
        }
        return result
    }

    /**
     * Generates a realistic current-month student dataset distributed across days 1..today,
     * covering income, expenses across all categories, uncategorized items, and monthly budgets
     * with Normal, Near-limit (85%), Limit Reached (100%), and Over-budget (110%) states.
     */
    suspend fun generateMonthlySampleDataset(
        nowEpochMs: Long = System.currentTimeMillis(),
    ): DemoDatasetResult {
        settingsStore.setActiveLedger(LedgerType.DEMO)
        repository.resetDemoLedger()

        val zonedNow = Instant.ofEpochMilli(nowEpochMs).atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
        val today = zonedNow.toLocalDate()
        val yearMonth = PeriodBoundsCalculator.currentVietnamYearMonth(nowEpochMs)
        val currentDay = today.dayOfMonth

        fun epochOnMonthDay(targetRatio: Double, hour: Int, minute: Int): Long {
            val maxDay = currentDay.coerceAtLeast(1)
            val chosenDay = (1 + ((maxDay - 1) * targetRatio).toInt()).coerceIn(1, maxDay)
            val date = yearMonth.atDay(chosenDay)
            val candidateMs = date.atTime(LocalTime.of(hour, minute))
                .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
                .toInstant()
                .toEpochMilli()
            return candidateMs.coerceAtMost(nowEpochMs)
        }

        val entries = listOf(
            // Income (Total 7.500.000 ₫)
            Triple(0.02, 8 to 15, buildPresetEnvelope(DemoMerchantPreset.FAMILY_TRANSFER, sequence.getAndIncrement(), 0L)),
            Triple(0.35, 17 to 30, buildPresetEnvelope(DemoMerchantPreset.PART_TIME_SALARY, sequence.getAndIncrement(), 0L)),

            // Utilities (Total 2.780.000 ₫ / Budget 3.500.000 ₫ -> 79% Bình thường)
            Triple(0.05, 9 to 10, buildPresetEnvelope(DemoMerchantPreset.RENT, sequence.getAndIncrement(), 0L)),
            Triple(0.55, 19 to 20, buildPresetEnvelope(DemoMerchantPreset.ELECTRICITY, sequence.getAndIncrement(), 0L)),

            // Study (Total 1.350.000 ₫ / Budget 2.000.000 ₫ -> 67.5% Bình thường)
            Triple(0.12, 10 to 0, buildPresetEnvelope(DemoMerchantPreset.TUITION, sequence.getAndIncrement(), 0L)),
            Triple(
                0.60,
                14 to 25,
                vcbExpenseEnvelope("Nhà sách Fahasa", "150,000", sequence.getAndIncrement(), 0L),
            ),

            // Food & Dining (Total 1.700.000 ₫ / Budget 2.000.000 ₫ -> 85% Sắp chạm hạn mức)
            Triple(0.18, 8 to 30, buildPresetEnvelope(DemoMerchantPreset.HIGHLANDS_COFFEE, sequence.getAndIncrement(), 0L)),
            Triple(0.24, 12 to 10, vcbExpenseEnvelope("Cơm tấm Sài Gòn", "55,000", sequence.getAndIncrement(), 0L)),
            Triple(0.38, 15 to 40, vcbExpenseEnvelope("Phúc Long Coffee", "65,000", sequence.getAndIncrement(), 0L)),
            Triple(0.48, 18 to 5, vcbExpenseEnvelope("Bánh mì Huỳnh Hoa", "60,000", sequence.getAndIncrement(), 0L)),
            Triple(0.64, 21 to 0, vcbExpenseEnvelope("Circle K", "45,000", sequence.getAndIncrement(), 0L)),
            Triple(0.74, 19 to 30, vcbExpenseEnvelope("Nhà hàng lẩu nướng", "420,000", sequence.getAndIncrement(), 0L)),
            Triple(0.82, 12 to 15, vcbExpenseEnvelope("Quán ăn sinh viên", "555,000", sequence.getAndIncrement(), 0L)),
            Triple(0.90, 11 to 45, vcbExpenseEnvelope("GrabFood", "400,000", sequence.getAndIncrement(), 0L)),
            Triple(0.96, 9 to 20, vcbExpenseEnvelope("Highlands Coffee", "55,000", sequence.getAndIncrement(), 0L)),

            // Transportation (Total 300.000 ₫ / Budget 300.000 ₫ -> 100% Đã chạm hạn mức)
            Triple(0.28, 7 to 45, buildPresetEnvelope(DemoMerchantPreset.GRAB, sequence.getAndIncrement(), 0L)),
            Triple(0.58, 18 to 15, vcbExpenseEnvelope("GrabCar", "162,000", sequence.getAndIncrement(), 0L)),
            Triple(0.86, 13 to 10, vcbExpenseEnvelope("Xanh SM", "100,000", sequence.getAndIncrement(), 0L)),

            // Shopping (Total 550.000 ₫ / Budget 500.000 ₫ -> 110% Vượt hạn mức)
            Triple(0.42, 20 to 40, buildPresetEnvelope(DemoMerchantPreset.SHOPEE, sequence.getAndIncrement(), 0L)),
            Triple(0.78, 17 to 10, buildPresetEnvelope(DemoMerchantPreset.WINMART, sequence.getAndIncrement(), 0L)),

            // Uncategorized (demonstrates category correction & uncategorized chart slice)
            Triple(0.93, 16 to 5, vcbExpenseEnvelope("Chuyển khoản bạn Nam", "120,000", sequence.getAndIncrement(), 0L)),
        )

        var inserted = 0
        for ((ratio, hm, baseEnvelope) in entries) {
            val timestamp = epochOnMonthDay(ratio, hm.first, hm.second)
            val result = pipeline.process(baseEnvelope.copy(postedAtEpochMs = timestamp))
            if (result is IngestionResult.Inserted) {
                inserted++
            }
        }

        val ymKey = yearMonth.toString()
        val budgets = listOf(
            ExpenseCategory.FOOD_DINING to 2_000_000L,
            ExpenseCategory.TRANSPORTATION to 300_000L,
            ExpenseCategory.SHOPPING to 500_000L,
            ExpenseCategory.STUDY to 2_000_000L,
            ExpenseCategory.UTILITIES to 3_500_000L,
        )
        for ((category, limit) in budgets) {
            repository.upsertMonthlyBudget(
                ledger = LedgerType.DEMO,
                yearMonth = ymKey,
                category = category,
                limitVnd = limit,
            )
        }

        return DemoDatasetResult(insertedCount = inserted, budgetCount = budgets.size)
    }

    fun buildPresetEnvelope(
        preset: DemoMerchantPreset,
        seq: Long,
        nowEpochMs: Long,
    ): NotificationEnvelope = when (preset) {
        DemoMerchantPreset.HIGHLANDS_COFFEE -> vcbExpenseEnvelope(
            description = "Highlands Coffee",
            formattedAmount = "45,000",
            seq = seq,
            nowEpochMs = nowEpochMs,
        )
        DemoMerchantPreset.GRAB -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.MB_BANK.packageName,
            notificationKey = "demo|mb|grab|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "MB Bank (Demo)",
            text = "TK 0909123456 -38,000 VND. SD 1,450,000 VND. Noi dung: GrabBike",
        )
        DemoMerchantPreset.SHOPEE -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.TECHCOMBANK.packageName,
            notificationKey = "demo|tcb|shopee|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "Techcombank Mobile (Demo)",
            text = "Tai khoan 8888000022 -320.000 VND. So du: 2.100.000 VND. Noi dung: Shopee",
        )
        DemoMerchantPreset.WINMART -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.MOMO.packageName,
            notificationKey = "demo|momo|winmart|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "MoMo (Demo)",
            text = "Bạn vừa thanh toán 230.000đ tại WinMart. Số dư ví: 870.000đ",
        )
        DemoMerchantPreset.TUITION -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.BIDV.packageName,
            notificationKey = "demo|bidv|tuition|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "BIDV SmartBanking (Demo)",
            text = "TK 3141000011 -1,200,000 VND. SD 3,800,000 VND. Noi dung: Học phí học kỳ",
        )
        DemoMerchantPreset.ELECTRICITY -> vcbExpenseEnvelope(
            description = "Tiền điện sinh hoạt",
            formattedAmount = "280,000",
            seq = seq,
            nowEpochMs = nowEpochMs,
        )
        DemoMerchantPreset.RENT -> vcbExpenseEnvelope(
            description = "Tiền trọ tháng này",
            formattedAmount = "2,500,000",
            seq = seq,
            nowEpochMs = nowEpochMs,
        )
        DemoMerchantPreset.FAMILY_TRANSFER -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.TECHCOMBANK.packageName,
            notificationKey = "demo|tcb|family|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "Techcombank Mobile (Demo)",
            text = "Tai khoan 8888000022 + 4.500.000 VND. So du: 5.500.000 VND. Noi dung: Gia đình gửi tiền",
        )
        DemoMerchantPreset.PART_TIME_SALARY -> NotificationEnvelope(
            ledger = LedgerType.DEMO,
            origin = TransactionOrigin.SIMULATED,
            packageName = SupportedSources.VIETCOMBANK.packageName,
            notificationKey = "demo|vcb|salary|$seq",
            postedAtEpochMs = nowEpochMs,
            title = "VCB Digibank (Demo)",
            text = "SD TK 9999000011 +3,000,000 VND. SD 6,200,000 VND. Ref DEMO.$seq. Lương làm thêm",
        )
    }

    private fun vcbExpenseEnvelope(
        description: String,
        formattedAmount: String,
        seq: Long,
        nowEpochMs: Long,
    ): NotificationEnvelope = NotificationEnvelope(
        ledger = LedgerType.DEMO,
        origin = TransactionOrigin.SIMULATED,
        packageName = SupportedSources.VIETCOMBANK.packageName,
        notificationKey = "demo|vcb|preset|$seq",
        postedAtEpochMs = nowEpochMs,
        title = "VCB Digibank (Demo)",
        text = "SD TK 9999000011 -$formattedAmount VND. SD 1,000,000 VND. Ref DEMO.$seq. $description",
    )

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
