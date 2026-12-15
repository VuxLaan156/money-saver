package com.example.myapplication.expense.data.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.ExpenseCategory
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles one-tap category quick-selection buttons on Money Saver transaction notifications,
 * persists the manual category + personal merchant learning rule, and updates the notification.
 */
@AndroidEntryPoint
class TransactionCategoryActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: ExpenseRepository

    @Inject
    lateinit var feedbackNotifier: TransactionFeedbackNotifier

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ASSIGN_CATEGORY) return
        val transactionId = intent.getStringExtra(EXTRA_TRANSACTION_ID) ?: return
        val categoryName = intent.getStringExtra(EXTRA_CATEGORY_NAME) ?: return
        val chosenCategory = runCatching { ExpenseCategory.valueOf(categoryName) }.getOrNull() ?: return
        if (!chosenCategory.isDefinedExpense) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val existing = repository.getTransactionById(transactionId) ?: return@launch
                val resolvedMerchantKey = existing.merchantKey
                    ?: NotificationTextSanitizer.extractReliableMerchantKey(existing.description)
                val updated = repository.updateManualTransaction(
                    existing.copy(
                        category = chosenCategory,
                        merchantKey = resolvedMerchantKey,
                    ),
                )
                feedbackNotifier.notifyCategorySavedFromAction(updated)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ASSIGN_CATEGORY = "com.example.myapplication.expense.ACTION_ASSIGN_CATEGORY"
        const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
