package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.YearMonth

class EvaluateMonthlyBudgetUseCaseTest {

    private val evaluator = EvaluateMonthlyBudgetUseCase()

    @Test
    fun scenarioA8ExactThresholdsAndNonRepeatingCumulativeAlerts() {
        val currentMonth = "2026-12"
        var budget = MonthlyBudget(
            ledger = LedgerType.LIVE,
            yearMonth = currentMonth,
            category = ExpenseCategory.FOOD_DINING,
            limitVnd = 1_000_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )

        val steps = listOf(
            799_999L to Pair(BudgetAlertLevel.NORMAL, 0),
            800_000L to Pair(BudgetAlertLevel.NEAR, 1),
            900_000L to Pair(BudgetAlertLevel.NEAR, 1),
            1_000_000L to Pair(BudgetAlertLevel.REACHED, 2),
            1_050_000L to Pair(BudgetAlertLevel.OVER, 3),
            // Replay / reopen at same spend must stay at 3
            1_050_000L to Pair(BudgetAlertLevel.OVER, 3),
        )

        var cumulativeAlerts = 0
        for ((spent, expected) in steps) {
            val transition = evaluator.evaluateTransition(budget, spent, currentMonth)
            if (transition.notificationAction is BudgetNotificationAction.PostAlert) {
                cumulativeAlerts++
            }
            budget = budget.copy(alertLevel = transition.newLevel)
            assertEquals("Level mismatch at spent=$spent", expected.first, budget.alertLevel)
            assertEquals("Alert count mismatch at spent=$spent", expected.second, cumulativeAlerts)
        }

        val status = evaluator.buildStatus(currentMonth, ExpenseCategory.FOOD_DINING, 1_000_000L, 1_050_000L)
        assertEquals(BudgetAlertLevel.OVER, status.alertLevel)
        assertEquals(50_000L, status.exceededVnd)
    }

    @Test
    fun scenarioA9JumpingDirectlyToOverSendsSingleHighestAlertAndDeleteClearsAlert() {
        val currentMonth = "2026-12"
        val transportBudget = MonthlyBudget(
            ledger = LedgerType.LIVE,
            yearMonth = currentMonth,
            category = ExpenseCategory.TRANSPORTATION,
            limitVnd = 300_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )

        // Move 800,000 VND directly into Transportation (jumps NORMAL -> OVER by 500,000)
        val jumpTransition = evaluator.evaluateTransition(transportBudget, 800_000L, currentMonth)
        assertEquals(BudgetAlertLevel.OVER, jumpTransition.newLevel)
        assertTrue(jumpTransition.notificationAction is BudgetNotificationAction.PostAlert)
        val post = jumpTransition.notificationAction as BudgetNotificationAction.PostAlert
        assertEquals(BudgetAlertLevel.OVER, post.alertLevel)
        assertEquals(500_000L, post.spentVnd - post.limitVnd)

        // Delete the 800,000 VND transaction -> back to 0, cancels alert and resets level
        val updatedBudget = transportBudget.copy(alertLevel = jumpTransition.newLevel)
        val clearTransition = evaluator.evaluateTransition(updatedBudget, 0L, currentMonth)
        assertEquals(BudgetAlertLevel.NORMAL, clearTransition.newLevel)
        assertTrue(clearTransition.notificationAction is BudgetNotificationAction.CancelAlert)
    }

