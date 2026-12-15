package com.example.myapplication.expense.data.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.myapplication.expense.data.repository.NotificationIngestionPipeline
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionOrigin
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Captures financial notifications strictly from verified allowlisted sources (FR-001).
 * Constitution I: checks allowlist & permission before reading extras, and never logs payload content.
 */
@AndroidEntryPoint
class BankNotificationService : NotificationListenerService() {

    @Inject
    lateinit var permissionChecker: NotificationPermissionChecker

    @Inject
    lateinit var ingestionPipeline: NotificationIngestionPipeline

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!permissionChecker.isNotificationListenerEnabled()) return

        val packageName = sbn.packageName ?: return
        // Constitution I: verify allowlist BEFORE inspecting notification extras.
        if (SupportedSources.findVerifiedByPackage(packageName) == null) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val body = (bigText ?: shortText).orEmpty()
        if (title.isBlank() && body.isBlank()) return

        val envelope = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = packageName,
            notificationKey = sbn.key ?: "${packageName}|${sbn.id}|${sbn.postTime}",
            postedAtEpochMs = sbn.postTime,
            title = title,
            text = body,
        )

        serviceScope.launch {
            runCatching { ingestionPipeline.process(envelope) }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
