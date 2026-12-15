package com.example.myapplication.expense.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.ui.theme.CategoryFoodColor
import com.example.myapplication.expense.ui.theme.CategoryIncomeColor
import com.example.myapplication.expense.ui.theme.CategoryOtherColor
import com.example.myapplication.expense.ui.theme.CategoryShoppingColor
import com.example.myapplication.expense.ui.theme.CategoryStudyColor
import com.example.myapplication.expense.ui.theme.CategoryTransportColor
import com.example.myapplication.expense.ui.theme.CategoryUncategorizedColor
import com.example.myapplication.expense.ui.theme.CategoryUtilitiesColor

data class CategoryUiSpec(
    val icon: ImageVector,
    val color: Color,
) {
    fun containerColor(isDark: Boolean): Color =
        color.copy(alpha = if (isDark) 0.20f else 0.12f)
}

fun ExpenseCategory.uiSpec(): CategoryUiSpec = when (this) {
    ExpenseCategory.FOOD_DINING -> CategoryUiSpec(
        icon = Icons.Rounded.Restaurant,
        color = CategoryFoodColor,
    )
    ExpenseCategory.TRANSPORTATION -> CategoryUiSpec(
        icon = Icons.Rounded.DirectionsCar,
        color = CategoryTransportColor,
    )
    ExpenseCategory.SHOPPING -> CategoryUiSpec(
        icon = Icons.Rounded.ShoppingBag,
        color = CategoryShoppingColor,
    )
    ExpenseCategory.STUDY -> CategoryUiSpec(
        icon = Icons.AutoMirrored.Rounded.MenuBook,
        color = CategoryStudyColor,
    )
    ExpenseCategory.UTILITIES -> CategoryUiSpec(
        icon = Icons.Rounded.Bolt,
        color = CategoryUtilitiesColor,
    )
    ExpenseCategory.OTHER -> CategoryUiSpec(
        icon = Icons.Rounded.Category,
        color = CategoryOtherColor,
    )
    ExpenseCategory.UNCATEGORIZED -> CategoryUiSpec(
        icon = Icons.AutoMirrored.Rounded.HelpOutline,
        color = CategoryUncategorizedColor,
    )
    ExpenseCategory.INCOME -> CategoryUiSpec(
        icon = Icons.Rounded.AccountBalanceWallet,
        color = CategoryIncomeColor,
    )
}