    @Test
    fun scenarioA10ValidatesLimitInputAndBlocksSystemAlertsInDemoMode() {
        assertNull(evaluator.validateLimitInput(""))
        assertNull(evaluator.validateLimitInput("   "))
        assertNull(evaluator.validateLimitInput("0"))
        assertNull(evaluator.validateLimitInput("-100000"))
        assertNull(evaluator.validateLimitInput("100000.5"))
        assertNull(evaluator.validateLimitInput("100000,50"))
        assertEquals(300_000L, evaluator.validateLimitInput("300000"))
        assertEquals(1_000_000L, evaluator.validateLimitInput("1.000.000"))

        val status = evaluator.buildStatus("2026-12", ExpenseCategory.FOOD_DINING, 300_000L, 250_000L)
        assertEquals(BudgetAlertLevel.NEAR, status.alertLevel)
        assertEquals(50_000L, status.remainingVnd)

        // Demo ledger must never trigger system notification even when crossing threshold
        val demoBudget = MonthlyBudget(
            ledger = LedgerType.DEMO,
            yearMonth = "2026-12",
            category = ExpenseCategory.FOOD_DINING,
            limitVnd = 300_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )
        val demoTransition = evaluator.evaluateTransition(demoBudget, 250_000L, "2026-12")
        assertEquals(BudgetAlertLevel.NEAR, demoTransition.newLevel)
        assertNull(demoTransition.notificationAction)
    }

    @Test
    fun scenarioA11DelayedPreviousMonthTransactionUpdatesPastMonthWithoutSystemNotification() {
        val currentMonth = "2026-12"
        val prevMonth = "2026-11"
        val nowDecFirst = OffsetDateTime.parse("2026-12-01T00:01:00+07:00").toInstant().toEpochMilli()

        assertFalse(evaluator.isMonthEditable(YearMonth.of(2026, 11), nowDecFirst))
        assertTrue(evaluator.isMonthEditable(YearMonth.of(2026, 12), nowDecFirst))
        assertTrue(evaluator.isMonthEditable(YearMonth.of(2027, 1), nowDecFirst))

        val prevTxMs = OffsetDateTime.parse("2026-11-30T23:59:00+07:00").toInstant().toEpochMilli()
        assertEquals(prevMonth, PeriodBoundsCalculator.yearMonthKeyForEpochMs(prevTxMs))

        val prevBudget = MonthlyBudget(
            ledger = LedgerType.LIVE,
            yearMonth = prevMonth,
            category = ExpenseCategory.FOOD_DINING,
            limitVnd = 100_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )
        val prevTransition = evaluator.evaluateTransition(prevBudget, 90_000L, currentMonth)
        assertEquals(BudgetAlertLevel.NEAR, prevTransition.newLevel)
        assertNull("Past month must never emit system notification", prevTransition.notificationAction)

        // Fallback receivedAt in current month DOES emit once
        val currBudget = MonthlyBudget(
            ledger = LedgerType.LIVE,
            yearMonth = currentMonth,
            category = ExpenseCategory.FOOD_DINING,
            limitVnd = 100_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )
        val currTransition = evaluator.evaluateTransition(currBudget, 90_000L, currentMonth)
        assertEquals(BudgetAlertLevel.NEAR, currTransition.newLevel)
        assertNotNull(currTransition.notificationAction)
    }

    @Test
    fun downgradeThenReEscalateAllowsReAlertingPerBr12() {
        val currentMonth = "2026-12"
        val budget = MonthlyBudget(
            ledger = LedgerType.LIVE,
            yearMonth = currentMonth,
            category = ExpenseCategory.FOOD_DINING,
            limitVnd = 1_000_000L,
            alertLevel = BudgetAlertLevel.NORMAL,
        )

        val firstAlert = evaluator.evaluateTransition(budget, 850_000L, currentMonth)
        assertEquals(BudgetAlertLevel.NEAR, firstAlert.newLevel)
        assertTrue(firstAlert.notificationAction is BudgetNotificationAction.PostAlert)

        val downgraded = evaluator.evaluateTransition(
            budget.copy(alertLevel = firstAlert.newLevel),
            500_000L,
            currentMonth,
        )
        assertEquals(BudgetAlertLevel.NORMAL, downgraded.newLevel)
        assertTrue(downgraded.notificationAction is BudgetNotificationAction.CancelAlert)

        val reEscalated = evaluator.evaluateTransition(
            budget.copy(alertLevel = downgraded.newLevel),
            850_000L,
            currentMonth,
        )
        assertEquals(BudgetAlertLevel.NEAR, reEscalated.newLevel)
        assertTrue(reEscalated.notificationAction is BudgetNotificationAction.PostAlert)
    }
}
