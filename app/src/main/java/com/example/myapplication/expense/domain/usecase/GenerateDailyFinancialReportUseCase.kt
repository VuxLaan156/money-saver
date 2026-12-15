package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.local.PeriodBoundsCalculator
import com.example.myapplication.expense.domain.model.BudgetAlertLevel
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.ui.common.VndFormatter
import java.time.Instant
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class DailyFinancialReport(
    val reportDateLabelVi: String,
    val monthLabelVi: String,
    val todayExpenseVnd: Long,
    val todayIncomeVnd: Long,
    val todayTransactionCount: Int,
    val monthExpenseVnd: Long,
    val monthIncomeVnd: Long,
    val monthNetVnd: Long,
    val remainingDaysInMonth: Int,
    val safeDailySpendVnd: Long?,
    val topCategoryNameVi: String?,
    val topCategorySpentVnd: Long,
    val notificationTitle: String,
    val notificationSummary: String,
    val adviceItems: List<String>,
)

@Singleton
class GenerateDailyFinancialReportUseCase @Inject constructor(
    private val budgetEvaluator: EvaluateMonthlyBudgetUseCase,
) {
    private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun generate(
        nowEpochMs: Long,
        monthTransactions: List<Transaction>,
        monthBudgets: List<MonthlyBudget>,
    ): DailyFinancialReport {
        val today = PeriodBoundsCalculator.currentVietnamDate(nowEpochMs)
        val yearMonth = YearMonth.from(today)
        val todayBounds = PeriodBoundsCalculator.forDay(today)
        val monthBounds = PeriodBoundsCalculator.forMonth(yearMonth)
        val remainingDays = (yearMonth.lengthOfMonth() - today.dayOfMonth).coerceAtLeast(1)

        var todayExpense = 0L
        var todayIncome = 0L
        var todayCount = 0
        var monthExpense = 0L
        var monthIncome = 0L
        var uncategorizedCount = 0
        val spentByCategory = linkedMapOf<ExpenseCategory, Long>()

        for (tx in monthTransactions) {
            if (tx.occurredAt < monthBounds.startInclusiveUtcMs || tx.occurredAt >= monthBounds.endExclusiveUtcMs) {
                continue
            }
            val isToday = tx.occurredAt >= todayBounds.startInclusiveUtcMs && tx.occurredAt < todayBounds.endExclusiveUtcMs
            if (isToday) {
                todayCount++
            }
            if (tx.direction == TransactionDirection.INCOME) {
                monthIncome = Math.addExact(monthIncome, tx.amountVnd)
                if (isToday) {
                    todayIncome = Math.addExact(todayIncome, tx.amountVnd)
                }
            } else {
                monthExpense = Math.addExact(monthExpense, tx.amountVnd)
                if (isToday) {
                    todayExpense = Math.addExact(todayExpense, tx.amountVnd)
                }
                if (tx.category == ExpenseCategory.UNCATEGORIZED) {
                    uncategorizedCount++
                }
                spentByCategory[tx.category] = Math.addExact(spentByCategory[tx.category] ?: 0L, tx.amountVnd)
            }
        }

        val monthNet = Math.subtractExact(monthIncome, monthExpense)
        val topExpenseEntry = spentByCategory.entries
            .filter { it.key != ExpenseCategory.UNCATEGORIZED }
            .maxByOrNull { it.value }

        val statuses = monthBudgets.map { budget ->
            budgetEvaluator.buildStatus(
                yearMonth = monthBounds.yearMonthKey,
                category = budget.category,
                limitVnd = budget.limitVnd,
                spentVnd = spentByCategory[budget.category] ?: 0L,
            )
        }

        var totalBudgetLimit = 0L
        var totalBudgetSpent = 0L
        for (b in monthBudgets) {
            totalBudgetLimit = Math.addExact(totalBudgetLimit, b.limitVnd)
            totalBudgetSpent = Math.addExact(totalBudgetSpent, spentByCategory[b.category] ?: 0L)
        }
        val remainingOverallBudget = (totalBudgetLimit - totalBudgetSpent).coerceAtLeast(0L)
        val safeDailySpend = if (monthBudgets.isNotEmpty()) {
            remainingOverallBudget / remainingDays.toLong()
        } else {
            null
        }

        val advice = mutableListOf<String>()
        val overItems = statuses.filter { it.alertLevel == BudgetAlertLevel.OVER }
        val nearOrReachedItems = statuses.filter {
            it.alertLevel == BudgetAlertLevel.NEAR || it.alertLevel == BudgetAlertLevel.REACHED
        }

        if (overItems.isNotEmpty()) {
            val worst = overItems.maxByOrNull { it.exceededVnd ?: 0L }!!
            advice.add(
                "${worst.category.displayNameVi} đã vượt hạn mức ${VndFormatter.formatAmount(worst.exceededVnd ?: 0L)}. Nên tạm dừng các khoản mua chưa cấp thiết ở nhóm này đến cuối tháng.",
            )
        }
        if (nearOrReachedItems.isNotEmpty()) {
            val target = nearOrReachedItems.first()
            val rem = target.remainingVnd ?: 0L
            val perDay = rem / remainingDays.toLong()
            if (rem == 0L) {
                advice.add(
                    "${target.category.displayNameVi} đã chạm 100% hạn mức. Hạn chế phát sinh thêm trong $remainingDays ngày còn lại.",
                )
            } else {
                advice.add(
                    "${target.category.displayNameVi} sắp chạm hạn mức (còn ${VndFormatter.formatAmount(rem)}). Gợi ý giữ mức tối đa ${VndFormatter.formatAmount(perDay)}/ngày trong $remainingDays ngày tới.",
                )
            }
        }
        if (uncategorizedCount > 0) {
            advice.add(
                "Còn $uncategorizedCount giao dịch chưa phân loại. Hãy gán danh mục để biểu đồ và ngân sách chính xác hơn.",
            )
        }
        if (monthBudgets.isEmpty()) {
            advice.add(
                "Bạn chưa đặt hạn mức cho ${monthBounds.labelVi}. Hãy đặt hạn mức cho Ăn uống và Di chuyển để nhận cảnh báo sớm.",
            )
        } else if (overItems.isEmpty() && nearOrReachedItems.isEmpty()) {
            advice.add(
                "Chi tiêu đang nằm trong tầm kiểm soát. Ngân sách khả dụng còn lại cho phép chi trung bình ${VndFormatter.formatAmount(safeDailySpend ?: 0L)}/ngày.",
            )
        }
        if (todayExpense == 0L && todayIncome == 0L) {
            advice.add("Hôm nay chưa ghi nhận giao dịch nào. Nếu có chi tiền mặt, hãy bấm + để cập nhật.")
        }

        val notificationTitle = if (todayExpense > 0L) {
            "Báo cáo 21:00 · Hôm nay chi ${VndFormatter.formatAmount(todayExpense)}"
        } else {
            "Báo cáo tài chính 21:00 · ${today.format(dateFormatter)}"
        }

        val notificationSummary = buildString {
            append("Tháng: thu ${VndFormatter.formatCompactVnd(monthIncome)} · chi ${VndFormatter.formatCompactVnd(monthExpense)}. ")
            append(advice.firstOrNull().orEmpty())
        }.trim()

        return DailyFinancialReport(
            reportDateLabelVi = today.format(dateFormatter),
            monthLabelVi = monthBounds.labelVi,
            todayExpenseVnd = todayExpense,
            todayIncomeVnd = todayIncome,
            todayTransactionCount = todayCount,
            monthExpenseVnd = monthExpense,
            monthIncomeVnd = monthIncome,
            monthNetVnd = monthNet,
            remainingDaysInMonth = remainingDays,
            safeDailySpendVnd = safeDailySpend,
            topCategoryNameVi = topExpenseEntry?.key?.displayNameVi,
            topCategorySpentVnd = topExpenseEntry?.value ?: 0L,
            notificationTitle = notificationTitle,
            notificationSummary = notificationSummary,
            adviceItems = advice.take(3),
        )
    }
}
