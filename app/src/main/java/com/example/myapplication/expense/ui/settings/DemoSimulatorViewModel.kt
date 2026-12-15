package com.example.myapplication.expense.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.service.DailyReportNotifier
import com.example.myapplication.expense.data.service.DemoMerchantPreset
import com.example.myapplication.expense.data.service.DemoNotificationSimulator
import com.example.myapplication.expense.data.service.DemoSampleKind
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.usecase.GenerateDailyFinancialReportUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DemoSimulatorUiState(
    val isDemoActive: Boolean = false,
    val isGenerating: Boolean = false,
    val canPostNotifications: Boolean = true,
    val lastStatusMessage: String? = null,
)

@HiltViewModel
class DemoSimulatorViewModel @Inject constructor(
    private val simulator: DemoNotificationSimulator,
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    private val reportUseCase: GenerateDailyFinancialReportUseCase,
    private val dailyReportNotifier: DailyReportNotifier,
) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)
    private val isGenerating = MutableStateFlow(false)
    private val canPost = MutableStateFlow(dailyReportNotifier.hasPostNotificationPermission())

    val uiState: StateFlow<DemoSimulatorUiState> = combine(
        settingsStore.activeLedger,
        isGenerating,
        canPost,
        statusMessage,
    ) { ledger, generating, postPerm, message ->
        DemoSimulatorUiState(
            isDemoActive = ledger == LedgerType.DEMO,
            isGenerating = generating,
            canPostNotifications = postPerm,
            lastStatusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DemoSimulatorUiState(
            isDemoActive = settingsStore.currentLedger() == LedgerType.DEMO,
            canPostNotifications = dailyReportNotifier.hasPostNotificationPermission(),
        ),
    )

    fun refreshNotificationPermission() {
        canPost.value = dailyReportNotifier.hasPostNotificationPermission()
    }

    fun toggleDemoMode(enable: Boolean) {
        if (enable) {
            simulator.enterDemoMode()
            statusMessage.value = "Đã chuyển sang sổ DEMO (ngoại tuyến, không gọi AI)."
        } else {
            simulator.exitDemoMode()
            statusMessage.value = "Đã quay lại sổ thật (LIVE)."
        }
    }

    fun emitSample(kind: DemoSampleKind) {
        viewModelScope.launch {
            val result = simulator.emitSample(kind)
            statusMessage.value = when (result) {
                is IngestionResult.Inserted -> "Đã ghi mẫu hợp lệ vào sổ DEMO: ${result.transaction.description}"
                IngestionResult.Duplicate -> "Mẫu trùng lặp, không tạo thêm bản ghi."
                IngestionResult.Ignored -> "Mẫu không hợp lệ đã bị bỏ qua (0 bản ghi mới)."
            }
        }
    }

    fun emitPreset(preset: DemoMerchantPreset) {
        viewModelScope.launch {
            val result = simulator.emitPreset(preset)
            statusMessage.value = when (result) {
                is IngestionResult.Inserted -> "Đã mô phỏng: ${result.transaction.description}"
                IngestionResult.Duplicate -> "Mẫu trùng lặp, không tạo thêm bản ghi."
                IngestionResult.Ignored -> "Mẫu không hợp lệ đã bị bỏ qua."
            }
        }
    }

    fun simulateCategorizedTransfer(onShowMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            statusMessage.value = "Đang mô phỏng thông báo chuyển khoản -30.000 ₫..."
            val result = simulator.simulateCategorizedTransferVideoStep()
            if (result is IngestionResult.Inserted) {
                val msg = "Đã gửi thông báo: -30.000 ₫ · Phân loại: ${result.transaction.category.displayNameVi}"
                statusMessage.value = msg
                onShowMessage(msg)
            }
        }
    }

    fun simulateLocalShopTransfer(onShowMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            statusMessage.value = "Đang mô phỏng chuyển khoản -35.000 ₫ (Tiệm cô Lan)..."
            val result = simulator.simulateLocalShopTransferVideoStep()
            if (result is IngestionResult.Inserted) {
                val tx = result.transaction
                val msg = if (tx.category == ExpenseCategory.UNCATEGORIZED) {
                    "Đã gửi thông báo chọn danh mục cho \"${tx.description}\" (kéo thanh thông báo xuống để chọn)."
                } else if (tx.categorySource == CategorySource.MEMORY) {
                    "Đã tự phân loại theo thói quen: ${tx.category.displayNameVi} (${tx.description})."
                } else {
                    "Đã ghi nhận: ${tx.category.displayNameVi} (${tx.description})."
                }
                statusMessage.value = msg
                onShowMessage(msg)
            }
        }
    }

    fun triggerDailyReportNow(onShowMessage: (String) -> Unit = {}) {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val ledger = settingsStore.currentLedger()
            val monthRange = PeriodBoundsCalculator.forMonth(
                PeriodBoundsCalculator.currentVietnamYearMonth(nowMs),
            )
            val txs = repository.observeTransactionsInRange(
                ledger = ledger,
                startInclusiveUtcMs = monthRange.startInclusiveUtcMs,
                endExclusiveUtcMs = monthRange.endExclusiveUtcMs,
            ).first()
            val budgets = repository.observeMonthlyBudgets(ledger, monthRange.yearMonthKey).first()
            val report = reportUseCase.generate(nowMs, txs, budgets)
            dailyReportNotifier.postReport(report)
            val msg = "Đã gửi thông báo báo cáo tài chính 21:00 (${report.notificationTitle})."
            statusMessage.value = msg
            onShowMessage(msg)
        }
    }

    fun generateMonthlySampleDataset(onComplete: (String) -> Unit = {}) {
        if (isGenerating.value) return
        isGenerating.value = true
        viewModelScope.launch {
            runCatching {
                simulator.generateMonthlySampleDataset()
            }.onSuccess { result ->
                val msg = "Đã tạo ${result.insertedCount} giao dịch và ${result.budgetCount} hạn mức mẫu cho sổ DEMO."
                statusMessage.value = msg
                onComplete(msg)
            }.onFailure {
                statusMessage.value = "Không thể tạo dữ liệu mẫu."
            }
            isGenerating.value = false
        }
    }

    fun resetDemo() {
        viewModelScope.launch {
            simulator.resetDemoData()
            statusMessage.value = "Đã đặt lại toàn bộ dữ liệu sổ DEMO."
        }
    }
}
