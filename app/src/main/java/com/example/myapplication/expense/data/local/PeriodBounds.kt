package com.example.myapplication.expense.data.local

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class PeriodGranularity {
    DAY,
    MONTH,
}

data class PeriodRange(
    val granularity: PeriodGranularity,
    val startInclusiveUtcMs: Long,
    val endExclusiveUtcMs: Long,
    val labelVi: String,
    val yearMonthKey: String,
)

object PeriodBoundsCalculator {
    val VIETNAM_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
    private val dayLabelFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val monthLabelFormatter = DateTimeFormatter.ofPattern("'Tháng' MM/yyyy")
    private val yearMonthKeyFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

    fun forDay(date: LocalDate): PeriodRange {
        val start = date.atStartOfDay(VIETNAM_ZONE).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(VIETNAM_ZONE).toInstant().toEpochMilli()
        return PeriodRange(
            granularity = PeriodGranularity.DAY,
            startInclusiveUtcMs = start,
            endExclusiveUtcMs = end,
            labelVi = date.format(dayLabelFormatter),
            yearMonthKey = YearMonth.from(date).format(yearMonthKeyFormatter),
        )
    }

    fun forMonth(yearMonth: YearMonth): PeriodRange {
        val start = yearMonth.atDay(1).atStartOfDay(VIETNAM_ZONE).toInstant().toEpochMilli()
        val end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(VIETNAM_ZONE).toInstant().toEpochMilli()
        return PeriodRange(
            granularity = PeriodGranularity.MONTH,
            startInclusiveUtcMs = start,
            endExclusiveUtcMs = end,
            labelVi = yearMonth.format(monthLabelFormatter),
            yearMonthKey = yearMonth.format(yearMonthKeyFormatter),
        )
    }

    fun yearMonthKeyForEpochMs(epochMs: Long): String {
        val localDate = Instant.ofEpochMilli(epochMs).atZone(VIETNAM_ZONE).toLocalDate()
        return YearMonth.from(localDate).format(yearMonthKeyFormatter)
    }

    fun currentVietnamDate(nowEpochMs: Long = System.currentTimeMillis()): LocalDate =
        Instant.ofEpochMilli(nowEpochMs).atZone(VIETNAM_ZONE).toLocalDate()

    fun currentVietnamYearMonth(nowEpochMs: Long = System.currentTimeMillis()): YearMonth =
        YearMonth.from(currentVietnamDate(nowEpochMs))
}
