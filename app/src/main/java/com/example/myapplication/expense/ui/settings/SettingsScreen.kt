package com.example.myapplication.expense.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.AppThemeMode
import com.example.myapplication.expense.ui.components.FinancialSurfaceCard
import com.example.myapplication.expense.ui.theme.MoneySaverTheme

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenDailyReport: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
    demoSection: (@Composable () -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var sourcesExpanded by remember { mutableStateOf(false) }
    var showGeminiKeyDialog by remember { mutableStateOf(false) }

    val requestPostNotif = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissionStatus()
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshPermissionStatus()
        onPauseOrDispose {}
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Cài đặt",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )

        // Section 1: Tự động hóa
        SettingsSectionGroup(title = "Tự động hóa") {
            val listenerSubtitle = when {
                !uiState.notificationPermissionGranted ->
                    "Chưa cấp quyền — vẫn nhập thủ công bình thường"
                !uiState.notificationListenerConnected ->
                    "Đã cấp quyền nhưng dịch vụ chưa kết nối — hãy tắt rồi bật lại quyền hoặc tắt tối ưu pin"
                uiState.lastListenerDiagnostic != null -> {
                    val diag = uiState.lastListenerDiagnostic!!
                    "Dịch vụ đang lắng nghe · Gần nhất: ${diag.sourceDisplayName} (${diag.outcome.labelVi})"
                }
                else ->
                    "Đã cấp quyền · Dịch vụ đang lắng nghe từ nguồn hỗ trợ"
            }
            SettingsActionRow(
                title = "Quyền đọc thông báo",
                subtitle = listenerSubtitle,
                statusText = when {
                    !uiState.notificationPermissionGranted -> "Chưa cấp"
                    uiState.notificationListenerConnected -> "Đang chạy"
                    else -> "Cần bật lại"
                },
                statusContainerColor = if (uiState.notificationPermissionGranted && uiState.notificationListenerConnected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MoneySaverTheme.colors.warningContainer
                },
                statusTextColor = if (uiState.notificationPermissionGranted && uiState.notificationListenerConnected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MoneySaverTheme.colors.warning
                },
                onClick = {
                    context.startActivity(viewModel.buildPermissionSettingsIntent())
                },
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Phân loại AI",
                subtitle = if (uiState.aiSettings.hasGeminiApiKey) {
                    "Dùng Gemini API Key của bạn. Chỉ gửi mô tả đã làm sạch cho khoản chi chưa phân loại; không gửi số tiền hay dữ liệu demo."
                } else {
                    "Không có API key sẽ tự động dùng phân loại theo luật cục bộ (offline)."
                },
                checked = uiState.aiSettings.enabled,
                onCheckedChange = viewModel::setAiEnabled,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Gemini API Key (tùy chọn)",
                subtitle = if (uiState.aiSettings.hasGeminiApiKey) {
                    "Đã lưu cục bộ trên máy — dùng cho phân loại và phân tích tài chính bằng AI"
                } else {
                    "Dán key miễn phí từ Google AI Studio để bật AI không cần server"
                },
                statusText = if (uiState.aiSettings.hasGeminiApiKey) "Đã lưu" else "Chưa nhập",
                statusContainerColor = if (uiState.aiSettings.hasGeminiApiKey) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MoneySaverTheme.colors.subtleSurface
                },
                statusTextColor = if (uiState.aiSettings.hasGeminiApiKey) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                onClick = { showGeminiKeyDialog = true },
            )
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clickable { sourcesExpanded = !sourcesExpanded }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nguồn thông báo được hỗ trợ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${uiState.supportedSources.size} ngân hàng & ví mục tiêu",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (sourcesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (sourcesExpanded) "Thu gọn" else "Mở rộng",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AnimatedVisibility(visible = sourcesExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    uiState.supportedSources.forEach { source ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = source.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (source.verified) "Đã kích hoạt" else "Chờ xác minh",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (source.verified) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .background(
                                        if (source.verified) MaterialTheme.colorScheme.primaryContainer
                                        else MoneySaverTheme.colors.subtleSurface,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        // Section 2: Ngân sách
        SettingsSectionGroup(title = "Ngân sách") {
            SettingsActionRow(
                title = "Quyền gửi cảnh báo",
                subtitle = "Nhắc khi chi tiêu đạt 80%, 100% hoặc vượt hạn mức tháng",
                statusText = if (uiState.canPostBudgetAlerts) "Đang bật" else "Đang tắt",
                statusContainerColor = if (uiState.canPostBudgetAlerts) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MoneySaverTheme.colors.warningContainer
                },
                statusTextColor = if (uiState.canPostBudgetAlerts) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MoneySaverTheme.colors.warning
                },
                onClick = {
                    if (!uiState.canPostBudgetAlerts && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        requestPostNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val uri = Uri.parse("package:${context.packageName}")
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
                    }
                },
            )
            SettingsDivider()
            SettingsSwitchRow(
                title = "Báo cáo tài chính 21:00",
                subtitle = "Tự động tổng kết thu chi và gợi ý kế hoạch chi tiêu lúc 21:00 mỗi ngày",
                checked = uiState.dailyReportEnabled,
                onCheckedChange = viewModel::setDailyReportEnabled,
            )
            SettingsDivider()
            SettingsActionRow(
                title = "Báo cáo tài chính hôm nay",
                subtitle = if (uiState.canPostBudgetAlerts) {
                    "Xem ngay bảng tổng kết và lời khuyên chi tiêu hôm nay"
                } else {
                    "Thông báo hệ thống đang tắt — xem báo cáo trực tiếp tại đây"
                },
                statusText = "Xem ngay",
                statusContainerColor = MaterialTheme.colorScheme.primaryContainer,
                statusTextColor = MaterialTheme.colorScheme.primary,
                onClick = onOpenDailyReport,
            )
        }

        // Section 3: Giao diện
        SettingsSectionGroup(title = "Giao diện") {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(
                    text = "Chế độ hiển thị",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = uiState.themeMode.labelVi,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(
                    AppThemeMode.LIGHT to "Sáng",
                    AppThemeMode.DARK to "Tối",
                    AppThemeMode.SYSTEM to "Hệ thống",
                )
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = uiState.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = modes.size,
                            baseShape = RoundedCornerShape(4.dp),
                        ),
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }
        }

        // Section 4: Quyền riêng tư
        SettingsSectionGroup(title = "Quyền riêng tư") {
            SettingsSwitchRow(
                title = "Ẩn số tiền",
                subtitle = "Che các con số thu chi và hạn mức trên màn hình chính",
                checked = uiState.hideAmounts,
                onCheckedChange = viewModel::setHideAmounts,
            )
            SettingsDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = "Dữ liệu lưu trên thiết bị",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Sổ giao dịch, hạn mức và quy tắc phân loại chỉ lưu cục bộ trên máy, không tự động sao lưu đám mây.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Section 5: Phát triển và kiểm thử (debug builds only)
        demoSection?.invoke()

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showGeminiKeyDialog) {
        GeminiApiKeyDialog(
            hasExistingKey = uiState.aiSettings.hasGeminiApiKey,
            onDismiss = { showGeminiKeyDialog = false },
            onSave = { newKey ->
                viewModel.setGeminiApiKey(newKey)
                showGeminiKeyDialog = false
            },
            onClear = {
                viewModel.setGeminiApiKey(null)
                showGeminiKeyDialog = false
            },
        )
    }
}

@Composable
private fun GeminiApiKeyDialog(
    hasExistingKey: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    var keyInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini API Key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Lấy key miễn phí tại aistudio.google.com. Key chỉ lưu cục bộ trên điện thoại này. Nếu không nhập, app vẫn phân loại & phân tích tài chính bằng luật cục bộ.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = {
                        Text(if (hasExistingKey) "Nhập key mới để thay thế" else "Dán Gemini API Key (AIza...)")
                    },
                    singleLine = true,
                    visualTransformation = if (showKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Ẩn key" else "Hiện key",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(keyInput) },
                enabled = keyInput.isNotBlank(),
            ) {
                Text("Lưu key")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasExistingKey) {
                    TextButton(onClick = onClear) {
                        Text("Xóa key", color = MoneySaverTheme.colors.expense)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Hủy")
                }
            }
        },
    )
}

@Composable
private fun SettingsSectionGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        FinancialSurfaceCard {
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    statusText: String,
    statusContainerColor: Color,
    statusTextColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = statusTextColor,
            modifier = Modifier
                .background(statusContainerColor)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 6.dp),
        color = MoneySaverTheme.colors.border.copy(alpha = 0.65f),
        thickness = 1.dp,
    )
}
