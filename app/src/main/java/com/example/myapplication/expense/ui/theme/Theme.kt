package com.example.myapplication.expense.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class MoneySaverExtendedColors(
    val isDark: Boolean,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val border: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroOnSurface: Color,
    val heroMuted: Color,
    val cardSurface: Color,
    val subtleSurface: Color,
)

private val LightExtendedColors = MoneySaverExtendedColors(
    isDark = false,
    income = IncomeGreen,
    incomeContainer = IncomeGreenContainerLight,
    expense = ExpenseRed,
    expenseContainer = ExpenseRedContainerLight,
    warning = WarningAmber,
    warningContainer = WarningAmberContainerLight,
    border = LightBorder,
    heroStart = EmeraldPrimary,
    heroEnd = EmeraldDark,
    heroOnSurface = Color.White,
    heroMuted = Color(0xFFD1FAE5),
    cardSurface = LightSurface,
    subtleSurface = LightSurfaceVariant,
)

private val DarkExtendedColors = MoneySaverExtendedColors(
    isDark = true,
    income = IncomeGreenDark,
    incomeContainer = IncomeGreenContainerDark,
    expense = ExpenseRedDark,
    expenseContainer = ExpenseRedContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    border = DarkBorder,
    heroStart = Color(0xFF065F46),
    heroEnd = Color(0xFF043A2C),
    heroOnSurface = Color(0xFFF9FAFB),
    heroMuted = Color(0xFFA7F3D0),
    cardSurface = DarkSurface,
    subtleSurface = DarkSurfaceVariant,
)

val LocalMoneySaverColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldLight,
    onPrimaryContainer = EmeraldDark,
    secondary = EmeraldDark,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = WarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = WarningAmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorder,
    error = ExpenseRed,
    onError = Color.White,
    errorContainer = ExpenseRedContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color(0xFF042F22),
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF042F22),
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = WarningAmberDark,
    onTertiary = Color(0xFF3A2A10),
    tertiaryContainer = WarningAmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = ExpenseRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = ExpenseRedContainerDark,
    onErrorContainer = Color(0xFFFECACA),
)

@Composable
fun MoneySaverTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val spacing = MoneySaverSpacing()

    CompositionLocalProvider(
        LocalMoneySaverColors provides extendedColors,
        LocalSpacing provides spacing,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoneySaverTypography,
            shapes = MoneySaverShapes,
            content = content,
        )
    }
}

private val LocalSpacing = LocalMoneySaverSpacing

object MoneySaverTheme {
    val colors: MoneySaverExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalMoneySaverColors.current

    val spacing: MoneySaverSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalMoneySaverSpacing.current
}
