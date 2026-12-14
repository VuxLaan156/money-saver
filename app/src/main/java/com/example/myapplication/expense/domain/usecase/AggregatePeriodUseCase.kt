package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.data.local.PeriodGranularity
import com.example.myapplication.expense.data.local.PeriodRange
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

data class CategoryBreakdownItem(
    val category: ExpenseCategory,
    val totalVnd: Long,
    val transactionCount: Int,
    val sharePercent: Double,
)

data class TrendBucketItem(
    val bucketIndex: Int,
    val label: String,
    val expenseVnd: Long,
    val incomeVnd: Long,
)

data class PeriodSummary(
    val period: PeriodRange,
    val totalIncomeVnd: Long,
    val totalExpenseVnd: Long,
    val netBalanceVnd: Long,
    val expenseBreakdown: List<CategoryBreakdownItem>,
    val trendBuckets: List<TrendBucketItem>,
    val transactionCount: Int,
)

@Singleton
class AggregatePeriodUseCase @Inject constructor() {

    fun aggregate(
        period: PeriodRange,
        transactions: List<Transaction>,
    ): PeriodSummary {
        val inPeriod = transactions.filter {
            it.occurredAt >= period.startInclusiveUtcMs && it.occurredAt < period.endExclusiveUtcMs
        }

        var totalIncome = 0L
        var totalExpense = 0L
        val byCategoryAmount = linkedMapOf<ExpenseCategory, Long>()
        val byCategoryCount = linkedMapOf<ExpenseCategory, Int>()
        val bucketExpense = linkedMapOf<Int, Long>()
        val bucketIncome = linkedMapOf<Int, Long>()

        for (tx in inPeriod) {
            val zoned = Instant.ofEpochMilli(tx.occurredAt).atZone(PeriodBoundsCalculator.VIETNAM_ZONE)
            val bucketKey = when (period.granularity) {
                PeriodGranularity.DAY -> zoned.hour
                PeriodGranularity.MONTH -> zoned.dayOfMonth
            }

            if (tx.direction == TransactionDirection.INCOME) {
                totalIncome = Math.addExact(totalIncome, tx.amountVnd)
                bucketIncome[bucketKey] = Math.addExact(bucketIncome[bucketKey] ?: 0L, tx.amountVnd)
            } else {
                totalExpense = Math.addExact(totalExpense, tx.amountVnd)
                byCategoryAmount[tx.category] =
                    Math.addExact(byCategoryAmount[tx.category] ?: 0L, tx.amountVnd)
                byCategoryCount[tx.category] = (byCategoryCount[tx.category] ?: 0) + 1
                bucketExpense[bucketKey] = Math.addExact(bucketExpense[bucketKey] ?: 0L, tx.amountVnd)
            }
        }

        val breakdown = byCategoryAmount.entries
            .sortedByDescending { it.value }
            .map { (category, amount) ->
                val share = if (totalExpense > 0L) (amount.toDouble() * 100.0) / totalExpense.toDouble() else 0.0
                CategoryBreakdownItem(
                    category = category,
                    totalVnd = amount,
                    transactionCount = byCategoryCount[category] ?: 0,
                    sharePercent = share,
                )
            }

        val allBucketKeys = (bucketExpense.keys + bucketIncome.keys).toSortedSet()
        val trend = allBucketKeys.map { key ->
            val label = when (period.granularity) {
                PeriodGranularity.DAY -> "${key}h"
                PeriodGranularity.MONTH -> "$key"
            }
            TrendBucketItem(
                bucketIndex = key,
                label = label,
                expenseVnd = bucketExpense[key] ?: 0L,
                incomeVnd = bucketIncome[key] ?: 0L,
            )
        }

        return PeriodSummary(
            period = period,
            totalIncomeVnd = totalIncome,
            totalExpenseVnd = totalExpense,
            netBalanceVnd = Math.subtractExact(totalIncome, totalExpense),
            expenseBreakdown = breakdown,
            trendBuckets = trend,
            transactionCount = inPeriod.size,
        )
    }
}
