package com.example.myapplication.expense.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.myapplication.expense.domain.model.AiSettings
import com.example.myapplication.expense.domain.model.LedgerType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

interface ExpenseSettingsStore {
    val aiSettings: Flow<AiSettings>
    val activeLedger: Flow<LedgerType>

    fun currentAiSettings(): AiSettings
    fun setAiEnabled(enabled: Boolean): AiSettings
    fun currentGeminiApiKey(): String? = null
    fun setGeminiApiKey(apiKey: String?): AiSettings = currentAiSettings()

    fun currentLedger(): LedgerType
    fun setActiveLedger(ledger: LedgerType)
}

class SharedPrefsExpenseSettingsStore(
    context: Context,
) : ExpenseSettingsStore {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val aiState = MutableStateFlow(readAiSettings())
    private val ledgerState = MutableStateFlow(readLedger())

    override val aiSettings: Flow<AiSettings> = aiState.asStateFlow()
    override val activeLedger: Flow<LedgerType> = ledgerState.asStateFlow()

    override fun currentAiSettings(): AiSettings = aiState.value

    @Synchronized
    override fun setAiEnabled(enabled: Boolean): AiSettings {
        val current = aiState.value
        if (current.enabled == enabled) return current
        val next = current.copy(
            enabled = enabled,
            sessionVersion = current.sessionVersion + 1L,
        )
        prefs.edit()
            .putBoolean(KEY_AI_ENABLED, next.enabled)
            .putLong(KEY_AI_SESSION_VERSION, next.sessionVersion)
            .apply()
        aiState.value = next
        return next
    }

    override fun currentGeminiApiKey(): String? =
        prefs.getString(KEY_GEMINI_API_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }

    @Synchronized
    override fun setGeminiApiKey(apiKey: String?): AiSettings {
        val cleaned = apiKey?.trim().orEmpty()
        val hasKey = cleaned.isNotEmpty()
        val current = aiState.value
        val nextEnabled = if (hasKey) true else false
        val next = AiSettings(
            enabled = nextEnabled,
            sessionVersion = current.sessionVersion + 1L,
            hasGeminiApiKey = hasKey,
        )
        prefs.edit().apply {
            if (hasKey) {
                putString(KEY_GEMINI_API_KEY, cleaned)
            } else {
                remove(KEY_GEMINI_API_KEY)
            }
            putBoolean(KEY_AI_ENABLED, next.enabled)
            putLong(KEY_AI_SESSION_VERSION, next.sessionVersion)
        }.apply()
        aiState.value = next
        return next
    }

    override fun currentLedger(): LedgerType = ledgerState.value

    @Synchronized
    override fun setActiveLedger(ledger: LedgerType) {
        if (ledgerState.value == ledger) return
        prefs.edit().putString(KEY_ACTIVE_LEDGER, ledger.name).apply()
        ledgerState.value = ledger
    }

    private fun readAiSettings(): AiSettings = AiSettings(
        enabled = prefs.getBoolean(KEY_AI_ENABLED, false),
        sessionVersion = prefs.getLong(KEY_AI_SESSION_VERSION, 0L),
        hasGeminiApiKey = !prefs.getString(KEY_GEMINI_API_KEY, null).isNullOrBlank(),
    )

    private fun readLedger(): LedgerType {
        val raw = prefs.getString(KEY_ACTIVE_LEDGER, LedgerType.LIVE.name)
        return runCatching { LedgerType.valueOf(raw ?: LedgerType.LIVE.name) }
            .getOrDefault(LedgerType.LIVE)
    }

    companion object {
        const val PREFS_NAME = "expense_settings"
        private const val KEY_AI_ENABLED = "ai_classification_enabled"
        private const val KEY_AI_SESSION_VERSION = "ai_session_version"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_ACTIVE_LEDGER = "active_ledger"
    }
}
