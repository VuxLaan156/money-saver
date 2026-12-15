package com.example.myapplication.expense.ui.common

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object VndFormatter {
    private val vietnamLocale = Locale("vi", "VN")
    private val vietnamZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

    fun formatAmount(amountVnd: Long): String {
        val formatter = NumberFormat.getIntegerInstance(vietnamLocale)
        return "${formatter.format(amountVnd)} ₫"
    }

    fun formatSignedAmount(amountVnd: Long, isIncome: Boolean): String {
        val prefix = if (isIncome) "+" else "-"
        return "$prefix${formatAmount(amountVnd)}"
    }

    fun formatDateTime(epochMs: Long): String {
        return Instant.ofEpochMilli(epochMs)
            .atZone(vietnamZone)
            .format(dateTimeFormatter)
    }
}
