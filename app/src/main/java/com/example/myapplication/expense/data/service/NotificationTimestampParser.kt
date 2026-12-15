package com.example.myapplication.expense.data.service

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object NotificationTimestampParser {

    val VIETNAM_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

    private data class PatternSpec(
        val regex: Regex,
        val formatter: DateTimeFormatter,
    )

    private val specs: List<PatternSpec> = listOf(
        PatternSpec(
            Regex("""\b(\d{2}-\d{2}-\d{4}\s+\d{2}:\d{2}:\d{2})\b"""),
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"),
        ),
        PatternSpec(
            Regex("""\b(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}:\d{2})\b"""),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        ),
        PatternSpec(
            Regex("""\b(\d{2}-\d{2}-\d{4}\s+\d{2}:\d{2})\b"""),
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"),
        ),
        PatternSpec(
            Regex("""\b(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2})\b"""),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"),
        ),
        PatternSpec(
            Regex("""\b(\d{2}/\d{2}/\d{2}\s+\d{2}:\d{2})\b"""),
            DateTimeFormatter.ofPattern("dd/MM/yy HH:mm"),
        ),
    )

    fun extractOccurredAtEpochMs(text: String, fallbackReceivedAtMs: Long): Long {
        for (spec in specs) {
            val match = spec.regex.find(text) ?: continue
            val candidate = match.groupValues[1]
            val parsed = runCatching {
                LocalDateTime.parse(candidate, spec.formatter)
                    .atZone(VIETNAM_ZONE)
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return fallbackReceivedAtMs
    }

    fun stripTimestampTokens(text: String): String {
        var result = text
        for (spec in specs) {
            result = result.replace(Regex("""(?i)\bluc\s+""" + spec.regex.pattern), " ")
            result = result.replace(spec.regex, " ")
        }
        return result
    }
}
