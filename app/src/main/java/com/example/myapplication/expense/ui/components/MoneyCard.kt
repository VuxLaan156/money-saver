package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.expense.ui.common.VndFormatter
import com.example.myapplication.expense.ui.theme.MoneySaverTheme
import com.example.myapplication.expense.ui.theme.tabular

@Composable
fun FinancialSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, MoneySaverTheme.colors.border)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MoneySaverTheme.colors.cardSurface,
            border = border,
            shadowElevation = if (MoneySaverTheme.colors.isDark) 0.dp else 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = MoneySaverTheme.colors.cardSurface,
            border = border,
            shadowElevation = if (MoneySaverTheme.colors.isDark) 0.dp else 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
    }
}

@Composable
fun EmeraldHeroSummaryCard(
    totalIncomeVnd: Long,
    totalExpenseVnd: Long,
    netBalanceVnd: Long,
    hideAmounts: Boolean,
    periodLabel: String,
    modifier: Modifier = Modifier,
    onToggleHideAmounts: (() -> Unit)? = null,
) {
    val colors = MoneySaverTheme.colors
    val shape = RoundedCornerShape(24.dp)
    val brush = Brush.linearGradient(
        colors = listOf(colors.heroStart, colors.heroEnd),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = Color.Transparent,
        shadowElevation = if (colors.isDark) 2.dp else 6.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(brush)
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Chênh lệch thu chi",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.heroMuted,
                        )
                        Text(
                            text = "Dòng tiền $periodLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.heroMuted.copy(alpha = 0.8f),
                        )
                    }
                    if (onToggleHideAmounts != null) {
                        IconButton(
                            onClick = onToggleHideAmounts,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (hideAmounts) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (hideAmounts) "Hiện số tiền" else "Ẩn số tiền",
                                tint = colors.heroOnSurface,
                            )
                        }
                    }
                }

                BasicText(
                    text = VndFormatter.formatSignedNet(netBalanceVnd, hideAmounts),
                    style = MaterialTheme.typography.displaySmall.tabular.copy(
                        color = colors.heroOnSurface,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 22.sp,
                        maxFontSize = 34.sp,
                    ),
                )

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.16f),
                    thickness = 1.dp,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HeroFlowMetric(
                        label = "Tổng thu",
                        amount = VndFormatter.formatAmount(totalIncomeVnd, hideAmounts),
                        icon = Icons.Rounded.ArrowDownward,
                        badgeBg = Color(0xFF22C55E).copy(alpha = 0.24f),
                        iconTint = Color(0xFFBBF7D0),
                        textColor = colors.heroOnSurface,
                        mutedColor = colors.heroMuted,
                        modifier = Modifier.weight(1f),
                    )
                    HeroFlowMetric(
                        label = "Tổng chi",
                        amount = VndFormatter.formatAmount(totalExpenseVnd, hideAmounts),
                        icon = Icons.Rounded.ArrowUpward,
                        badgeBg = Color(0xFFEF4444).copy(alpha = 0.24f),
                        iconTint = Color(0xFFFECACA),
                        textColor = colors.heroOnSurface,
                        mutedColor = colors.heroMuted,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroFlowMetric(
    label: String,
    amount: String,
    icon: ImageVector,
    badgeBg: Color,
    iconTint: Color,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = mutedColor,
                maxLines = 1,
            )
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall.tabular,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
