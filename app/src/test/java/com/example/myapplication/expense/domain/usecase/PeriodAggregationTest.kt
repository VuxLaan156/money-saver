package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime
import java.time.YearMonth

class PeriodAggregationTest {

    private val aggregator = AggregatePeriodUseCase()

    private fun tx(
        direction: TransactionDirection,
        amount: Long,
        isoTime: String,
        category: ExpenseCategory,
    ) = Transaction(
        ledger = LedgerType.LIVE,
        origin = TransactionOrigin.MANUAL,
        sourceId = null,
        eventFingerprint = null,
        direction = direction,
        amountVnd = amount,
        occurredAt = OffsetDateTime.parse(isoTime).toInstant().toEpochMilli(),
        description = "Test",
        merchantKey = null,
        category = category,
        categorySource = if (direction == TransactionDirection.INCOME) {
            CategorySource.INCOME
        } else {
            CategorySource.MANUAL
        },
    )

    @Test
    fun scenarioA5RespectsMidnightBoundaryAndIncludesUncategorizedInExpenseTotal() {
        val decRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2026, 12))
        val janRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2027, 1))
        val febRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2027, 2))

        val all = listOf(
            tx(TransactionDirection.INCOME, 200_000L, "2026-12-10T09:00:00+07:00", ExpenseCategory.INCOME),
            tx(TransactionDirection.EXPENSE, 45_000L, "2026-12-14T12:00:00+07:00", ExpenseCategory.FOOD_DINING),
            tx(TransactionDirection.EXPENSE, 10_000L, "2026-12-31T23:59:59+07:00", ExpenseCategory.UNCATEGORIZED),
            tx(TransactionDirection.EXPENSE, 30_000L, "2027-01-01T00:00:00+07:00", ExpenseCategory.TRANSPORTATION),
        )

        val decSummary = aggregator.aggregate(decRange, all)
        assertEquals(200_000L, decSummary.totalIncomeVnd)
        assertEquals(55_000L, decSummary.totalExpenseVnd)
        assertEquals(145_000L, decSummary.netBalanceVnd)
        assertEquals(2, decSummary.expenseBreakdown.size)
        assertTrue(decSummary.expenseBreakdown.any { it.category == ExpenseCategory.FOOD_DINING && it.totalVnd == 45_000L })
        assertTrue(decSummary.expenseBreakdown.any { it.category == ExpenseCategory.UNCATEGORIZED && it.totalVnd == 10_000L })

        val janSummary = aggregator.aggregate(janRange, all)
        assertEquals(0L, janSummary.totalIncomeVnd)
        assertEquals(30_000L, janSummary.totalExpenseVnd)
        assertEquals(-30_000L, janSummary.netBalanceVnd)

        val emptySummary = aggregator.aggregate(febRange, all)
        assertEquals(0L, emptySummary.totalIncomeVnd)
        assertEquals(0L, emptySummary.totalExpenseVnd)
        assertEquals(0L, emptySummary.netBalanceVnd)
        assertTrue(emptySummary.expenseBreakdown.isEmpty())
    }

    @Test
    fun integerOverflowIsDetectedByMathAddExact() {
        val decRange = PeriodBoundsCalculator.forMonth(YearMonth.of(2026, 12))
        val overflowTx = listOf(
            tx(TransactionDirection.EXPENSE, Long.MAX_VALUE, "2026-12-10T10:00:00+07:00", ExpenseCategory.OTHER),
            tx(TransactionDirection.EXPENSE, 1L, "2026-12-10T11:00:00+07:00", ExpenseCategory.OTHER),
        )
        assertThrows(ArithmeticException::class.java) {
            aggregator.aggregate(decRange, overflowTx)
        }
    }
}
