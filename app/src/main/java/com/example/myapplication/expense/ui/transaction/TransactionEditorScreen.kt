package com.example.myapplication.expense.ui.transaction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.TransactionDirection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorScreen(
    transactionId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TransactionEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(transactionId) {
        viewModel.loadForEdit(transactionId)
    }

    LaunchedEffect(uiState.saved, uiState.deleted) {
        if (uiState.saved || uiState.deleted) {
            onDone()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = if (transactionId == null) "Thêm giao dịch thủ công" else "Chỉnh sửa giao dịch",
            style = MaterialTheme.typography.headlineSmall,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = uiState.direction == TransactionDirection.EXPENSE,
                onClick = { viewModel.onDirectionChange(TransactionDirection.EXPENSE) },
                label = { Text("Chi tiêu") },
            )
            FilterChip(
                selected = uiState.direction == TransactionDirection.INCOME,
                onClick = { viewModel.onDirectionChange(TransactionDirection.INCOME) },
                label = { Text("Thu nhập") },
            )
        }

        OutlinedTextField(
            value = uiState.amountInput,
            onValueChange = viewModel::onAmountChange,
            label = { Text("Số tiền (VND)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = uiState.descriptionInput,
            onValueChange = viewModel::onDescriptionChange,
            label = { Text("Mô tả") },
            modifier = Modifier.fillMaxWidth(),
        )

        if (uiState.direction == TransactionDirection.EXPENSE) {
            Text(
                text = "Danh mục chi (sửa danh mục sẽ tự học cho lần sau nếu nhận diện được người bán)",
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ExpenseCategory.selectableExpenseCategories.forEach { category ->
                    FilterChip(
                        selected = uiState.category == category,
                        onClick = { viewModel.onCategoryChange(category) },
                        label = { Text(category.displayNameVi) },
                    )
                }
            }
        } else {
            Text(
                text = "Nhóm: ${ExpenseCategory.INCOME.displayNameVi}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        uiState.errorMessage?.let { err ->
            Text(
                text = err,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDone,
                modifier = Modifier.weight(1f),
            ) {
                Text("Hủy")
            }
            Button(
                onClick = viewModel::save,
                modifier = Modifier.weight(1f),
            ) {
                Text("Lưu")
            }
        }

        if (transactionId != null) {
            Button(
                onClick = viewModel::delete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Xóa giao dịch")
            }
        }
    }
}
