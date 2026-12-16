package com.example.myapplication.expense.data.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.domain.model.SupportedSources
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ListenerEventOutcome(val labelVi: String) {
    INSERTED("Đã ghi nhận"),
    DUPLICATE("Trùng lặp"),
    IGNORED_FORMAT("Bỏ qua định dạng"),
}

/**
 * Privacy-safe metadata about the latest allowlisted notification event (Constitution I).
 * Never stores notification text, amounts, account numbers, or personal data.
 */
data class ListenerDiagnostic(
    val sourceDisplayName: String,
    val outcome: ListenerEventOutcome,
    val timestampMs: Long,
)

object NotificationListenerRuntimeState {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _lastDiagnostic = MutableStateFlow<ListenerDiagnostic?>(null)
    val lastDiagnostic: StateFlow<ListenerDiagnostic?> = _lastDiagnostic.asStateFlow()

    fun setConnected(isConnected: Boolean) {
        _connected.value = isConnected
    }

    fun recordEvent(
        sourceDisplayName: String,
        outcome: ListenerEventOutcome,
        timestampMs: Long,
    ) {
        _lastDiagnostic.value = ListenerDiagnostic(
            sourceDisplayName = sourceDisplayName,
            outcome = outcome,
            timestampMs = timestampMs,
        )
    }
}

/**
 * Captures financial notifications strictly from verified allowlisted sources (FR-001).
 * Constitution I: checks allowlist & permission before reading extras, and never logs payload content.
 */
@AndroidEntryPoint
class BankNotificationService : NotificationListenerService() {

    @Inject
    lateinit var listenerHandler: BankNotificationListenerHandler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationListenerRuntimeState.setConnected(true)
    }

    override fun onListenerDisconnected() {
        NotificationListenerRuntimeState.setConnected(false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        NotificationListenerRuntimeState.setConnected(true)
        val packageName = sbn.packageName ?: return
        val verifiedSource = SupportedSources.findVerifiedByPackage(packageName) ?: return
        val key = sbn.key ?: "$packageName|${sbn.id}|${sbn.postTime}"
        val postTime = sbn.postTime

        val extractedPayload = runCatching {
            val extras = sbn.notification?.extras ?: return@runCatching null
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?.toString()
                ?.takeIf { it.isNotBlank() }
            val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
                ?.takeIf { it.isNotEmpty() }
                ?.joinToString("\n")
            val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)
                ?.toString()
                ?.takeIf { it.isNotBlank() }
            val body = bigText ?: textLines ?: shortText ?: ""
            title to body
        }.getOrNull()

        serviceScope.launch {
            runCatching {
                val result = listenerHandler.handleNotification(
                    packageName = packageName,
                    notificationKey = key,
                    postedAtEpochMs = postTime,
                    readPayload = { extractedPayload },
                )
                val outcome = when (result) {
                    is IngestionResult.Inserted -> ListenerEventOutcome.INSERTED
                    IngestionResult.Duplicate -> ListenerEventOutcome.DUPLICATE
                    IngestionResult.Ignored -> ListenerEventOutcome.IGNORED_FORMAT
                }
                NotificationListenerRuntimeState.recordEvent(
                    sourceDisplayName = verifiedSource.displayName,
                    outcome = outcome,
                    timestampMs = System.currentTimeMillis(),
                )
            }
        }
    }

    override fun onDestroy() {
        NotificationListenerRuntimeState.setConnected(false)
        serviceScope.cancel()
        super.onDestroy()
    }
}
