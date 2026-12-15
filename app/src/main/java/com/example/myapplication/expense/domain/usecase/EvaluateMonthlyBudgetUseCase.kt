package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.MonthlyBudgetStatus
import java.math.BigInteger
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

sealed interface BudgetNotificationAction {
    data class PostAlert(
        val yearMonth: String,
        val category: ExpenseCategory,
        val limitVnd: Long,
        val spentVnd: Long,
        val alertLevel: BudgetAlertLevel,
    ) : BudgetNotificationAction

    data class CancelAlert(
        val yearMonth: String,
        val category: ExpenseCategory,
    ) : BudgetNotificationAction
}

data class BudgetTransitionResult(
    val newLevel: BudgetAlertLevel,
    val notificationAction: BudgetNotificationAction?,
)

/**
 * Pure domain evaluator implementing BR-09, BR-10, BR-11, BR-12 without floating-point rounding.
 */
@Singleton
class EvaluateMonthlyBudgetUseCase @Inject constructor() {

    /**
     * Exact integer comparison before rounding (BR-11):
     * - spent > limit -> OVER
     * - spent == limit -> REACHED
     * - spent * 5 >= limit * 4 (i.e. >= 80%) -> NEAR
     * - otherwise -> NORMAL
     */
    fun computeAlertLevel(spentVnd: Long, limitVnd: Long): BudgetAlertLevel {
        require(spentVnd >= 0L) { "spentVnd must be non-negative" }
        require(limitVnd > 0L) { "limitVnd must be positive" }

        if (spentVnd > limitVnd) return BudgetAlertLevel.OVER
        if (spentVnd == limitVnd) return BudgetAlertLevel.REACHED

        val lhs = BigInteger.valueOf(spentVnd).multiply(BigInteger.valueOf(5L))
        val rhs = BigInteger.valueOf(limitVnd).multiply(BigInteger.valueOf(4L))
        return if (lhs >= rhs) BudgetAlertLevel.NEAR else BudgetAlertLevel.NORMAL
    }

    fun isMonthEditable(yearMonth: YearMonth, nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        val currentMonth = PeriodBoundsCalculator.currentVietnamYearMonth(nowEpochMs)
        return !yearMonth.isBefore(currentMonth)
    }

    fun validateLimitInput(rawInput: String): Long? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        // Reject negative, decimal/fractional values, or non-integer formats (FR-009, A10).
        if (trimmed.startsWith("-") || trimmed.contains(".") || trimmed.contains(",")) {
            val normalized = trimmed.replace(".", "").replace(",", "")
            // Allow thousand-separator format ONLY when groups are strictly 3 digits (e.g. 1.000.000),
            // reject fractional input like "100.5" or "100,50".
            val thousandSepRegex = Regex("""^\d{1,3}([.,]\d{3})+$""")
            if (!thousandSepRegex.matches(trimmed)) return null
            val parsed = normalized.toLongOrNull() ?: return null
            return parsed.takeIf { it > 0L }
        }
        if (!trimmed.all { it.isDigit() }) return null
        val parsed = trimmed.toLongOrNull() ?: return null
        return parsed.takeIf { it > 0L }
    }

    fun buildStatus(
        yearMonth: String,
        category: ExpenseCategory,
        limitVnd: Long?,
        spentVnd: Long,
    ): MonthlyBudgetStatus {
        if (limitVnd == null) {
            return MonthlyBudgetStatus(
                yearMonth = yearMonth,
                category = category,
                limitVnd = null,
                spentVnd = spentVnd,
                alertLevel = BudgetAlertLevel.NORMAL,
                remainingVnd = null,
                exceededVnd = null,
            )
        }
        val level = computeAlertLevel(spentVnd = spentVnd, limitVnd = limitVnd)
        val remaining = if (spentVnd <= limitVnd) Math.subtractExact(limitVnd, spentVnd) else 0L
        val exceeded = if (spentVnd > limitVnd) Math.subtractExact(spentVnd, limitVnd) else 0L
        return MonthlyBudgetStatus(
            yearMonth = yearMonth,
            category = category,
            limitVnd = limitVnd,
            spentVnd = spentVnd,
            alertLevel = level,
            remainingVnd = remaining,
            exceededVnd = exceeded,
        )
    }

    /**
     * Evaluates state transition & Android notification action (BR-12):
     * - LIVE ledger + current Vietnam month only can trigger system notification.
     * - Escalation (new > previous): post notification for the highest reached level (1 alert even if jumping levels).
     * - Same level: no duplicate notification.
     * - Downgrade (new < previous): update stored alertLevel so future escalation can alert again; cancel/update notification.
     */
    fun evaluateTransition(
        budget: MonthlyBudget,
        spentVnd: Long,
        currentVietnamYearMonth: String,
    ): BudgetTransitionResult {
        val newLevel = computeAlertLevel(spentVnd = spentVnd, limitVnd = budget.limitVnd)
        val previousLevel = budget.alertLevel

        val eligibleForSystemNotification =
            budget.ledger == LedgerType.LIVE && budget.yearMonth == currentVietnamYearMonth

        if (!eligibleForSystemNotification) {
            return BudgetTransitionResult(newLevel = newLevel, notificationAction = null)
        }

        val action: BudgetNotificationAction? = when {
            newLevel.severity > previousLevel.severity -> BudgetNotificationAction.PostAlert(
                yearMonth = budget.yearMonth,
                category = budget.category,
                limitVnd = budget.limitVnd,
                spentVnd = spentVnd,
                alertLevel = newLevel,
            )
            newLevel.severity < previousLevel.severity -> {
                if (newLevel == BudgetAlertLevel.NORMAL) {
                    BudgetNotificationAction.CancelAlert(
                        yearMonth = budget.yearMonth,
                        category = budget.category,
                    )
                } else {
                    // Silent downgrade update or cancel previous higher-severity alert
                    BudgetNotificationAction.CancelAlert(
                        yearMonth = budget.yearMonth,
                        category = budget.category,
                    )
                }
            }
            else -> null
        }

        return BudgetTransitionResult(
            newLevel = newLevel,
            notificationAction = action,
        )
    }
}
