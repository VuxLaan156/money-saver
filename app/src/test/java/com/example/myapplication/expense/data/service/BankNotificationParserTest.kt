package com.example.myapplication.expense.data.service

import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

class BankNotificationParserTest {

    private val parser = DefaultBankNotificationParser()
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class SourceFixtureFile(
        val sourceId: String,
        val packageName: String,
        val cases: List<FixtureCase>,
    )

    @Serializable
    private data class FixtureCase(
        val caseId: String,
        val kind: String,
        val notificationKey: String,
        val postedAtEpochMs: Long,
        val title: String,
        val text: String,
        val expected: FixtureExpectation,
    )

    @Serializable
    private data class FixtureExpectation(
        val accepted: Boolean,
        val direction: String? = null,
        val amountVnd: Long? = null,
        val occurredAtIso: String? = null,
        val usesPostedAt: Boolean = false,
        val descriptionContains: String? = null,
        val forbiddenSubstrings: List<String> = emptyList(),
        val merchantKey: String? = null,
    )

    @Test
    fun allSupportedSourceFixturesMatchExpectations() {
        val files = listOf(
            "notifications/vietcombank.json",
            "notifications/techcombank.json",
            "notifications/mbbank.json",
            "notifications/bidv.json",
            "notifications/vietinbank.json",
            "notifications/momo.json",
        )

        for (filePath in files) {
            val content = javaClass.classLoader!!
                .getResourceAsStream(filePath)!!
                .bufferedReader()
                .use { it.readText() }
            val fixture = json.decodeFromString<SourceFixtureFile>(content)

            for (case in fixture.cases) {
                val envelope = NotificationEnvelope(
                    ledger = LedgerType.LIVE,
                    origin = TransactionOrigin.NOTIFICATION,
                    packageName = fixture.packageName,
                    notificationKey = case.notificationKey,
                    postedAtEpochMs = case.postedAtEpochMs,
                    title = case.title,
                    text = case.text,
                )
                val parsed = parser.parse(envelope)

                if (!case.expected.accepted) {
                    assertNull("Expected rejection for ${case.caseId}", parsed)
                    continue
                }

                assertNotNull("Expected acceptance for ${case.caseId}", parsed)
                parsed!!
                assertEquals(fixture.sourceId, parsed.sourceId)
                assertEquals(
                    TransactionDirection.valueOf(case.expected.direction!!),
                    parsed.direction,
                )
                assertEquals(case.expected.amountVnd, parsed.amountVnd)

                if (case.expected.occurredAtIso != null) {
                    val expectedEpochMs = OffsetDateTime.parse(case.expected.occurredAtIso)
                        .toInstant()
                        .toEpochMilli()
                    assertEquals(expectedEpochMs, parsed.occurredAt)
                }
                if (case.expected.usesPostedAt) {
                    assertEquals(case.postedAtEpochMs, parsed.occurredAt)
                }
                if (case.expected.descriptionContains != null) {
                    assertTrue(
                        "Case ${case.caseId}: '${parsed.sanitizedDescription}' missing '${case.expected.descriptionContains}'",
                        parsed.sanitizedDescription.contains(
                            case.expected.descriptionContains,
                            ignoreCase = true,
                        ),
                    )
                }
                for (forbidden in case.expected.forbiddenSubstrings) {
                    assertFalse(
                        "Case ${case.caseId}: sensitive substring '$forbidden' leaked into '${parsed.sanitizedDescription}'",
                        parsed.sanitizedDescription.contains(forbidden),
                    )
                }
                if (case.expected.merchantKey != null) {
                    assertEquals(case.expected.merchantKey, parsed.merchantKey)
                }
            }
        }
    }

    @Test
    fun unverifiedPackageIsIgnored() {
        val envelope = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = "vn.com.vng.zalopay",
            notificationKey = "0|vn.com.vng.zalopay|9001|null|10099",
            postedAtEpochMs = 1_765_684_800_000L,
            title = "ZaloPay",
            text = "Bạn đã thanh toán 45.000đ tại Cơm Tấm Sài Gòn",
        )
        assertNull(parser.parse(envelope))
    }

    @Test
    fun replayProducesSameFingerprintWhileSeparateEventProducesDifferentFingerprint() {
        val first = NotificationEnvelope(
            ledger = LedgerType.LIVE,
            origin = TransactionOrigin.NOTIFICATION,
            packageName = "com.VCB",
            notificationKey = "0|com.VCB|1001|null|10001",
            postedAtEpochMs = 1_765_684_800_000L,
            title = "VCB Digibank",
            text = "SD TK 1029384756 -45,000 VND luc 14-12-2026 11:00:00. SD 2,500,000 VND. Ref VCB.1. Highlands Coffee",
        )
        val replay = first.copy()
        val distinctSecondEvent = first.copy(
            notificationKey = "0|com.VCB|1002|null|10001",
            postedAtEpochMs = 1_765_684_860_000L,
        )

        val parsedFirst = parser.parse(first)!!
        val parsedReplay = parser.parse(replay)!!
        val parsedSecond = parser.parse(distinctSecondEvent)!!

        assertEquals(parsedFirst.eventFingerprint, parsedReplay.eventFingerprint)
        assertNotEquals(parsedFirst.eventFingerprint, parsedSecond.eventFingerprint)
    }
}
