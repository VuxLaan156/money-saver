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
        verified = true,
    )
    val TECHCOMBANK = SupportedSource(
        sourceId = "TECHCOMBANK",
        displayName = "Techcombank",
        packageName = "vn.com.techcombank.bb.app",
        verified = true,
    )
    val MB_BANK = SupportedSource(
        sourceId = "MB_BANK",
        displayName = "MB Bank",
        packageName = "com.mbmobile",
        verified = true,
    )
    val BIDV = SupportedSource(
        sourceId = "BIDV",
        displayName = "BIDV",
        packageName = "com.vnpay.bidv",
        verified = true,
    )
    val VIETINBANK = SupportedSource(
        sourceId = "VIETINBANK",
        displayName = "VietinBank",
        packageName = "com.vietinbank.ipay",
        verified = true,
    )
    val MOMO = SupportedSource(
        sourceId = "MOMO",
        displayName = "MoMo",
        packageName = "com.mservice.momotransfer",
        verified = true,
    )

    val all: List<SupportedSource> = listOf(
        VIETCOMBANK,
        TECHCOMBANK,
        MB_BANK,
        BIDV,
        VIETINBANK,
        MOMO,
    )

    val byPackage = all.associateBy { it.packageName }

    val verifiedByPackage: Map<String, SupportedSource> =
        all.filter { it.verified }.associateBy { it.packageName }

    fun findVerifiedByPackage(packageName: String): SupportedSource? =
        verifiedByPackage[packageName]
}
