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

    private val unsignedAmountRegex = Regex(
        """(\d{1,3}(?:[.,]\d{3})+|\d+)(?:[.,]00)?\s*(?:vnd|vnđ|đ)(?![\p{L}\p{N}])""",
        RegexOption.IGNORE_CASE,
    )

    private val balanceSegmentRegex = Regex(
        """(?iu)(?:s[oố]\s*d[uư](?:\s+(?:kh[aả]\s*d[uụ]ng|t[aà]i\s*kho[aả]n(?:\s+thanh\s+to[aá]n)?|v[ií]|hi[eệ]n\s*t[aạ]i|cu[oố]i(?:\s+k[yỳ])?|c[oò]n\s*l[aạ]i|m[oớ]i|sau\s+(?:gd|giao\s+d[iị]ch)|tk)(?:\s+[a-z0-9*]{4,24})?)?(?:\s+l[aà])?|(?<![\p{L}\p{N}])sd(?:\s+(?:kh[aả]\s*d[uụ]ng|hi[eệ]n\s*t[aạ]i|cu[oố]i|c[oò]n\s*l[aạ]i))?)\s*[:.]?\s*[+-]?\s*\d[\d.,]*\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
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
            SupportedSources.VIETCOMBANK.sourceId -> parseSignedBankNotification(source, envelope)
            SupportedSources.TECHCOMBANK.sourceId -> parseSignedBankNotification(source, envelope)
            SupportedSources.MB_BANK.sourceId -> parseSignedBankNotification(source, envelope)
            SupportedSources.BIDV.sourceId -> parseSignedBankNotification(source, envelope)
            SupportedSources.VIETINBANK.sourceId -> parseVietinBankNotification(source, envelope)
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

    private fun parseSignedBankNotification(
        source: SupportedSource,
        envelope: NotificationEnvelope,
    ): ParsedNotification? {
        val bodyCandidate = stripNonTransactionAmounts(envelope.text)
        val bodySigned = signedAmountRegex.findAll(bodyCandidate).toList()

        val (scanText, signedMatches) = if (bodySigned.isNotEmpty()) {
            bodyCandidate to bodySigned
        } else {
            val combinedCandidate = stripNonTransactionAmounts("${envelope.title}\n${envelope.text}")
            combinedCandidate to signedAmountRegex.findAll(combinedCandidate).toList()
        }

        // Require exactly one unambiguous signed transaction amount.
        if (signedMatches.size != 1) return null

        // If there are other stray unsigned currency amounts outside balance/fee clauses, treat as ambiguous.
        val allAmountMatches = unsignedAmountRegex.findAll(scanText).toList()
        if (allAmountMatches.size > 1) return null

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
        val textWithoutBalances = envelope.text.replace(balanceSegmentRegex, " ")
        val normalizedBody = NotificationTextSanitizer.normalizeAscii(textWithoutBalances)
        val normalizedTitle = NotificationTextSanitizer.normalizeAscii(envelope.title)
        val combinedNorm = "$normalizedTitle $normalizedBody"

        val isExpense = combinedNorm.contains("thanh toan") ||
            combinedNorm.contains("chuyen tien thanh cong") ||
            combinedNorm.contains("da chuyen") ||
            combinedNorm.contains("vua thanh toan")
        val isIncome = combinedNorm.contains("vua nhan") ||
            combinedNorm.contains("nhan duoc tien") ||
            combinedNorm.contains("nhan tien thanh cong")

        if (isExpense == isIncome) return null
        val direction = if (isExpense) TransactionDirection.EXPENSE else TransactionDirection.INCOME

        val amountMatches = unsignedAmountRegex.findAll(textWithoutBalances).toList()
        if (amountMatches.size != 1) return null

        val amountMatch = amountMatches.single()
        val amountVnd = parseVndInteger(amountMatch.groupValues[1]) ?: return null
        val occurredAt = NotificationTimestampParser.extractOccurredAtEpochMs(
            text = envelope.text,
            fallbackReceivedAtMs = envelope.postedAtEpochMs,
        )

        val rawDescription = extractMomoDescription(textWithoutBalances, direction)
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

    private fun parseVietinBankNotification(
        source: SupportedSource,
        envelope: NotificationEnvelope,
    ): ParsedNotification? {
        parseSignedBankNotification(source, envelope)?.let { return it }

        val textWithoutBalances = stripNonTransactionAmounts("${envelope.title}\n${envelope.text}")
        val combinedNorm = NotificationTextSanitizer.normalizeAscii(textWithoutBalances)
        val isDebit = combinedNorm.contains("ghi no") ||
            combinedNorm.contains("chuyen tien thanh cong") ||
            combinedNorm.contains("thanh toan") ||
            combinedNorm.contains("rut tien") ||
            combinedNorm.contains("giam")
        val isCredit = combinedNorm.contains("ghi co") ||
            combinedNorm.contains("nhan duoc") ||
            combinedNorm.contains("nhan tien") ||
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
            """(?iu)(?<![\p{L}\p{N}])(?:noi\s*dung|nội\s*dung|nd)\s*[:.]\s*(.+?)(?=\s*\||\r?\n\s*(?:th[oờ]i\s*gian|t[aà]i\s*kho[aả]n|giao\s*d[iị]ch|s[oố]\s*d[uư]|sd\b|ph[ií]\b)|$)""",
            RegexOption.DOT_MATCHES_ALL,
        )
        explicitContentRegex.find(rawText)?.let { match ->
            return NotificationTimestampParser.stripTimestampTokens(match.groupValues[1])
        }

        // VCB style: after Ref <token>. <description>
        val afterRefRegex = Regex(
            """(?i)ref\s+[a-z0-9._-]+\s*[.,]?\s*(.+)$""",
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
