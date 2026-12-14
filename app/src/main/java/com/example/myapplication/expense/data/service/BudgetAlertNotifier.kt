package com.example.myapplication.expense.data.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.myapplication.R
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.usecase.BudgetNotificationAction
import com.example.myapplication.expense.ui.common.VndFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface BudgetAlertNotifier {
    fun hasPostNotificationPermission(): Boolean
    fun dispatch(action: BudgetNotificationAction)
    fun cancelForCategory(yearMonth: String, category: ExpenseCategory)
}

@Singleton
class AndroidBudgetAlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : BudgetAlertNotifier {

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

    override fun dispatch(action: BudgetNotificationAction) {
        when (action) {
            is BudgetNotificationAction.CancelAlert ->
                cancelForCategory(action.yearMonth, action.category)
            is BudgetNotificationAction.PostAlert -> postAlert(action)
        }
    }

    override fun cancelForCategory(yearMonth: String, category: ExpenseCategory) {
        NotificationManagerCompat.from(context)
            .cancel(notificationIdFor(yearMonth, category))
    }

    private fun postAlert(action: BudgetNotificationAction.PostAlert) {
        if (!hasPostNotificationPermission()) return
        ensureChannelExists()

        val title = "${action.alertLevel.displayNameVi}: ${action.category.displayNameVi}"
        val body = when (action.alertLevel) {
            BudgetAlertLevel.NEAR -> {
                val remaining = Math.subtractExact(action.limitVnd, action.spentVnd)
                "Đã chi ${VndFormatter.formatAmount(action.spentVnd)} / ${VndFormatter.formatAmount(action.limitVnd)} (còn ${VndFormatter.formatAmount(remaining)})."
            }
            BudgetAlertLevel.REACHED ->
                "Bạn đã chạm đúng hạn mức ${VndFormatter.formatAmount(action.limitVnd)} tháng ${action.yearMonth}."
            BudgetAlertLevel.OVER -> {
                val exceeded = Math.subtractExact(action.spentVnd, action.limitVnd)
                "Bạn đã vượt hạn mức ${VndFormatter.formatAmount(exceeded)} (đã chi ${VndFormatter.formatAmount(action.spentVnd)} / ${VndFormatter.formatAmount(action.limitVnd)})."
            }
            BudgetAlertLevel.NORMAL -> return
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(notificationIdFor(action.yearMonth, action.category), notification)
        }
    }

    private fun ensureChannelExists() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cảnh báo ngân sách tháng",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Thông báo khi chi tiêu chạm 80%, 100% hoặc vượt hạn mức danh mục trong tháng hiện tại."
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "money_saver_budget_alerts"

        fun notificationIdFor(yearMonth: String, category: ExpenseCategory): Int =
            ("budget|$yearMonth|${category.name}").hashCode()
    }
}
