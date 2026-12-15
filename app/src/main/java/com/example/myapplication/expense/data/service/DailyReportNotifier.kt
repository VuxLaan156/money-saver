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
import com.example.myapplication.expense.domain.usecase.DailyFinancialReport
import com.example.myapplication.expense.ui.common.VndFormatter
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface DailyReportNotifier {
    fun hasPostNotificationPermission(): Boolean
    fun postReport(report: DailyFinancialReport)
}

@Singleton
class AndroidDailyReportNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : DailyReportNotifier {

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

    override fun postReport(report: DailyFinancialReport) {
        if (!hasPostNotificationPermission()) return
        ensureChannelExists()

        val fullText = buildString {
            appendLine("Hôm nay (${report.reportDateLabelVi}): Chi ${VndFormatter.formatAmount(report.todayExpenseVnd)} · Thu ${VndFormatter.formatAmount(report.todayIncomeVnd)}")
            appendLine("Tổng ${report.monthLabelVi}: Thu ${VndFormatter.formatAmount(report.monthIncomeVnd)} · Chi ${VndFormatter.formatAmount(report.monthExpenseVnd)}")
            report.adviceItems.forEach { item ->
                appendLine("• $item")
            }
        }.trim()

        val openReportIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DAILY_REPORT, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openReportIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(report.notificationTitle)
            .setContentText(report.notificationSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_TAG, NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannelExists() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Báo cáo tài chính 21:00",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Tổng kết thu chi cuối ngày lúc 21:00 và gợi ý kế hoạch chi tiêu."
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "money_saver_daily_report"
        const val NOTIFICATION_TAG = "money_saver_daily_report"
        const val NOTIFICATION_ID = 21_000
        const val EXTRA_OPEN_DAILY_REPORT = "extra_open_daily_report"
    }
}
