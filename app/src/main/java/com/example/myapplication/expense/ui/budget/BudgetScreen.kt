package com.example.myapplication.expense.ui.budget

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import com.example.myapplication.expense.ui.common.VndFormatter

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
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (uiState.activeLedger == LedgerType.DEMO) {
                "Ngân sách tháng (DEMO)"
            } else {
                "Ngân sách tháng"
            },
            style = MaterialTheme.typography.headlineSmall,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { viewModel.stepMonth(-1L) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Tháng trước")
            }
            Text(
                text = "Tháng %02d/%d".format(uiState.selectedMonth.monthValue, uiState.selectedMonth.year),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = { viewModel.stepMonth(1L) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Tháng sau")
            }
        }

        if (!uiState.isEditableMonth) {
            Text(
                text = "Đang xem lại tháng cũ (chỉ đọc; cảnh báo hệ thống không phát cho kỳ cũ).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (uiState.activeLedger == LedgerType.LIVE && !uiState.canPostSystemNotifications) {
            Text(
                text = "Quyền gửi thông báo Android đang tắt — cảnh báo hạn mức vẫn hiển thị trực tiếp trong ứng dụng.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
            Row {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(onClick = {
                        requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) { Text("Bật cảnh báo") }
                }
                TextButton(onClick = {
                    val uri = Uri.parse("package:${context.packageName}")
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                }) { Text("Mở cài đặt ứng dụng") }
            }
        }

        uiState.errorMessage?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        uiState.items.forEach { status ->
            BudgetCategoryCard(
                status = status,
                editable = uiState.isEditableMonth,
                onEditClick = { editingCategory = status },
                onRemoveClick = { viewModel.removeLimit(status.category) },
            )
        }
    }

    editingCategory?.let { target ->
        BudgetLimitDialog(
            category = target.category,
            initialLimitVnd = target.limitVnd,
            onDismiss = {
                editingCategory = null
                viewModel.clearError()
            },
            onSave = { raw ->
                viewModel.saveLimit(target.category, raw)
                editingCategory = null
            },
        )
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

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Cảnh báo ngân sách tháng",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            alerts.forEach { status ->
                val detail = when (status.alertLevel) {
                    BudgetAlertLevel.NEAR ->
                        "${status.category.displayNameVi}: Sắp chạm hạn mức (còn ${VndFormatter.formatAmount(status.remainingVnd ?: 0L)})"
                    BudgetAlertLevel.REACHED ->
                        "${status.category.displayNameVi}: Đã chạm hạn mức (${VndFormatter.formatAmount(status.limitVnd ?: 0L)})"
                    BudgetAlertLevel.OVER ->
                        "${status.category.displayNameVi}: Vượt hạn mức ${VndFormatter.formatAmount(status.exceededVnd ?: 0L)}"
                    BudgetAlertLevel.NORMAL -> ""
                }
                Text(
                    text = "• $detail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun BudgetCategoryCard(
    status: MonthlyBudgetStatus,
    editable: Boolean,
    onEditClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = status.category.displayNameVi,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (status.limitVnd != null) {
                    Text(
                        text = status.alertLevel.displayNameVi,
                        style = MaterialTheme.typography.labelMedium,
                        color = when (status.alertLevel) {
                            BudgetAlertLevel.OVER -> MaterialTheme.colorScheme.error
                            BudgetAlertLevel.REACHED -> MaterialTheme.colorScheme.error
                            BudgetAlertLevel.NEAR -> MaterialTheme.colorScheme.tertiary
                            BudgetAlertLevel.NORMAL -> MaterialTheme.colorScheme.primary
                        },
                    )
                } else {
                    Text(
                        text = "Chưa đặt hạn mức",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (status.limitVnd == null) {
                Text(
                    text = "Đã chi: ${VndFormatter.formatAmount(status.spentVnd)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                val ratio = (status.spentVnd.toDouble() / status.limitVnd.toDouble()).toFloat().coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Đã chi ${VndFormatter.formatAmount(status.spentVnd)} / ${VndFormatter.formatAmount(status.limitVnd)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val deltaText = when {
                    (status.exceededVnd ?: 0L) > 0L ->
                        "Vượt hạn mức: ${VndFormatter.formatAmount(status.exceededVnd ?: 0L)}"
                    else ->
                        "Còn lại: ${VndFormatter.formatAmount(status.remainingVnd ?: 0L)}"
                }
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (editable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onEditClick) {
                        Text(if (status.limitVnd == null) "Đặt hạn mức" else "Sửa hạn mức")
                    }
                    if (status.limitVnd != null) {
                        OutlinedButton(onClick = onRemoveClick) {
                            Text("Gỡ hạn mức")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetLimitDialog(
    category: ExpenseCategory,
    initialLimitVnd: Long?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var input by remember(category, initialLimitVnd) {
        mutableStateOf(initialLimitVnd?.toString().orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hạn mức ${category.displayNameVi}") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Số tiền nguyên dương (VND)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(input) }) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}
