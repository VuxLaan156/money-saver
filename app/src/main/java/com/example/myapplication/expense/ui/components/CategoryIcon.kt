package com.example.myapplication.expense.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.ui.common.uiSpec

@Suppress("UNUSED_PARAMETER")
@Composable
fun CategoryIconBadge(
    category: ExpenseCategory,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    cornerRadius: Dp = 0.dp,
) {
    val spec = category.uiSpec()
    Box(
        modifier = modifier
            .width(4.dp)
            .height((size * 0.72f).coerceAtLeast(24.dp))
            .background(spec.color)
            .semantics { contentDescription = category.displayNameVi },
    )
}
