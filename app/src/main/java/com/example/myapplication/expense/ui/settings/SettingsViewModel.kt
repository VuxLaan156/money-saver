package com.example.myapplication.expense.ui.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.AppThemeMode
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.service.BudgetAlertNotifier
import com.example.myapplication.expense.data.service.DailyReportScheduler
import com.example.myapplication.expense.data.service.ListenerDiagnostic
import com.example.myapplication.expense.data.service.NotificationListenerRuntimeState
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
    val notificationListenerConnected: Boolean = false,
    val lastListenerDiagnostic: ListenerDiagnostic? = null,
    val canPostBudgetAlerts: Boolean = true,
    val aiSettings: AiSettings = AiSettings(),
    val activeLedger: LedgerType = LedgerType.LIVE,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val hideAmounts: Boolean = false,
    val dailyReportEnabled: Boolean = true,
    val supportedSources: List<SupportedSource> = SupportedSources.all,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val permissionChecker: NotificationPermissionChecker,
    private val budgetAlertNotifier: BudgetAlertNotifier,
    private val dailyReportScheduler: DailyReportScheduler,
    private val settingsStore: ExpenseSettingsStore,
    private val uiPreferencesStore: UiPreferencesStore,
) : ViewModel() {

    private val permissionGranted = MutableStateFlow(
        permissionChecker.isNotificationListenerEnabled(),
    )
    private val postAlertsGranted = MutableStateFlow(
        budgetAlertNotifier.hasPostNotificationPermission(),
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(
            permissionGranted,
            NotificationListenerRuntimeState.connected,
            NotificationListenerRuntimeState.lastDiagnostic,
        ) { granted, connected, diagnostic -> Triple(granted, connected, diagnostic) },
        postAlertsGranted,
        settingsStore.aiSettings,
        settingsStore.activeLedger,
        combine(
            uiPreferencesStore.themeMode,
            uiPreferencesStore.hideAmounts,
            uiPreferencesStore.dailyReportEnabled,
        ) { theme, hide, dailyReport -> Triple(theme, hide, dailyReport) },
    ) { (listenerGranted, listenerConnected, diagnostic), postGranted, ai, ledger, (theme, hide, dailyReport) ->
        SettingsUiState(
            notificationPermissionGranted = listenerGranted,
            notificationListenerConnected = listenerConnected,
            lastListenerDiagnostic = diagnostic,
            canPostBudgetAlerts = postGranted,
            aiSettings = ai,
            activeLedger = ledger,
            themeMode = theme,
            hideAmounts = hide,
            dailyReportEnabled = dailyReport,
            supportedSources = SupportedSources.all,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(
            notificationPermissionGranted = permissionGranted.value,
            notificationListenerConnected = NotificationListenerRuntimeState.connected.value,
            lastListenerDiagnostic = NotificationListenerRuntimeState.lastDiagnostic.value,
            canPostBudgetAlerts = postAlertsGranted.value,
            aiSettings = settingsStore.currentAiSettings(),
            activeLedger = settingsStore.currentLedger(),
            themeMode = uiPreferencesStore.themeMode.value,
            hideAmounts = uiPreferencesStore.hideAmounts.value,
            dailyReportEnabled = uiPreferencesStore.dailyReportEnabled.value,
        ),
    )

    fun refreshPermissionStatus() {
        permissionGranted.value = permissionChecker.isNotificationListenerEnabled()
        postAlertsGranted.value = budgetAlertNotifier.hasPostNotificationPermission()
    }

    fun buildPermissionSettingsIntent(): Intent =
        permissionChecker.createNotificationListenerSettingsIntent()

    fun setAiEnabled(enabled: Boolean) {
        settingsStore.setAiEnabled(enabled)
    }

    fun setGeminiApiKey(apiKey: String?) {
        settingsStore.setGeminiApiKey(apiKey)
    }

    fun setThemeMode(mode: AppThemeMode) {
        uiPreferencesStore.setThemeMode(mode)
    }

    fun setHideAmounts(hidden: Boolean) {
        uiPreferencesStore.setHideAmounts(hidden)
    }

    fun setDailyReportEnabled(enabled: Boolean) {
        uiPreferencesStore.setDailyReportEnabled(enabled)
        if (enabled) {
            dailyReportScheduler.scheduleNextReport()
        } else {
            dailyReportScheduler.cancelScheduledReport()
        }
    }

    fun setActiveLedger(ledger: LedgerType) {
        settingsStore.setActiveLedger(ledger)
    }
}
