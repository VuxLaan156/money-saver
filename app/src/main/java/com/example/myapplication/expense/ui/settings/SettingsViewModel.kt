package com.example.myapplication.expense.ui.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.service.NotificationPermissionChecker
import com.example.myapplication.expense.domain.model.AiSettings
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.SupportedSource
import com.example.myapplication.expense.domain.model.SupportedSources
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SettingsUiState(
    val notificationPermissionGranted: Boolean = false,
    val aiSettings: AiSettings = AiSettings(),
    val activeLedger: LedgerType = LedgerType.LIVE,
    val supportedSources: List<SupportedSource> = SupportedSources.all,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val permissionChecker: NotificationPermissionChecker,
    private val settingsStore: ExpenseSettingsStore,
) : ViewModel() {

    private val permissionGranted = MutableStateFlow(
        permissionChecker.isNotificationListenerEnabled(),
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        permissionGranted,
        settingsStore.aiSettings,
        settingsStore.activeLedger,
    ) { granted, ai, ledger ->
        SettingsUiState(
            notificationPermissionGranted = granted,
            aiSettings = ai,
            activeLedger = ledger,
            supportedSources = SupportedSources.all,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            notificationPermissionGranted = permissionGranted.value,
            aiSettings = settingsStore.currentAiSettings(),
            activeLedger = settingsStore.currentLedger(),
        ),
    )

    fun refreshPermissionStatus() {
        permissionGranted.value = permissionChecker.isNotificationListenerEnabled()
    }

    fun buildPermissionSettingsIntent(): Intent =
        permissionChecker.createNotificationListenerSettingsIntent()

    fun setAiEnabled(enabled: Boolean) {
        settingsStore.setAiEnabled(enabled)
    }

    fun setActiveLedger(ledger: LedgerType) {
        settingsStore.setActiveLedger(ledger)
    }
}
