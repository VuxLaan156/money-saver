package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.ui.common.uiSpec
import com.example.myapplication.expense.ui.theme.MoneySaverTheme

@Composable
fun CategoryIconBadge(
    category: ExpenseCategory,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 14.dp,
) {
    val spec = category.uiSpec()
    val isDark = MoneySaverTheme.colors.isDark
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(spec.containerColor(isDark)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = spec.icon,
            contentDescription = category.displayNameVi,
            tint = spec.color,
            modifier = Modifier.size(iconSize),
        )
    }
}
