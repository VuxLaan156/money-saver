package com.example.myapplication.expense.data.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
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
    lateinit var listenerHandler: BankNotificationListenerHandler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val key = sbn.key ?: "${sbn.packageName}|${sbn.id}|${sbn.postTime}"

        serviceScope.launch {
            runCatching {
                listenerHandler.handleNotification(
                    packageName = sbn.packageName,
                    notificationKey = key,
                    postedAtEpochMs = sbn.postTime,
                    readPayload = {
                        val extras = sbn.notification?.extras ?: return@handleNotification null
                        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                        title to (bigText ?: shortText).orEmpty()
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
