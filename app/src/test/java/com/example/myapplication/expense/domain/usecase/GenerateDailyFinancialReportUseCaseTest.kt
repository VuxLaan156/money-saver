package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.service.DailyReportScheduler
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class GenerateDailyFinancialReportUseCaseTest {

    private val useCase = GenerateDailyFinancialReportUseCase(EvaluateMonthlyBudgetUseCase())

    @Test
    fun generatesActionableAdviceForOverAndNearBudgetsWithDailyCap() {
        val now21h = OffsetDateTime.parse("2026-12-15T21:00:00+07:00").toInstant().toEpochMilli()
        val txs = listOf(
            Transaction(
                ledger = LedgerType.DEMO,
                origin = TransactionOrigin.SIMULATED,
                sourceId = "TECHCOMBANK",
                eventFingerprint = "1",
                direction = TransactionDirection.INCOME,
                amountVnd = 3_000_000L,
                occurredAt = OffsetDateTime.parse("2026-12-05T08:00:00+07:00").toInstant().toEpochMilli(),
                description = "Gia đình gửi tiền",
                merchantKey = null,
                category = ExpenseCategory.INCOME,
                categorySource = CategorySource.INCOME,
            ),
            Transaction(
                ledger = LedgerType.DEMO,
                origin = TransactionOrigin.SIMULATED,
                sourceId = "VIETCOMBANK",
                eventFingerprint = "2",
                direction = TransactionDirection.EXPENSE,
                amountVnd = 550_000L,
                occurredAt = OffsetDateTime.parse("2026-12-15T10:00:00+07:00").toInstant().toEpochMilli(),
                description = "Shopee",
                merchantKey = "shopee",
                category = ExpenseCategory.SHOPPING,
                categorySource = CategorySource.KEYWORD,
            ),
            Transaction(
                ledger = LedgerType.DEMO,
                origin = TransactionOrigin.SIMULATED,
                sourceId = "VIETCOMBANK",
                eventFingerprint = "3",
                direction = TransactionDirection.EXPENSE,
                amountVnd = 850_000L,
                occurredAt = OffsetDateTime.parse("2026-12-15T18:30:00+07:00").toInstant().toEpochMilli(),
                description = "Highlands Coffee",
                merchantKey = "highlands_coffee",
                category = ExpenseCategory.FOOD_DINING,
                categorySource = CategorySource.KEYWORD,
            ),
        )
        val budgets = listOf(
            MonthlyBudget(LedgerType.DEMO, "2026-12", ExpenseCategory.SHOPPING, 500_000L),
            MonthlyBudget(LedgerType.DEMO, "2026-12", ExpenseCategory.FOOD_DINING, 1_000_000L),
        )

        val report = useCase.generate(now21h, txs, budgets)
        assertEquals("15/12/2026", report.reportDateLabelVi)
        assertEquals(1_400_000L, report.todayExpenseVnd)
        assertEquals(0L, report.todayIncomeVnd)
        assertEquals(16, report.remainingDaysInMonth)
        assertTrue(report.notificationTitle.contains("1.400.000"))
        assertTrue(report.adviceItems.any { it.contains("Mua sắm") && it.contains("vượt") })
        assertTrue(report.adviceItems.any { it.contains("Ăn uống") && it.contains("tối đa") })
    }

    @Test
    fun schedulesNext21hInVietnamTimezoneCorrectly() {
        val before21h = OffsetDateTime.parse("2026-12-15T20:45:00+07:00").toInstant().toEpochMilli()
        val expectedSameDay = OffsetDateTime.parse("2026-12-15T21:00:00+07:00").toInstant().toEpochMilli()
        assertEquals(expectedSameDay, DailyReportScheduler.computeNext21hEpochMs(before21h))

        val atOrAfter21h = OffsetDateTime.parse("2026-12-15T21:00:00+07:00").toInstant().toEpochMilli()
        val expectedNextDay = OffsetDateTime.parse("2026-12-16T21:00:00+07:00").toInstant().toEpochMilli()
        assertEquals(expectedNextDay, DailyReportScheduler.computeNext21hEpochMs(atOrAfter21h))
    }
}
