package com.example.myapplication.expense.ui.transaction

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter

@Composable
fun TransactionLedgerScreen(
    modifier: Modifier = Modifier,
    initialCategoryFilter: ExpenseCategory? = null,
    period: LongRange = Long.MIN_VALUE..Long.MAX_VALUE,
    onClearFilter: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onTransactionClick: (Transaction) -> Unit = {},
    viewModel: TransactionLedgerViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val effectiveTransactions = if (initialCategoryFilter != null) {
        uiState.transactions.filter { it.category == initialCategoryFilter && it.occurredAt in period }
    } else {
        uiState.transactions
    }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = "Thêm giao dịch thủ công")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (uiState.activeLedger == LedgerType.DEMO) {
                        "Sổ giao dịch (DEMO)"
                    } else {
                        "Sổ giao dịch"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                )
                val activeFilter = initialCategoryFilter
                if (activeFilter != null) {
                    AssistChip(
                        onClick = onClearFilter,
                        label = { Text(activeFilter.displayNameVi) },
                    )
                }
            }

            if (effectiveTransactions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Chưa có giao dịch nào trong sổ. Bạn có thể cấp quyền đọc thông báo hoặc nhấn + để thêm thủ công.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(effectiveTransactions, key = { it.id }) { tx ->
                        TransactionRowCard(
                            transaction = tx,
                            onClick = { onTransactionClick(tx) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionRowCard(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isIncome = transaction.direction == TransactionDirection.INCOME
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = transaction.description,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${transaction.category.displayNameVi} • ${VndFormatter.formatDateTime(transaction.occurredAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = VndFormatter.formatSignedAmount(transaction.amountVnd, isIncome),
                style = MaterialTheme.typography.titleMedium,
                color = if (isIncome) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        }
    }
}
