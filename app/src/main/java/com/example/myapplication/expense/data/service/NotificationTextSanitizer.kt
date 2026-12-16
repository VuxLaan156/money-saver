package com.example.myapplication.expense.data.service

import java.text.Normalizer

object NotificationTextSanitizer {

    private val balanceClauseRegex = Regex(
        """(?iu)(?:s[oố]\s*d[uư](?:\s+(?:kh[aả]\s*d[uụ]ng|t[aà]i\s*kho[aả]n(?:\s+thanh\s+to[aá]n)?|v[ií]|hi[eệ]n\s*t[aạ]i|cu[oố]i(?:\s+k[yỳ])?|c[oò]n\s*l[aạ]i|m[oớ]i|sau\s+(?:gd|giao\s+d[iị]ch)|tk)(?:\s+[a-z0-9*]{4,24})?)?(?:\s+l[aà])?|(?<![\p{L}\p{N}])(?:sdc|sdkd|sdht|sdcl|sd)(?:\s+(?:kh[aả]\s*d[uụ]ng|hi[eệ]n\s*t[aạ]i|cu[oố]i|c[oò]n\s*l[aạ]i))?)\s*[:.]?\s*[+-]?\s*\d[\d.,]*\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
    )
    private val feeClauseRegex = Regex(
        """(?iu)(?<![\p{L}\p{N}])ph[ií](?:\s+(?:gd|giao\s+d[iị]ch|chuy[eể]n\s+ti[eề]n))?\s*[:.]?\s*\d[\d.,]*\s*(?:vnd|vnđ|đ|d)(?![\p{L}\p{N}])""",
    )
    private val accountClauseRegex = Regex(
        """(?iu)(?:sd\s*tk|tk|t[aà]i\s*kho[aả]n(?:\s*thanh\s*to[aá]n)?)\s*[:.]?\s*[a-z0-9*]{4,24}\b""",
    )
    private val referenceClauseRegex = Regex(
        """(?iu)(?:ref|m[aã]\s*gd|m[aã]\s*giao\s*d[iị]ch)\s*[:.]?\s*[a-z0-9._-]{4,32}""",
    )
    private val ctPrefixRegex = Regex("""(?i)\bct\s+(?:di|den)\s*[:.]?\s*""")
    private val mixedAlnumRefRegex = Regex("""(?i)\b(?=[a-z0-9]*[a-z])(?=[a-z0-9]*\d)[a-z0-9]{10,32}\b""")
    private val trailingIpayRegex = Regex("""(?iu)\s*;\s*t[aạ]i\s+ipay\b""")
    private val ftRefRegex = Regex("""(?i)\b(?:mbvcb|vcb|ft|gd)[.\-_]?[a-z0-9]{6,20}\b""")
    private val phoneRegex = Regex("""(?<!\d)(?:\+84|0)\d{9,10}(?!\d)""")
    private val longNumberRegex = Regex("""(?<!\d)\d{8,}(?!\d)""")
    private val leadingPrefixRegex = Regex(
        """(?i)^(?:noi\s*dung|nội\s*dung|nd|loi\s*nhan|lời\s*nhắn|tai|tại|cho|tu|từ)(?![\p{L}\p{N}])\s*[:\-]?\s*""",
    )
    private val multiSpaceRegex = Regex("""\s+""")

    private val knownMerchants: List<Pair<Regex, String>> = listOf(
        Regex("""highlands\s*coffee""") to "highlands_coffee",
        Regex("""phuc\s*long""") to "phuc_long",
        Regex("""the\s*coffee\s*house""") to "the_coffee_house",
        Regex("""starbucks""") to "starbucks",
        Regex("""katinat""") to "katinat",
        Regex("""grab(?:bike|car|food|express)?""") to "grab",
        Regex("""be(?:bike|car|food)?\b""") to "be",
        Regex("""xanh\s*sm""") to "xanh_sm",
        Regex("""fahasa""") to "fahasa",
        Regex("""shopee(?:pay|food)?""") to "shopee",
        Regex("""lazada""") to "lazada",
        Regex("""tiki""") to "tiki",
        Regex("""circle\s*k""") to "circle_k",
        Regex("""gs25""") to "gs25",
        Regex("""winmart|vinmart""") to "winmart",
        Regex("""bach\s*hoa\s*xanh""") to "bach_hoa_xanh",
        Regex("""com\s*tam\s*sai\s*gon""") to "com_tam_sai_gon",
        Regex("""banh\s*mi\s*huynh\s*hoa""") to "banh_mi_huynh_hoa",
        Regex("""pho\s*bo\s*ha\s*noi""") to "pho_bo_ha_noi",
    )

    private val genericDescriptions = setOf(
        "chuyen tien",
        "thanh toan",
        "giao dich",
        "rut tien",
        "nop tien",
        "tien mat",
        "chuyen khoan",
        "khong co mo ta",
        "vietcombank",
        "techcombank",
        "mb bank",
        "bidv",
        "vietinbank",
        "vietinbank ipay",
        "momo",
    )

    fun sanitizeDescription(raw: String): String {
        var cleaned = raw
            .replace(balanceClauseRegex, " ")
            .replace(feeClauseRegex, " ")
            .replace(accountClauseRegex, " ")
            .replace(referenceClauseRegex, " ")
            .replace(ctPrefixRegex, " ")
            .replace(ftRefRegex, " ")
            .replace(mixedAlnumRefRegex, " ")
            .replace(trailingIpayRegex, " ")
            .replace(phoneRegex, " ")
            .replace(longNumberRegex, " ")
            .replace("|", " ")
            .replace(Regex("""[.;:,]+$"""), "")
            .replace(multiSpaceRegex, " ")
            .trim()

        while (leadingPrefixRegex.containsMatchIn(cleaned)) {
            cleaned = cleaned.replaceFirst(leadingPrefixRegex, "").trim()
        }

        cleaned = cleaned
            .trim(' ', '.', ',', ';', ':', '-', '|')
            .replace(multiSpaceRegex, " ")

        return if (cleaned.length > 160) cleaned.take(160).trim() else cleaned
    }

    fun extractReliableMerchantKey(sanitizedDescription: String): String? {
        if (sanitizedDescription.isBlank()) return null
        val normalized = normalizeAscii(sanitizedDescription)
        if (normalized in genericDescriptions) return null

        for ((pattern, key) in knownMerchants) {
            if (pattern.containsMatchIn(normalized)) {
                return key
            }
        }

        if (isSafeForAiClassification(sanitizedDescription)) {
            val tokens = normalized.split(" ").filter { it.isNotBlank() }
            if (tokens.size in 2..5 && normalized.length in 4..48) {
                return "shop_${tokens.joinToString("_")}"
            }
        }
        return null
    }

    fun isSafeForAiClassification(sanitizedDescription: String): Boolean {
        if (sanitizedDescription.isBlank() || sanitizedDescription.length > 160) return false
        if (sanitizedDescription.any { it.isDigit() || it == '@' }) return false
        if (longNumberRegex.containsMatchIn(sanitizedDescription)) return false
        if (balanceClauseRegex.containsMatchIn(sanitizedDescription)) return false
        val normalized = normalizeAscii(sanitizedDescription)
        if (normalized.length < 3 || normalized in genericDescriptions) return false
        return normalized.any { it.isLetter() }
    }

    fun normalizeAscii(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val noDiacritics = decomposed
            .replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
        return noDiacritics
            .lowercase()
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }
}
