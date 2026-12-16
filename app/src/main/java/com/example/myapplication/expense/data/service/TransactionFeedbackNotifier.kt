package com.example.myapplication.expense.data.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myapplication.MainActivity
import com.example.myapplication.R
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface TransactionFeedbackNotifier {
    fun hasPostNotificationPermission(): Boolean
    fun notifyTransactionRecorded(transaction: Transaction)
    fun notifyCategorySavedFromAction(transaction: Transaction)
    fun postSimulatedBankNotification(bankName: String, body: String)
}

object NoOpTransactionFeedbackNotifier : TransactionFeedbackNotifier {
    override fun hasPostNotificationPermission(): Boolean = false
    override fun notifyTransactionRecorded(transaction: Transaction) = Unit
    override fun notifyCategorySavedFromAction(transaction: Transaction) = Unit
    override fun postSimulatedBankNotification(bankName: String, body: String) = Unit
}

@Singleton
class AndroidTransactionFeedbackNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : TransactionFeedbackNotifier {

    override fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    override fun notifyTransactionRecorded(transaction: Transaction) {
        if (!hasPostNotificationPermission()) return
        ensureChannelsExist()

        val isIncome = transaction.direction == TransactionDirection.INCOME
        val signed = VndFormatter.formatSignedAmount(transaction.amountVnd, isIncome)
        val notifId = notificationIdFor(transaction.id)

        val openEditorIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EDIT_TRANSACTION_ID, transaction.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openEditorIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wallet)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)

        if (transaction.category == ExpenseCategory.UNCATEGORIZED) {
            val title = "$signed · Chưa rõ phân loại"
            val body = "${transaction.description} · Chọn nhanh danh mục bên dưới để lần sau tự động phân loại."
            builder
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .addAction(
                    0,
                    ExpenseCategory.FOOD_DINING.displayNameVi,
                    createCategoryActionPendingIntent(
                        transactionId = transaction.id,
                        category = ExpenseCategory.FOOD_DINING,
                        notificationId = notifId,
                        requestOffset = 1,
                    ),
                )
                .addAction(
                    0,
                    ExpenseCategory.TRANSPORTATION.displayNameVi,
                    createCategoryActionPendingIntent(
                        transactionId = transaction.id,
                        category = ExpenseCategory.TRANSPORTATION,
                        notificationId = notifId,
                        requestOffset = 2,
                    ),
                )
                .addAction(
                    0,
                    "Chọn khác",
                    contentPendingIntent,
                )
        } else {
            val title = "$signed · Phân loại: ${transaction.category.displayNameVi}"
            val subtitle = when (transaction.categorySource) {
                CategorySource.MEMORY -> "${transaction.description} · Đã tự phân loại theo thói quen của bạn"
                else -> "${transaction.description} · Đã lưu tự động vào Money Saver"
            }
            builder
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, notifId, builder.build())
        }
    }

    override fun notifyCategorySavedFromAction(transaction: Transaction) {
        if (!hasPostNotificationPermission()) return
        ensureChannelsExist()

        val notifId = notificationIdFor(transaction.id)
        val signed = VndFormatter.formatSignedAmount(
            transaction.amountVnd,
            transaction.direction == TransactionDirection.INCOME,
        )
        val title = "Đã lưu: ${transaction.category.displayNameVi} ($signed)"
        val body = "${transaction.description} · Đã ghi nhớ để tự động phân loại lần sau."

        val openEditorIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EDIT_TRANSACTION_ID, transaction.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openEditorIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wallet)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, notifId, notification)
        }
    }

    override fun postSimulatedBankNotification(bankName: String, body: String) {
        if (!hasPostNotificationPermission()) return
        ensureChannelsExist()

        val notifId = ("bank_sim|${System.nanoTime()}").hashCode()
        val notification = NotificationCompat.Builder(context, BANK_SIM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_wallet)
            .setContentTitle(bankName)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify("money_saver_bank_sim", notifId, notification)
        }
    }

    private fun createCategoryActionPendingIntent(
        transactionId: String,
        category: ExpenseCategory,
        notificationId: Int,
        requestOffset: Int,
    ): PendingIntent {
        val intent = Intent(context, TransactionCategoryActionReceiver::class.java).apply {
            action = TransactionCategoryActionReceiver.ACTION_ASSIGN_CATEGORY
            putExtra(TransactionCategoryActionReceiver.EXTRA_TRANSACTION_ID, transactionId)
            putExtra(TransactionCategoryActionReceiver.EXTRA_CATEGORY_NAME, category.name)
            putExtra(TransactionCategoryActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId + requestOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannelsExist() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val feedbackChannel = NotificationChannel(
                CHANNEL_ID,
                "Ghi nhận & phân loại giao dịch",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Thông báo ngay khi giao dịch được ghi nhận hoặc cần bạn chọn danh mục."
            }
            val bankSimChannel = NotificationChannel(
                BANK_SIM_CHANNEL_ID,
                "Mô phỏng thông báo ngân hàng (Demo)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Hiển thị thông báo biến động số dư giả lập để trình diễn quay video."
            }
            manager.createNotificationChannel(feedbackChannel)
            manager.createNotificationChannel(bankSimChannel)
        }
    }

    companion object {
        const val CHANNEL_ID = "money_saver_transaction_feedback"
        const val BANK_SIM_CHANNEL_ID = "money_saver_bank_sim_demo"
        const val NOTIFICATION_TAG = "money_saver_tx_feedback"
        const val EXTRA_EDIT_TRANSACTION_ID = "extra_edit_transaction_id"

        fun notificationIdFor(transactionId: String): Int =
            ("tx_feedback|$transactionId").hashCode()
    }
}
