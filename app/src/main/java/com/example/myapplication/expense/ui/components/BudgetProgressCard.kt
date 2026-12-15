package com.example.myapplication.expense.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular
import kotlin.math.roundToInt

@Composable
fun BudgetProgressCard(
    status: MonthlyBudgetStatus,
    editable: Boolean,
    hideAmounts: Boolean,
    onEditClick: () -> Unit,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MoneySaverTheme.colors
    FinancialSurfaceCard(
        modifier = modifier,
        onClick = if (editable) onEditClick else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryIconBadge(category = status.category)
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = status.category.displayNameVi,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (status.limitVnd == null) {
                    Text(
                        text = "Đã chi ${VndFormatter.formatAmount(status.spentVnd, hideAmounts)}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "${VndFormatter.formatAmount(status.spentVnd, hideAmounts)} / ${VndFormatter.formatAmount(status.limitVnd, hideAmounts)}",
                        style = MaterialTheme.typography.bodySmall.tabular,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (status.limitVnd != null) {
                val pct = ((status.spentVnd.toDouble() / status.limitVnd.toDouble()) * 100.0).roundToInt()
                val pctColor = when (status.alertLevel) {
                    BudgetAlertLevel.NORMAL -> MaterialTheme.colorScheme.primary
                    BudgetAlertLevel.NEAR -> colors.warning
                    BudgetAlertLevel.REACHED -> colors.warning
                    BudgetAlertLevel.OVER -> colors.expense
                }
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.titleMedium.tabular.copy(fontWeight = FontWeight.Bold),
                    color = pctColor,
                )
            } else if (editable) {
                FilledTonalButton(
                    onClick = onEditClick,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Đặt hạn mức")
                }
            }
        }

        if (status.limitVnd != null) {
            Spacer(modifier = Modifier.height(12.dp))

            val targetProgress = (status.spentVnd.toFloat() / status.limitVnd.toFloat()).coerceIn(0f, 1f)
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = tween(durationMillis = 300),
                label = "budgetProgress",
            )
            val barColor = when (status.alertLevel) {
                BudgetAlertLevel.NORMAL -> MaterialTheme.colorScheme.primary
                BudgetAlertLevel.NEAR -> colors.warning
                BudgetAlertLevel.REACHED -> colors.warning
                BudgetAlertLevel.OVER -> colors.expense
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.subtleSurface),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val (badgeIcon, badgeBg, badgeFg) = alertBadgeStyle(status.alertLevel)
                BudgetAlertBadge(
                    icon = badgeIcon,
                    text = status.alertLevel.displayNameVi,
                    background = badgeBg,
                    contentColor = badgeFg,
                )

                val deltaText = when {
                    (status.exceededVnd ?: 0L) > 0L ->
                        "Vượt ${VndFormatter.formatAmount(status.exceededVnd ?: 0L, hideAmounts)}"
                    else ->
                        "Còn lại ${VndFormatter.formatAmount(status.remainingVnd ?: 0L, hideAmounts)}"
                }
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.bodySmall.tabular.copy(fontWeight = FontWeight.Medium),
                    color = if ((status.exceededVnd ?: 0L) > 0L) colors.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (editable) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sửa hạn mức")
                    }
                    OutlinedButton(
                        onClick = onRemoveClick,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "Gỡ hạn mức",
                            color = colors.expense,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BudgetAlertBadge(
    icon: ImageVector,
    text: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
        )
    }
}

@Composable
fun alertBadgeStyle(level: BudgetAlertLevel): Triple<ImageVector, Color, Color> {
    val colors = MoneySaverTheme.colors
    return when (level) {
        BudgetAlertLevel.NORMAL -> Triple(
            Icons.Rounded.CheckCircle,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
        )
        BudgetAlertLevel.NEAR -> Triple(
            Icons.Rounded.WarningAmber,
            colors.warningContainer,
            colors.warning,
        )
        BudgetAlertLevel.REACHED -> Triple(
            Icons.Rounded.ErrorOutline,
            colors.warningContainer,
            colors.warning,
        )
        BudgetAlertLevel.OVER -> Triple(
            Icons.Rounded.ReportProblem,
            colors.expenseContainer,
            colors.expense,
        )
    }
}
