package com.example.myapplication.expense.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode(val labelVi: String) {
    LIGHT("Chế độ sáng"),
    DARK("Chế độ tối"),
    SYSTEM("Theo hệ thống"),
}

interface UiPreferencesStore {
    val themeMode: StateFlow<AppThemeMode>
    val hideAmounts: StateFlow<Boolean>
    val dailyReportEnabled: StateFlow<Boolean>

    fun setThemeMode(mode: AppThemeMode)
    fun setHideAmounts(hidden: Boolean)
    fun toggleHideAmounts()
    fun setDailyReportEnabled(enabled: Boolean)
}

class SharedPrefsUiPreferencesStore(
    context: Context,
) : UiPreferencesStore {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(SharedPrefsExpenseSettingsStore.PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readThemeMode())
    private val _hideAmounts = MutableStateFlow(prefs.getBoolean(KEY_HIDE_AMOUNTS, false))
    private val _dailyReportEnabled = MutableStateFlow(prefs.getBoolean(KEY_DAILY_REPORT_ENABLED, true))

    override val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()
    override val hideAmounts: StateFlow<Boolean> = _hideAmounts.asStateFlow()
    override val dailyReportEnabled: StateFlow<Boolean> = _dailyReportEnabled.asStateFlow()

    @Synchronized
    override fun setThemeMode(mode: AppThemeMode) {
        if (_themeMode.value == mode) return
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    @Synchronized
    override fun setHideAmounts(hidden: Boolean) {
        if (_hideAmounts.value == hidden) return
        prefs.edit().putBoolean(KEY_HIDE_AMOUNTS, hidden).apply()
        _hideAmounts.value = hidden
    }

    @Synchronized
    override fun toggleHideAmounts() {
        setHideAmounts(!_hideAmounts.value)
    }

    @Synchronized
    override fun setDailyReportEnabled(enabled: Boolean) {
        if (_dailyReportEnabled.value == enabled) return
        prefs.edit().putBoolean(KEY_DAILY_REPORT_ENABLED, enabled).apply()
        _dailyReportEnabled.value = enabled
    }

    private fun readThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.SYSTEM.name) }
            .getOrDefault(AppThemeMode.SYSTEM)
    }

    companion object {
        private const val KEY_THEME_MODE = "ui_theme_mode"
        private const val KEY_HIDE_AMOUNTS = "ui_hide_amounts"
        private const val KEY_DAILY_REPORT_ENABLED = "ui_daily_report_enabled"
    }
}
