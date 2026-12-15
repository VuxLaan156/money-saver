package com.example.myapplication.expense.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.data.service.DemoNotificationSimulator
import com.example.myapplication.expense.data.service.DemoSampleKind
import com.example.myapplication.expense.domain.model.LedgerType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DemoSimulatorUiState(
    val isDemoActive: Boolean = false,
    val lastStatusMessage: String? = null,
)

@HiltViewModel
class DemoSimulatorViewModel @Inject constructor(
    private val simulator: DemoNotificationSimulator,
    settingsStore: ExpenseSettingsStore,
) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<DemoSimulatorUiState> = combine(
        settingsStore.activeLedger,
        statusMessage,
    ) { ledger, message ->
        DemoSimulatorUiState(
            isDemoActive = ledger == LedgerType.DEMO,
            lastStatusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DemoSimulatorUiState(
            isDemoActive = settingsStore.currentLedger() == LedgerType.DEMO,
        ),
    )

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

    fun resetDemo() {
        viewModelScope.launch {
            simulator.resetDemoData()
            statusMessage.value = "Đã đặt lại toàn bộ dữ liệu sổ DEMO."
        }
    }
}
