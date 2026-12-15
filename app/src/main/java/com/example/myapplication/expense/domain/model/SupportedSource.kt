package com.example.myapplication.expense.domain.model

data class SupportedSource(
    val sourceId: String,
    val displayName: String,
    val packageName: String,
    val verified: Boolean,
)

object SupportedSources {
    val VIETCOMBANK = SupportedSource(
        sourceId = "VIETCOMBANK",
        displayName = "Vietcombank",
        packageName = "com.VCB",
        verified = false,
    )
    val TECHCOMBANK = SupportedSource(
        sourceId = "TECHCOMBANK",
        displayName = "Techcombank",
        packageName = "vn.com.techcombank.bb.app",
        verified = false,
    )
    val MB_BANK = SupportedSource(
        sourceId = "MB_BANK",
        displayName = "MB Bank",
        packageName = "com.mbmobile",
        verified = false,
    )
    val BIDV = SupportedSource(
        sourceId = "BIDV",
        displayName = "BIDV",
        packageName = "com.vnpay.bidv",
        verified = false,
    )
    val MOMO = SupportedSource(
        sourceId = "MOMO",
        displayName = "MoMo",
        packageName = "com.mservice.momotransfer",
        verified = false,
    )

    val all: List<SupportedSource> = listOf(
        VIETCOMBANK,
        TECHCOMBANK,
        MB_BANK,
        BIDV,
        MOMO,
    )

    val byPackage = all.associateBy { it.packageName }

    val verifiedByPackage: Map<String, SupportedSource> =
        all.filter { it.verified }.associateBy { it.packageName }

    fun findVerifiedByPackage(packageName: String): SupportedSource? =
        verifiedByPackage[packageName]
}
