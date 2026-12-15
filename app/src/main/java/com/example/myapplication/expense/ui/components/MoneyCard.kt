package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
    val border = BorderStroke(1.dp, MoneySaverTheme.colors.border)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = RectangleShape,
            color = MoneySaverTheme.colors.cardSurface,
            border = border,
            shadowElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RectangleShape,
            color = MoneySaverTheme.colors.cardSurface,
            border = border,
            shadowElevation = 0.dp,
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

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RectangleShape,
        color = colors.heroSurface,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "CHÊNH LỆCH THU CHI · ${periodLabel.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.heroMuted,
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
                    maxFontSize = 36.sp,
                ),
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.18f),
                thickness = 1.dp,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroFlowMetric(
                    label = "Tổng thu",
                    amount = VndFormatter.formatAmount(totalIncomeVnd, hideAmounts),
                    accentBarColor = Color(0xFF4ADE80),
                    textColor = colors.heroOnSurface,
                    mutedColor = colors.heroMuted,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    color = Color.White.copy(alpha = 0.18f),
                    thickness = 1.dp,
                    modifier = Modifier.fillMaxHeight(),
                )
                HeroFlowMetric(
                    label = "Tổng chi",
                    amount = VndFormatter.formatAmount(totalExpenseVnd, hideAmounts),
                    accentBarColor = Color(0xFFFCA5A5),
                    textColor = colors.heroOnSurface,
                    mutedColor = colors.heroMuted,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeroFlowMetric(
    label: String,
    amount: String,
    accentBarColor: Color,
    textColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(32.dp)
                .background(accentBarColor),
        )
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
                style = MaterialTheme.typography.titleMedium.tabular.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
