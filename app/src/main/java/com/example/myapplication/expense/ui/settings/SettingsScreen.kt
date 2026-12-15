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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
            SettingsActionRow(
                icon = Icons.Rounded.NotificationsNone,
                title = "Quyền đọc thông báo",
                subtitle = if (uiState.notificationPermissionGranted) {
                    "Đã cấp quyền đọc từ nguồn hỗ trợ"
                } else {
                    "Chưa cấp quyền — vẫn nhập thủ công bình thường"
                },
                statusText = if (uiState.notificationPermissionGranted) "Đã cấp" else "Chưa cấp",
                statusContainerColor = if (uiState.notificationPermissionGranted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MoneySaverTheme.colors.warningContainer
                },
                statusTextColor = if (uiState.notificationPermissionGranted) {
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
                icon = Icons.Rounded.AutoAwesome,
                title = "Phân loại AI",
                subtitle = "Mặc định tắt. Chỉ gửi mô tả đã làm sạch cho khoản chi chưa phân loại; không gửi số tiền hay dữ liệu demo.",
                checked = uiState.aiSettings.enabled,
                onCheckedChange = viewModel::setAiEnabled,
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
                SettingsRowIcon(icon = Icons.Rounded.AccountBalance)
                Spacer(modifier = Modifier.width(12.dp))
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
                        .padding(start = 48.dp, top = 4.dp, bottom = 4.dp),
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
                                    .clip(RoundedCornerShape(8.dp))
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
                icon = Icons.Rounded.NotificationsActive,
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
                icon = Icons.Rounded.Schedule,
                title = "Báo cáo tài chính 21:00",
                subtitle = "Tự động tổng kết thu chi và gợi ý kế hoạch chi tiêu lúc 21:00 mỗi ngày",
                checked = uiState.dailyReportEnabled,
                onCheckedChange = viewModel::setDailyReportEnabled,
            )
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Rounded.PhoneAndroid,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 10.dp),
            ) {
                SettingsRowIcon(icon = Icons.Rounded.DarkMode)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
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
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    )
                }
            }
        }

        // Section 4: Quyền riêng tư
        SettingsSectionGroup(title = "Quyền riêng tư") {
            SettingsSwitchRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Ẩn số tiền",
                subtitle = "Che các con số thu chi và hạn mức trên màn hình chính",
                checked = uiState.hideAmounts,
                onCheckedChange = viewModel::setHideAmounts,
            )
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsRowIcon(icon = Icons.Rounded.Shield)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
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
        }

        // Section 5: Phát triển và kiểm thử (debug builds only)
        demoSection?.invoke()

        Spacer(modifier = Modifier.height(8.dp))
    }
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
private fun SettingsRowIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MoneySaverTheme.colors.subtleSurface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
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
        SettingsRowIcon(icon = icon)
        Spacer(modifier = Modifier.width(12.dp))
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
                .clip(RoundedCornerShape(8.dp))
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
    icon: ImageVector,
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
        SettingsRowIcon(icon = icon)
        Spacer(modifier = Modifier.width(12.dp))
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
