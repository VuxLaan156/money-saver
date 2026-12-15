package com.example.myapplication.expense

import android.app.Application
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.service.DailyReportScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MoneySaverApplication : Application() {

    @Inject
    lateinit var uiPreferencesStore: UiPreferencesStore

    @Inject
    lateinit var dailyReportScheduler: DailyReportScheduler

    override fun onCreate() {
        super.onCreate()
        if (uiPreferencesStore.dailyReportEnabled.value) {
            dailyReportScheduler.scheduleNextReport()
        }
    }
}
