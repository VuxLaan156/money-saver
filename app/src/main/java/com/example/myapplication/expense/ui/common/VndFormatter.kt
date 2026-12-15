package com.example.myapplication.expense.ui.common

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object VndFormatter {
    const val MASKED_AMOUNT = "•••••••• ₫"

    private val vietnamLocale = Locale("vi", "VN")
    private val vietnamZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
    private val dateOnlyFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val timeOnlyFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val shortDayMonthFormatter = DateTimeFormatter.ofPattern("dd/MM")

    fun formatAmount(amountVnd: Long): String {
        val formatter = NumberFormat.getIntegerInstance(vietnamLocale)
        return "${formatter.format(amountVnd)} ₫"
    }

    fun formatAmount(amountVnd: Long, hidden: Boolean): String {
        return if (hidden) MASKED_AMOUNT else formatAmount(amountVnd)
    }

    fun formatSignedAmount(amountVnd: Long, isIncome: Boolean): String {
        val prefix = if (isIncome) "+" else "-"
        return "$prefix${formatAmount(amountVnd)}"
    }

    fun formatSignedAmount(amountVnd: Long, isIncome: Boolean, hidden: Boolean): String {
        return if (hidden) MASKED_AMOUNT else formatSignedAmount(amountVnd, isIncome)
    }

    fun formatSignedNet(netVnd: Long, hidden: Boolean = false): String {
        if (hidden) return MASKED_AMOUNT
        return when {
            netVnd > 0L -> "+${formatAmount(netVnd)}"
            netVnd < 0L -> "-${formatAmount(-netVnd)}"
            else -> formatAmount(0L)
        }
    }

    fun formatCompactVnd(amountVnd: Long): String {
        if (amountVnd == 0L) return "0"
        val abs = kotlin.math.abs(amountVnd)
        val sign = if (amountVnd < 0L) "-" else ""
        return when {
            abs >= 1_000_000_000L -> {
                val v = abs / 1_000_000_000.0
                "$sign${formatShortDecimal(v)}tỷ"
            }
            abs >= 1_000_000L -> {
                val v = abs / 1_000_000.0
                "$sign${formatShortDecimal(v)}tr"
            }
            abs >= 1_000L -> {
                val v = abs / 1_000.0
                "$sign${formatShortDecimal(v)}k"
            }
            else -> "$sign$abs"
        }
    }

    private fun formatShortDecimal(value: Double): String {
        val rounded = kotlin.math.round(value * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            rounded.toString().replace('.', ',')
        }
    }

    fun formatDateTime(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(vietnamZone)
            .format(dateTimeFormatter)
    }

    fun formatDateOnly(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(vietnamZone)
            .format(dateOnlyFormatter)
    }

    fun formatTimeOnly(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(vietnamZone)
            .format(timeOnlyFormatter)
    }

    fun formatDaySectionHeader(date: LocalDate, today: LocalDate): String {
        return when (date) {
            today -> "Hôm nay · ${date.format(shortDayMonthFormatter)}"
            today.minusDays(1L) -> "Hôm qua · ${date.format(shortDayMonthFormatter)}"
            else -> {
                val dayOfWeekVi = when (date.dayOfWeek.value) {
                    1 -> "Thứ 2"
                    2 -> "Thứ 3"
                    3 -> "Thứ 4"
                    4 -> "Thứ 5"
                    5 -> "Thứ 6"
                    6 -> "Thứ 7"
                    7 -> "Chủ nhật"
                    else -> ""
                }
                "$dayOfWeekVi, ${date.format(dateOnlyFormatter)}"
            }
        }
    }

    fun formatWithThousandSeparators(digitsOnly: String): String {
        if (digitsOnly.isEmpty() || !digitsOnly.all { it.isDigit() }) return digitsOnly
        val sb = StringBuilder()
        var count = 0
        for (i in digitsOnly.length - 1 downTo 0) {
            sb.append(digitsOnly[i])
            count++
            if (count % 3 == 0 && i > 0) {
                sb.append('.')
            }
        }
        return sb.reverse().toString()
    }
}
