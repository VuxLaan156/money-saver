package com.example.myapplication.expense.ui.budget

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.components.BudgetProgressCard
import com.example.myapplication.expense.ui.components.CategoryIconBadge
import com.example.myapplication.expense.ui.components.FinancialSurfaceCard
import com.example.myapplication.expense.ui.components.HeroMoneyInputField
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    modifier: Modifier = Modifier,
    viewModel: BudgetViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshNotificationPermission()
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshNotificationPermission()
        onPauseOrDispose {}
    }
    var editingCategory by remember { mutableStateOf<MonthlyBudgetStatus?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Month selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Ngân sách",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (uiState.activeLedger == LedgerType.DEMO) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MoneySaverTheme.colors.warningContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Science,
                                contentDescription = null,
                                tint = MoneySaverTheme.colors.warning,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "DEMO",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MoneySaverTheme.colors.warning,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MoneySaverTheme.colors.cardSurface,
                border = BorderStroke(1.dp, MoneySaverTheme.colors.border),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.stepMonth(-1L) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Tháng trước",
                        )
                    }
                    Text(
                        text = "Tháng %02d/%d".format(
                            uiState.selectedMonth.monthValue,
                            uiState.selectedMonth.year,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .clickable(onClick = viewModel::jumpToCurrentMonth)
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                    )
                    IconButton(
                        onClick = { viewModel.stepMonth(1L) },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Tháng sau",
                        )
                    }
                }
            }
        }

        // Budget Header Summary Card
        BudgetHeaderSummaryCard(uiState = uiState)

        // Past month read-only notice
        if (!uiState.isEditableMonth) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MoneySaverTheme.colors.subtleSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Đang xem lại tháng cũ (chỉ đọc; cảnh báo hệ thống không phát cho kỳ cũ).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Notification permission banner
        if (uiState.activeLedger == LedgerType.LIVE && !uiState.canPostSystemNotifications) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MoneySaverTheme.colors.warningContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MoneySaverTheme.colors.warning,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Thông báo cảnh báo ngân sách đang tắt",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "Cảnh báo vẫn hiển thị trong ứng dụng. Bật quyền thông báo để nhận nhắc nhở khi chạm ngưỡng 80% hoặc 100%.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text("Bật cảnh báo")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("package:${context.packageName}")
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Mở cài đặt")
                        }
                    }
                }
            }
        }

        Text(
            text = "Hạn mức theo danh mục",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )

        uiState.items.forEach { status ->
            BudgetProgressCard(
                status = status,
                editable = uiState.isEditableMonth,
                hideAmounts = uiState.hideAmounts,
                onEditClick = {
                    viewModel.clearError()
                    editingCategory = status
                },
                onRemoveClick = { viewModel.removeLimit(status.category) },
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    editingCategory?.let { target ->
        BudgetLimitBottomSheet(
            status = target,
            errorMessage = uiState.errorMessage,
            onDismiss = {
                editingCategory = null
                viewModel.clearError()
            },
            onSave = { raw ->
                if (viewModel.saveLimit(target.category, raw)) {
                    editingCategory = null
                }
            },
            onRemove = {
                viewModel.removeLimit(target.category)
                editingCategory = null
            },
        )
    }
}

@Composable
private fun BudgetHeaderSummaryCard(uiState: BudgetUiState) {
    val colors = MoneySaverTheme.colors
    FinancialSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (uiState.configuredCount > 0) {
                        "Tổng ngân sách tháng"
                    } else {
                        "Chưa đặt hạn mức tháng này"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (uiState.configuredCount > 0) {
                        "Đang theo dõi ${uiState.configuredCount} danh mục"
                    } else {
                        "Chạm \"Đặt hạn mức\" ở từng danh mục để kiểm soát chi tiêu"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (uiState.configuredCount > 0 && uiState.totalConfiguredBudgetVnd > 0L) {
            Spacer(modifier = Modifier.height(14.dp))
            val ratio = (uiState.totalSpentInConfiguredBudgetsVnd.toFloat() /
                uiState.totalConfiguredBudgetVnd.toFloat()).coerceIn(0f, 1f)
            val pct = ((uiState.totalSpentInConfiguredBudgetsVnd.toDouble() /
                uiState.totalConfiguredBudgetVnd.toDouble()) * 100.0).roundToInt()
            val animatedRatio by animateFloatAsState(
                targetValue = ratio,
                animationSpec = tween(300),
                label = "totalBudgetProgress",
            )
            val barColor = when {
                uiState.totalExceededVnd > 0L -> colors.expense
                pct >= 80 -> colors.warning
                else -> MaterialTheme.colorScheme.primary
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = VndFormatter.formatAmount(uiState.totalConfiguredBudgetVnd, uiState.hideAmounts),
                    style = MaterialTheme.typography.headlineSmall.tabular,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Đã dùng $pct%",
                    style = MaterialTheme.typography.labelLarge.tabular,
                    color = barColor,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(colors.subtleSurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedRatio)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(barColor),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BudgetMetricPill(
                    label = "Đã chi theo hạn mức",
                    value = VndFormatter.formatAmount(uiState.totalSpentInConfiguredBudgetsVnd, uiState.hideAmounts),
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                val isExceeded = uiState.totalExceededVnd > 0L
                BudgetMetricPill(
                    label = if (isExceeded) "Tổng vượt hạn mức" else "Còn lại khả dụng",
                    value = VndFormatter.formatAmount(
                        if (isExceeded) uiState.totalExceededVnd else uiState.totalRemainingVnd,
                        uiState.hideAmounts,
                    ),
                    valueColor = if (isExceeded) colors.expense else colors.income,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BudgetMetricPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MoneySaverTheme.colors.subtleSurface.copy(alpha = 0.65f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetLimitBottomSheet(
    status: MonthlyBudgetStatus,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
) {
    var input by remember(status.category, status.limitVnd) {
        mutableStateOf(status.limitVnd?.toString().orEmpty())
    }
    var localError by remember(errorMessage) { mutableStateOf(errorMessage) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CategoryIconBadge(category = status.category)
                Column {
                    Text(
                        text = "Hạn mức ${status.category.displayNameVi}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Đã chi trong tháng: ${VndFormatter.formatAmount(status.spentVnd)}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HeroMoneyInputField(
                value = input,
                onValueChange = {
                    input = it
                    localError = null
                },
                label = "Hạn mức tháng (VND)",
                isError = localError != null || errorMessage != null,
                supportingText = localError ?: errorMessage,
                imeAction = ImeAction.Done,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    500_000L to "500.000 ₫",
                    1_000_000L to "1.000.000 ₫",
                    2_000_000L to "2.000.000 ₫",
                    3_500_000L to "3.500.000 ₫",
                ).forEach { (preset, label) ->
                    AssistChip(
                        onClick = {
                            input = preset.toString()
                            localError = null
                        },
                        label = { Text(label) },
                        shape = RoundedCornerShape(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (status.limitVnd != null) {
                    OutlinedButton(
                        onClick = onRemove,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(50.dp),
                    ) {
                        Text("Gỡ hạn mức", color = MoneySaverTheme.colors.expense)
                    }
                }
                Button(
                    onClick = { onSave(input) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp),
                ) {
                    Text("Lưu hạn mức")
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun DashboardBudgetAlertsBanner(
    modifier: Modifier = Modifier,
    viewModel: BudgetViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val alerts = uiState.items.filter {
        it.limitVnd != null && it.alertLevel != BudgetAlertLevel.NORMAL
    }
    if (alerts.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MoneySaverTheme.colors.warningContainer,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MoneySaverTheme.colors.warning,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Cảnh báo ngân sách tháng",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            alerts.forEach { status ->
                val detail = when (status.alertLevel) {
                    BudgetAlertLevel.NEAR ->
                        "${status.category.displayNameVi}: Sắp chạm hạn mức (còn ${VndFormatter.formatAmount(status.remainingVnd ?: 0L, uiState.hideAmounts)})"
                    BudgetAlertLevel.REACHED ->
                        "${status.category.displayNameVi}: Đã chạm hạn mức (${VndFormatter.formatAmount(status.limitVnd ?: 0L, uiState.hideAmounts)})"
                    BudgetAlertLevel.OVER ->
                        "${status.category.displayNameVi}: Vượt hạn mức ${VndFormatter.formatAmount(status.exceededVnd ?: 0L, uiState.hideAmounts)}"
                    BudgetAlertLevel.NORMAL -> ""
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
