package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.myapplication.expense.data.local.ExpenseSettingsStore
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.UiPreferencesStore
import com.example.myapplication.expense.data.remote.GeminiDirectService
import com.example.myapplication.expense.data.remote.GeminiFinancialInsights
import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.usecase.DailyFinancialReport
import com.example.myapplication.expense.domain.usecase.GenerateDailyFinancialReportUseCase
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AiInsightsUiState {
    data object Idle : AiInsightsUiState
    data object Loading : AiInsightsUiState
    data class Ready(val insights: GeminiFinancialInsights) : AiInsightsUiState
    data class Failed(val messageVi: String) : AiInsightsUiState
}

data class DailyReportUiState(
    val report: DailyFinancialReport,
    val hideAmounts: Boolean = false,
    val hasGeminiApiKey: Boolean = false,
    val aiInsightsState: AiInsightsUiState = AiInsightsUiState.Idle,
    val categoryTotalsVnd: Map<ExpenseCategory, Long> = emptyMap(),
    val budgetLimitsVnd: Map<ExpenseCategory, Long> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DailyReportViewModel @Inject constructor(
    private val repository: ExpenseRepository,
    private val settingsStore: ExpenseSettingsStore,
    uiPreferencesStore: UiPreferencesStore,
    private val reportUseCase: GenerateDailyFinancialReportUseCase,
    private val geminiDirectService: GeminiDirectService,
) : ViewModel() {

    private val aiInsightsState = MutableStateFlow<AiInsightsUiState>(AiInsightsUiState.Idle)

    val uiState: StateFlow<DailyReportUiState> = settingsStore.activeLedger
        .flatMapLatest { ledger ->
            aiInsightsState.value = AiInsightsUiState.Idle
            val nowMs = System.currentTimeMillis()
            val monthRange = PeriodBoundsCalculator.forMonth(
                PeriodBoundsCalculator.currentVietnamYearMonth(nowMs),
            )
            combine(
                repository.observeTransactionsInRange(
                    ledger = ledger,
                    startInclusiveUtcMs = monthRange.startInclusiveUtcMs,
                    endExclusiveUtcMs = monthRange.endExclusiveUtcMs,
                ),
                repository.observeMonthlyBudgets(ledger, monthRange.yearMonthKey),
                uiPreferencesStore.hideAmounts,
                settingsStore.aiSettings,
                aiInsightsState,
            ) { txs, budgets, hide, aiSettings, insights ->
                val categoryTotals = linkedMapOf<ExpenseCategory, Long>()
                for (tx in txs) {
                    if (tx.direction == TransactionDirection.EXPENSE) {
                        categoryTotals[tx.category] = (categoryTotals[tx.category] ?: 0L) + tx.amountVnd
                    }
                }
                val budgetLimits = budgets.associate { it.category to it.limitVnd }
                DailyReportUiState(
                    report = reportUseCase.generate(
                        nowEpochMs = System.currentTimeMillis(),
                        monthTransactions = txs,
                        monthBudgets = budgets,
                    ),
                    hideAmounts = hide,
                    hasGeminiApiKey = aiSettings.hasGeminiApiKey,
                    aiInsightsState = if (aiSettings.hasGeminiApiKey) insights else AiInsightsUiState.Idle,
                    categoryTotalsVnd = categoryTotals,
                    budgetLimitsVnd = budgetLimits,
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DailyReportUiState(
                report = reportUseCase.generate(System.currentTimeMillis(), emptyList(), emptyList()),
                hideAmounts = uiPreferencesStore.hideAmounts.value,
                hasGeminiApiKey = settingsStore.currentAiSettings().hasGeminiApiKey,
            ),
        )

    fun requestAiInsights() {
        val apiKey = settingsStore.currentGeminiApiKey()?.takeIf { it.isNotBlank() } ?: return
        if (aiInsightsState.value is AiInsightsUiState.Loading) return

        val snapshot = uiState.value
        aiInsightsState.value = AiInsightsUiState.Loading
        viewModelScope.launch {
            val result = geminiDirectService.generateFinancialInsights(
                apiKey = apiKey,
                report = snapshot.report,
                categoryTotalsVnd = snapshot.categoryTotalsVnd,
                budgetLimitsVnd = snapshot.budgetLimitsVnd,
            )
            aiInsightsState.value = if (result != null) {
                AiInsightsUiState.Ready(result)
            } else {
                AiInsightsUiState.Failed(
                    "Không thể kết nối Gemini (kiểm tra mạng hoặc API Key) — đang hiển thị phân tích cục bộ.",
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyReportBottomSheet(
    onDismiss: () -> Unit,
    viewModel: DailyReportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val report = uiState.report
    val hide = uiState.hideAmounts

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = MoneySaverTheme.colors.cardSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Báo cáo tài chính 21:00",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Ngày ${report.reportDateLabelVi} · ${report.monthLabelVi}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReportStatTile(
                    label = "Chi hôm nay",
                    value = VndFormatter.formatAmount(report.todayExpenseVnd, hide),
                    accentColor = MoneySaverTheme.colors.expense,
                    valueColor = MoneySaverTheme.colors.expense,
                    modifier = Modifier.weight(1f),
                )
                ReportStatTile(
                    label = "Thu hôm nay",
                    value = VndFormatter.formatAmount(report.todayIncomeVnd, hide),
                    accentColor = MoneySaverTheme.colors.income,
                    valueColor = MoneySaverTheme.colors.income,
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                shape = RectangleShape,
                color = MoneySaverTheme.colors.subtleSurface,
                border = BorderStroke(1.dp, MoneySaverTheme.colors.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Tình hình ${report.monthLabelVi}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "Thu ${VndFormatter.formatAmount(report.monthIncomeVnd, hide)} · Chi ${VndFormatter.formatAmount(report.monthExpenseVnd, hide)} · Chênh lệch ${VndFormatter.formatSignedNet(report.monthNetVnd, hide)}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    report.topCategoryNameVi?.let { topCat ->
                        Text(
                            text = "Nhóm chi lớn nhất: $topCat (${VndFormatter.formatAmount(report.topCategorySpentVnd, hide)})",
                            style = MaterialTheme.typography.bodySmall.tabular,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    report.safeDailySpendVnd?.let { perDay ->
                        Text(
                            text = "Mức chi tham khảo (${report.remainingDaysInMonth} ngày cuối tháng): ${VndFormatter.formatAmount(perDay, hide)}/ngày",
                            style = MaterialTheme.typography.bodySmall.tabular.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Optional BYOK Gemini AI analysis — falls back to existing local rule-based advice when no key or offline.
            if (uiState.hasGeminiApiKey) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (val aiState = uiState.aiInsightsState) {
                        AiInsightsUiState.Idle -> {
                            OutlinedButton(
                                onClick = viewModel::requestAiInsights,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            ) {
                                Text("Phân tích tài chính cá nhân bằng AI (Gemini)")
                            }
                        }
                        AiInsightsUiState.Loading -> {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Đang phân tích bằng Gemini...")
                            }
                        }
                        is AiInsightsUiState.Ready -> {
                            Surface(
                                shape = RectangleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Phân tích từ AI (Gemini)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    if (aiState.insights.summary.isNotBlank()) {
                                        Text(
                                            text = aiState.insights.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    aiState.insights.adviceItems.forEach { item ->
                                        Text(
                                            text = "• $item",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        is AiInsightsUiState.Failed -> {
                            Text(
                                text = aiState.messageVi,
                                style = MaterialTheme.typography.bodySmall,
                                color = MoneySaverTheme.colors.warning,
                            )
                            OutlinedButton(
                                onClick = viewModel::requestAiInsights,
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                            ) {
                                Text("Thử lại phân tích AI")
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (uiState.aiInsightsState is AiInsightsUiState.Ready) {
                        "Gợi ý nhanh theo hạn mức (cục bộ)"
                    } else {
                        "Gợi ý kế hoạch chi tiêu"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                report.adviceItems.forEach { advice ->
                    val (stripeColor, bgColor) = when {
                        advice.contains("vượt", ignoreCase = true) ->
                            MoneySaverTheme.colors.expense to MoneySaverTheme.colors.expenseContainer.copy(alpha = 0.65f)
                        advice.contains("sắp chạm", ignoreCase = true) ||
                            advice.contains("chạm hạn mức", ignoreCase = true) ||
                            advice.contains("chưa phân loại", ignoreCase = true) ->
                            MoneySaverTheme.colors.warning to MoneySaverTheme.colors.warningContainer.copy(alpha = 0.65f)
                        else ->
                            MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(bgColor),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(stripeColor),
                        )
                        Text(
                            text = advice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text("Đã hiểu")
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ReportStatTile(
    label: String,
    value: String,
    accentColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MoneySaverTheme.colors.subtleSurface)
            .border(BorderStroke(1.dp, MoneySaverTheme.colors.border)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(accentColor),
        )
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabular.copy(fontWeight = FontWeight.Bold),
                color = valueColor,
            )
        }
    }
}
