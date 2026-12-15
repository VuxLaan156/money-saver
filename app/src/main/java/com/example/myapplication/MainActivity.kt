package com.example.myapplication

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.AppThemeMode
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.service.AndroidDailyReportNotifier
import com.example.myapplication.expense.data.service.AndroidTransactionFeedbackNotifier
import com.example.myapplication.expense.ui.navigation.ExpenseNavGraph
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var uiPreferencesStore: UiPreferencesStore

    private val pendingEditTransactionId = MutableStateFlow<String?>(null)
    private val pendingOpenDailyReport = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeNavigationExtras(intent)
        enableEdgeToEdge()
        setContent {
            val themeMode by uiPreferencesStore.themeMode.collectAsStateWithLifecycle()
            val editTxId by pendingEditTransactionId.collectAsStateWithLifecycle()
            val openDailyReport by pendingOpenDailyReport.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> systemDark
            }

            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        lightScrim = Color.TRANSPARENT,
                        darkScrim = Color.TRANSPARENT,
                    ) { useDarkTheme },
                    navigationBarStyle = SystemBarStyle.auto(
                        lightScrim = Color.TRANSPARENT,
                        darkScrim = Color.TRANSPARENT,
                    ) { useDarkTheme },
                )
                onDispose {}
            }

            MoneySaverTheme(darkTheme = useDarkTheme) {
                ExpenseNavGraph(
                    pendingEditTransactionId = editTxId,
                    onConsumePendingEditTransaction = { pendingEditTransactionId.value = null },
                    pendingOpenDailyReport = openDailyReport,
                    onConsumePendingDailyReport = { pendingOpenDailyReport.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNavigationExtras(intent)
    }

    private fun consumeNavigationExtras(intent: Intent?) {
        if (intent == null) return
        val editId = intent.getStringExtra(AndroidTransactionFeedbackNotifier.EXTRA_EDIT_TRANSACTION_ID)
        if (!editId.isNullOrBlank()) {
            pendingEditTransactionId.value = editId
            intent.removeExtra(AndroidTransactionFeedbackNotifier.EXTRA_EDIT_TRANSACTION_ID)
        }
        if (intent.getBooleanExtra(AndroidDailyReportNotifier.EXTRA_OPEN_DAILY_REPORT, false)) {
            pendingOpenDailyReport.value = true
            intent.removeExtra(AndroidDailyReportNotifier.EXTRA_OPEN_DAILY_REPORT)
        }
    }
}
