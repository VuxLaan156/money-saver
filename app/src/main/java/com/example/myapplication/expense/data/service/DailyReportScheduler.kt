package com.example.myapplication.expense.data.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DailyReportScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun scheduleNextReport(nowEpochMs: Long = System.currentTimeMillis()) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMs = computeNext21hEpochMs(nowEpochMs)
        val pendingIntent = buildPendingIntent()
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
        }
    }

    fun cancelScheduledReport() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent()
        runCatching {
            alarmManager.cancel(pendingIntent)
        }
    }

    private fun buildPendingIntent(): PendingIntent {
        val intent = Intent(context, DailyReportReceiver::class.java).apply {
            action = DailyReportReceiver.ACTION_DAILY_REPORT_ALARM
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val REQUEST_CODE = 21_090
        private val REPORT_TIME: LocalTime = LocalTime.of(21, 0)

        fun computeNext21hEpochMs(nowEpochMs: Long): Long {
            val zonedNow = Instant.ofEpochMilli(nowEpochMs).atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            val todayAt21 = zonedNow.toLocalDate().atTime(REPORT_TIME).atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            val nextTrigger = if (zonedNow.isBefore(todayAt21)) {
                todayAt21
            } else {
                todayAt21.plusDays(1L)
            }
            return nextTrigger.toInstant().toEpochMilli()
        }
    }
}
