package com.example.myapplication.expense.data.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.usecase.GenerateDailyFinancialReportUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Triggers the 21:00 daily financial summary notification and keeps the alarm scheduled across reboots.
 */
@AndroidEntryPoint
class DailyReportReceiver : BroadcastReceiver() {

    @Inject
    lateinit var uiPreferencesStore: UiPreferencesStore

    @Inject
    lateinit var settingsStore: ExpenseSettingsStore

    @Inject
    lateinit var repository: ExpenseRepository

    @Inject
    lateinit var reportUseCase: GenerateDailyFinancialReportUseCase

    @Inject
    lateinit var dailyReportNotifier: DailyReportNotifier

    @Inject
    lateinit var scheduler: DailyReportScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            if (uiPreferencesStore.dailyReportEnabled.value) {
                scheduler.scheduleNextReport()
            }
            return
        }
        if (action != ACTION_DAILY_REPORT_ALARM) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!uiPreferencesStore.dailyReportEnabled.value) {
                    scheduler.cancelScheduledReport()
                    return@launch
                }
                val nowMs = System.currentTimeMillis()
                val ledger = settingsStore.currentLedger()
                val monthRange = PeriodBoundsCalculator.forMonth(
                    PeriodBoundsCalculator.currentVietnamYearMonth(nowMs),
                )
                val transactions = repository.observeTransactionsInRange(
                    ledger = ledger,
                    startInclusiveUtcMs = monthRange.startInclusiveUtcMs,
                    endExclusiveUtcMs = monthRange.endExclusiveUtcMs,
                ).first()
                val budgets = repository.observeMonthlyBudgets(
                    ledger = ledger,
                    yearMonth = monthRange.yearMonthKey,
                ).first()
                val report = reportUseCase.generate(
                    nowEpochMs = nowMs,
                    monthTransactions = transactions,
                    monthBudgets = budgets,
                )
                dailyReportNotifier.postReport(report)
                scheduler.scheduleNextReport(nowMs + 1_000L)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_REPORT_ALARM = "com.example.myapplication.expense.ACTION_DAILY_REPORT_ALARM"
    }
}
