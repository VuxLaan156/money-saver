package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.SupportedSource
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.TransactionDirection
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

interface BankNotificationParser {
    fun parse(envelope: NotificationEnvelope): ParsedNotification?
}

@Singleton
class DefaultBankNotificationParser @Inject constructor() : BankNotificationParser {

    private val otpKeywords = listOf(
        "otp",
        "ma xac thuc",
        "ma xac nhan",
        "smartotp",
        "smart otp",
        "digital otp",
    )

    private val promoKeywords = listOf(
        "uu dai",
        "khuyen mai",
        "hoan tien den",
        "voucher",
        "qua tang",
        "the qua",
        "giam ngay",
        "tang ngay",
        "mo the",
    )

    private val signedAmountRegex = Regex(
        """([+-])\s*(\d{1,3}(?:[.,]\d{3})+|\d+)(?:[.,]00)?\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    private val signedAmountWithoutCurrencyRegex = Regex(
        """(?<![\p{L}\p{N}])([+-])\s*(\d{1,3}(?:[.,]\d{3})+)(?:[.,]00)?(?![\p{L}\p{N}.,])""",
    )

    private val unsignedAmountRegex = Regex(
        """(\d{1,3}(?:[.,]\d{3})+|\d+)(?:[.,]00)?\s*(?:vnd|vnđ|đ)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    // Note: intentionally does NOT consume a leading [+-] sign so VCB headers like
    // "Số dư TK VCB 002100xxxxxx -86,584 VND" preserve their signed transaction amount.
    private val balanceSegmentRegex = Regex(
        """(?iu)(?:s[oố]\s*d[uư](?:\s+(?:kh[aả]\s*d[uụ]ng|t[aà]i\s*kho[aả]n(?:\s+thanh\s+to[aá]n)?|v[ií]|hi[eệ]n\s*t[aạ]i|cu[oố]i(?:\s+k[yỳ])?|c[oò]n\s*l[aạ]i|m[oớ]i|sau\s+(?:gd|giao\s+d[iị]ch)|tk)(?:\s+[a-z0-9*]{4,24})?)?(?:\s+l[aà])?|(?<![\p{L}\p{N}])(?:sdc|sdkd|sdht|sdcl|sd)(?:\s+(?:kh[aả]\s*d[uụ]ng|hi[eệ]n\s*t[aạ]i|cu[oố]i|c[oò]n\s*l[aạ]i))?)\s*[:.]?\s*\d[\d.,]*\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
    )

    private val feeSegmentRegex = Regex(
        """(?iu)(?<![\p{L}\p{N}])ph[ií](?:\s+(?:gd|giao\s+d[iị]ch|chuy[eể]n\s+ti[eề]n))?\s*[:.]?\s*\d[\d.,]*\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
    )

    override fun parse(envelope: NotificationEnvelope): ParsedNotification? {
        val source = SupportedSources.byPackage[envelope.packageName] ?: return null
        val combinedRaw = "${envelope.title} ${envelope.text}".trim()
        if (combinedRaw.isBlank()) return null

        val normalizedFull = NotificationTextSanitizer.normalizeAscii(combinedRaw)
        if (isNonTransactionNoise(normalizedFull)) return null

        return when (source.sourceId) {
            SupportedSources.VIETCOMBANK.sourceId,
            SupportedSources.TECHCOMBANK.sourceId,
            SupportedSources.MB_BANK.sourceId,
            SupportedSources.BIDV.sourceId,
            SupportedSources.VIETINBANK.sourceId,
            -> parseBankNotification(source, envelope)
            SupportedSources.MOMO.sourceId -> parseMomoNotification(source, envelope)
            else -> null
        }
    }

    private fun isNonTransactionNoise(normalized: String): Boolean {
        if (otpKeywords.any { normalized.contains(it) }) return true
        if (promoKeywords.any { normalized.contains(it) }) return true
        return false
    }

    private fun stripNonTransactionAmounts(text: String): String =
        text.replace(balanceSegmentRegex, " ").replace(feeSegmentRegex, " ")

    private fun findSignedMatches(text: String): List<MatchResult> {
        val withCurrency = signedAmountRegex.findAll(text).toList()
        if (withCurrency.isNotEmpty()) return withCurrency
        return signedAmountWithoutCurrencyRegex.findAll(text).toList()
    }

    private fun parseSignedBankNotification(
        source: SupportedSource,
        envelope: NotificationEnvelope,
    ): ParsedNotification? {
        val bodyCandidate = stripNonTransactionAmounts(envelope.text)
        val bodySigned = findSignedMatches(bodyCandidate)

        val signedMatches = if (bodySigned.isNotEmpty()) {
            bodySigned
        } else {
            val combinedCandidate = stripNonTransactionAmounts("${envelope.title}\n${envelope.text}")
            findSignedMatches(combinedCandidate)
        }

        // Require exactly one unambiguous signed transaction amount.
        if (signedMatches.size != 1) return null

        val match = signedMatches.single()
        val direction = when (match.groupValues[1]) {
            "+" -> TransactionDirection.INCOME
            "-" -> TransactionDirection.EXPENSE
            else -> return null
        }
        val amountVnd = parseVndInteger(match.groupValues[2]) ?: return null
        val occurredAt = NotificationTimestampParser.extractOccurredAtEpochMs(
            text = envelope.text,
            fallbackReceivedAtMs = envelope.postedAtEpochMs,
        )

        val rawDescription = extractBankDescription(envelope.text, match.value)
        val sanitizedDescription = NotificationTextSanitizer.sanitizeDescription(rawDescription)
            .ifBlank { source.displayName }

        val merchantKey = if (direction == TransactionDirection.EXPENSE) {
            NotificationTextSanitizer.extractReliableMerchantKey(sanitizedDescription)
        } else {
            null
        }

        val fingerprint = computeFingerprint(
            sourceId = source.sourceId,
            notificationKey = envelope.notificationKey,
            occurredAt = occurredAt,
            direction = direction,
            amountVnd = amountVnd,
            sanitizedDescription = sanitizedDescription,
        )

        return ParsedNotification(
            sourceId = source.sourceId,
            direction = direction,
            amountVnd = amountVnd,
            occurredAt = occurredAt,
            sanitizedDescription = sanitizedDescription,
            merchantKey = merchantKey,
            eventFingerprint = fingerprint,
        )
    }

    private fun parseMomoNotification(
        source: SupportedSource,
        envelope: NotificationEnvelope,
    ): ParsedNotification? {
        val bodyWithoutBalances = stripNonTransactionAmounts(envelope.text)
        val normalizedBody = NotificationTextSanitizer.normalizeAscii(bodyWithoutBalances)
        val normalizedTitle = NotificationTextSanitizer.normalizeAscii(envelope.title)
        val combinedNorm = "$normalizedTitle $normalizedBody"

        val isExpense = combinedNorm.contains("thanh toan") ||
            combinedNorm.contains("chuyen tien thanh cong") ||
            combinedNorm.contains("chuyen tien den") ||
            combinedNorm.contains("da chuyen") ||
            combinedNorm.contains("vua chuyen") ||
            combinedNorm.contains("vua thanh toan") ||
            combinedNorm.contains("da thanh toan") ||
            combinedNorm.contains("rut tien") ||
            combinedNorm.contains("tru tien")
        val isIncome = combinedNorm.contains("vua nhan") ||
            combinedNorm.contains("da nhan") ||
            combinedNorm.contains("nhan duoc") ||
            combinedNorm.contains("nhan tien")

        if (isExpense == isIncome) return null
        val direction = if (isExpense) TransactionDirection.EXPENSE else TransactionDirection.INCOME

        val bodyAmounts = unsignedAmountRegex.findAll(bodyWithoutBalances).toList()
        val amountMatches = if (bodyAmounts.isNotEmpty()) {
            bodyAmounts
        } else {
            unsignedAmountRegex.findAll(stripNonTransactionAmounts("${envelope.title}\n${envelope.text}")).toList()
        }
        if (amountMatches.size != 1) return null

        val amountMatch = amountMatches.single()
        val amountVnd = parseVndInteger(amountMatch.groupValues[1]) ?: return null
        val occurredAt = NotificationTimestampParser.extractOccurredAtEpochMs(
            text = "${envelope.title}\n${envelope.text}",
            fallbackReceivedAtMs = envelope.postedAtEpochMs,
        )

        val rawDescription = extractMomoDescription(bodyWithoutBalances, direction)
        val sanitizedDescription = NotificationTextSanitizer.sanitizeDescription(rawDescription)
            .ifBlank { source.displayName }

        val merchantKey = if (direction == TransactionDirection.EXPENSE) {
            NotificationTextSanitizer.extractReliableMerchantKey(sanitizedDescription)
        } else {
            null
        }

        val fingerprint = computeFingerprint(
            sourceId = source.sourceId,
            notificationKey = envelope.notificationKey,
            occurredAt = occurredAt,
            direction = direction,
            amountVnd = amountVnd,
            sanitizedDescription = sanitizedDescription,
        )

        return ParsedNotification(
            sourceId = source.sourceId,
            direction = direction,
            amountVnd = amountVnd,
            occurredAt = occurredAt,
            sanitizedDescription = sanitizedDescription,
            merchantKey = merchantKey,
            eventFingerprint = fingerprint,
        )
    }

    private fun parseBankNotification(
        source: SupportedSource,
        envelope: NotificationEnvelope,
    ): ParsedNotification? {
        parseSignedBankNotification(source, envelope)?.let { return it }

        val textWithoutBalances = stripNonTransactionAmounts("${envelope.title}\n${envelope.text}")
        val combinedNorm = NotificationTextSanitizer.normalizeAscii(textWithoutBalances)
        val isDebit = combinedNorm.contains("ghi no") ||
            combinedNorm.contains("chuyen tien thanh cong") ||
            combinedNorm.contains("vua chuyen") ||
            combinedNorm.contains("da chuyen") ||
            combinedNorm.contains("thanh toan") ||
            combinedNorm.contains("rut tien") ||
            combinedNorm.contains("tru tien") ||
            combinedNorm.contains("giam")
        val isCredit = combinedNorm.contains("ghi co") ||
            combinedNorm.contains("nhan duoc") ||
            combinedNorm.contains("nhan tien") ||
            combinedNorm.contains("vua nhan") ||
            combinedNorm.contains("da nhan") ||
            combinedNorm.contains("tang")
        if (isDebit == isCredit) return null

        val direction = if (isDebit) TransactionDirection.EXPENSE else TransactionDirection.INCOME
        val amountMatches = unsignedAmountRegex.findAll(textWithoutBalances).toList()
        if (amountMatches.size != 1) return null

        val amountMatch = amountMatches.single()
        val amountVnd = parseVndInteger(amountMatch.groupValues[1]) ?: return null
        val occurredAt = NotificationTimestampParser.extractOccurredAtEpochMs(
            text = "${envelope.title}\n${envelope.text}",
            fallbackReceivedAtMs = envelope.postedAtEpochMs,
        )

        val rawDescription = extractBankDescription(envelope.text, amountMatch.value)
        val sanitizedDescription = NotificationTextSanitizer.sanitizeDescription(rawDescription)
            .ifBlank { source.displayName }

        val merchantKey = if (direction == TransactionDirection.EXPENSE) {
            NotificationTextSanitizer.extractReliableMerchantKey(sanitizedDescription)
        } else {
            null
        }

        val fingerprint = computeFingerprint(
            sourceId = source.sourceId,
            notificationKey = envelope.notificationKey,
            occurredAt = occurredAt,
            direction = direction,
            amountVnd = amountVnd,
            sanitizedDescription = sanitizedDescription,
        )

        return ParsedNotification(
            sourceId = source.sourceId,
            direction = direction,
            amountVnd = amountVnd,
            occurredAt = occurredAt,
            sanitizedDescription = sanitizedDescription,
            merchantKey = merchantKey,
            eventFingerprint = fingerprint,
        )
    }

    private fun extractBankDescription(rawText: String, amountToken: String): String {
        val explicitContentRegex = Regex(
            """(?iu)(?<![\p{L}\p{N}])(?:noi\s*dung|nội\s*dung|nd)\s*[:.]\s*(.+?)(?=\s*\||\r?\n\s*(?:th[oờ]i\s*gian|t[aà]i\s*kho[aả]n|giao\s*d[iị]ch|s[oố]\s*d[uư]|sdc\b|sdkd\b|sdht\b|sdcl\b|sd\b|ph[ií]\b)|$)""",
            RegexOption.DOT_MATCHES_ALL,
        )
        explicitContentRegex.find(rawText)?.let { match ->
            return NotificationTimestampParser.stripTimestampTokens(match.groupValues[1])
        }

        // VCB style: after Ref[:] <trace token with digits>. <description>
        val afterRefRegex = Regex(
            """(?i)ref\s*[:.]?\s*(?:[a-z0-9._-]*\d[a-z0-9._-]*\.)?\s*(.+)$""",
        )
        afterRefRegex.find(rawText)?.let { match ->
            return NotificationTimestampParser.stripTimestampTokens(match.groupValues[1])
        }

        return NotificationTimestampParser.stripTimestampTokens(
            rawText.replace(amountToken, " "),
        )
    }

    private fun extractMomoDescription(textWithoutBalances: String, direction: TransactionDirection): String {
        if (direction == TransactionDirection.INCOME) {
            val messageRegex = Regex("""(?i)(?:lời\s*nhắn|loi\s*nhan)\s*[:.]\s*([^.]+)""")
            messageRegex.find(textWithoutBalances)?.let { return it.groupValues[1] }
        }
        val merchantRegex = Regex("""(?i)(?:tại|tai|cho)\s+([^.]+)""")
        merchantRegex.find(textWithoutBalances)?.let { return it.groupValues[1] }
        return textWithoutBalances
    }

    private fun parseVndInteger(rawDigits: String): Long? {
        val digitsOnly = rawDigits.replace(".", "").replace(",", "")
        val parsed = digitsOnly.toLongOrNull() ?: return null
        return parsed.takeIf { it > 0L }
    }

    private fun computeFingerprint(
        sourceId: String,
        notificationKey: String,
        occurredAt: Long,
        direction: TransactionDirection,
        amountVnd: Long,
        sanitizedDescription: String,
    ): String {
        val payload = listOf(
            sourceId,
            notificationKey,
            occurredAt.toString(),
            direction.name,
            amountVnd.toString(),
            sanitizedDescription,
        ).joinToString("|")

        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
