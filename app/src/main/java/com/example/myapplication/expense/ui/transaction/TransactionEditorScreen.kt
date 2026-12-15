package com.example.myapplication.expense.ui.transaction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.common.uiSpec
import com.example.myapplication.expense.ui.components.CategoryIconBadge
import com.example.myapplication.expense.ui.components.FinancialSurfaceCard
import com.example.myapplication.expense.ui.components.HeroMoneyInputField
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    transactionId: String?,
    onDone: (String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TransactionEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(transactionId) {
        viewModel.loadForEdit(transactionId)
    }

    LaunchedEffect(uiState.saved, uiState.deleted) {
        when {
            uiState.deleted -> onDone("Đã xóa giao dịch")
            uiState.saved -> onDone(
                if (transactionId == null) "Đã thêm giao dịch" else "Đã cập nhật giao dịch",
            )
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = if (transactionId == null) "Thêm giao dịch" else "Chỉnh sửa giao dịch",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { onDone(null) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Quay lại",
                        )
                    }
                },
                actions = {
                    if (transactionId != null) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Xóa giao dịch",
                                tint = MoneySaverTheme.colors.expense,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 12.dp),
                ) {
                    Button(
                        onClick = viewModel::save,
                        enabled = !uiState.isSubmitting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(
                            text = if (uiState.isSubmitting) "Đang lưu..." else "Lưu giao dịch",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MoneySaverTheme.spacing.screenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Amount (Priority 1)
            FinancialSurfaceCard {
                HeroMoneyInputField(
                    value = uiState.amountInput,
                    onValueChange = viewModel::onAmountChange,
                    label = "Số tiền (VND)",
                    isError = uiState.errorMessage?.contains("Số tiền") == true,
                    imeAction = ImeAction.Next,
                )
                if (transactionId == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            35_000L to "35.000 ₫",
                            50_000L to "50.000 ₫",
                            100_000L to "100.000 ₫",
                            200_000L to "200.000 ₫",
                            500_000L to "500.000 ₫",
                        ).forEach { (amount, label) ->
                            AssistChip(
                                onClick = { viewModel.applyQuickAmount(amount) },
                                label = { Text(label) },
                                shape = RoundedCornerShape(10.dp),
                            )
                        }
                    }
                }
            }

            // 2. Direction (Priority 2)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val isExpense = uiState.direction == TransactionDirection.EXPENSE
                SegmentedButton(
                    selected = isExpense,
                    onClick = { viewModel.onDirectionChange(TransactionDirection.EXPENSE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = { Text("Chi tiêu") },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
                SegmentedButton(
                    selected = !isExpense,
                    onClick = { viewModel.onDirectionChange(TransactionDirection.INCOME) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = { Text("Thu nhập") },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }

            // 3. Category Icon Grid (Priority 3)
            FinancialSurfaceCard {
                if (uiState.direction == TransactionDirection.EXPENSE) {
                    Text(
                        text = "Danh mục chi tiêu",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Chọn hoặc sửa danh mục sẽ tự ghi nhớ cho lần sau nếu nhận diện được người bán",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    CategorySelectionGrid(
                        categories = ExpenseCategory.selectableExpenseCategories,
                        selectedCategory = uiState.category,
                        onSelectCategory = viewModel::onCategoryChange,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryIconBadge(category = ExpenseCategory.INCOME)
                        Column {
                            Text(
                                text = "Nhóm: ${ExpenseCategory.INCOME.displayNameVi}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Khoản thu luôn được xếp vào nhóm Thu nhập",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 4. Description (Priority 4)
            FinancialSurfaceCard {
                androidx.compose.material3.OutlinedTextField(
                    value = uiState.descriptionInput,
                    onValueChange = viewModel::onDescriptionChange,
                    label = { Text("Mô tả") },
                    placeholder = { Text("VD: Highlands Coffee, Grab, Tiền trọ...") },
                    isError = uiState.errorMessage?.contains("mô tả") == true,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 5. Date & Time (Priority 5)
                Text(
                    text = "Thời điểm giao dịch",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateTimeChipButton(
                        icon = Icons.Rounded.CalendarToday,
                        text = VndFormatter.formatDateOnly(uiState.occurredAt),
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                    )
                    DateTimeChipButton(
                        icon = Icons.Rounded.AccessTime,
                        text = VndFormatter.formatTimeOnly(uiState.occurredAt),
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(0.8f),
                    )
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MoneySaverTheme.colors.expenseContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        color = MoneySaverTheme.colors.expense,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (transactionId != null) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MoneySaverTheme.colors.expense,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Xóa giao dịch",
                        color = MoneySaverTheme.colors.expense,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showDatePicker) {
        val currentDate = Instant.ofEpochMilli(uiState.occurredAt)
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            .toLocalDate()
        val initialUtcMillis = currentDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            val pickedDate = Instant.ofEpochMilli(utcMs)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            viewModel.updateVietnamDate(pickedDate)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Chọn")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Hủy")
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val currentZoned = Instant.ofEpochMilli(uiState.occurredAt)
            .atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
        val timePickerState = rememberTimePickerState(
            initialHour = currentZoned.hour,
            initialMinute = currentZoned.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Chọn giờ giao dịch") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateVietnamTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text("Xong")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Hủy")
                }
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Xóa giao dịch?") },
            text = { Text("Giao dịch này sẽ bị xóa khỏi sổ và số liệu tổng hợp, ngân sách sẽ được tính lại.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete()
                    },
                ) {
                    Text("Xóa", color = MoneySaverTheme.colors.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Hủy")
                }
            },
        )
    }
}

@Composable
private fun CategorySelectionGrid(
    categories: List<ExpenseCategory>,
    selectedCategory: ExpenseCategory,
    onSelectCategory: (ExpenseCategory) -> Unit,
) {
    val rows = categories.chunked(3)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowCategories ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowCategories.forEach { category ->
                    val selected = category == selectedCategory
                    val spec = category.uiSpec()
                    Surface(
                        onClick = { onSelectCategory(category) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            spec.containerColor(MoneySaverTheme.colors.isDark)
                        } else {
                            MoneySaverTheme.colors.subtleSurface.copy(alpha = 0.5f)
                        },
                        border = if (selected) {
                            BorderStroke(1.5.dp, spec.color)
                        } else {
                            BorderStroke(1.dp, MoneySaverTheme.colors.border)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 76.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = null,
                                tint = if (selected) spec.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = category.displayNameVi,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) spec.color else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                repeat(3 - rowCategories.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DateTimeChipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MoneySaverTheme.colors.subtleSurface.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MoneySaverTheme.colors.border),
        modifier = modifier.defaultMinSize(minHeight = 48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
