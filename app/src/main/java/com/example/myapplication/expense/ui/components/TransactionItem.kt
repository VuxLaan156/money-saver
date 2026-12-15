package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular

@Composable
fun TransactionItemRow(
    transaction: Transaction,
    hideAmounts: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDateInSubtitle: Boolean = false,
) {
    val isIncome = transaction.direction == TransactionDirection.INCOME
    val amountColor = if (isIncome) MoneySaverTheme.colors.income else MoneySaverTheme.colors.expense
    val timeText = if (showDateInSubtitle) {
        VndFormatter.formatDateTime(transaction.occurredAt)
    } else {
        VndFormatter.formatTimeOnly(transaction.occurredAt)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIconBadge(category = transaction.category)
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = transaction.description,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = transaction.category.displayNameVi,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (transaction.category == ExpenseCategory.UNCATEGORIZED) {
                        MoneySaverTheme.colors.warning
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "· $timeText",
                    style = MaterialTheme.typography.bodySmall.tabular,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (transaction.categorySource == CategorySource.AI) {
                    StatusMiniBadge(
                        text = "AI",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = VndFormatter.formatSignedAmount(transaction.amountVnd, isIncome, hideAmounts),
            style = MaterialTheme.typography.titleSmall.tabular.copy(fontWeight = FontWeight.Bold),
            color = amountColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatusMiniBadge(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
