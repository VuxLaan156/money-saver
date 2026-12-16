package com.example.myapplication.expense

import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.SupportedSources
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionDirection
import com.example.myapplication.expense.domain.model.TransactionOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

class FoundationModelAndFixtureTest {

    @Test
    fun transactionRejectsNonPositiveAmount() {
        assertThrows(IllegalArgumentException::class.java) {
            Transaction(
                ledger = LedgerType.LIVE,
                origin = TransactionOrigin.MANUAL,
                sourceId = null,
                eventFingerprint = null,
                direction = TransactionDirection.EXPENSE,
                amountVnd = 0L,
                occurredAt = 1_765_684_800_000L,
                description = "Test",
                merchantKey = null,
                category = ExpenseCategory.FOOD_DINING,
                categorySource = CategorySource.MANUAL,
            )
        }
    }

    @Test
    fun incomeTransactionMustUseIncomeCategory() {
        assertThrows(IllegalArgumentException::class.java) {
            Transaction(
                ledger = LedgerType.LIVE,
                origin = TransactionOrigin.MANUAL,
                sourceId = null,
                eventFingerprint = null,
                direction = TransactionDirection.INCOME,
                amountVnd = 50_000L,
                occurredAt = 1_765_684_800_000L,
                description = "Allowance",
                merchantKey = null,
                category = ExpenseCategory.FOOD_DINING,
                categorySource = CategorySource.INCOME,
            )
        }
    }

    @Test
    fun merchantMappingOnlyAcceptsDefinedExpenseCategories() {
        assertThrows(IllegalArgumentException::class.java) {
            MerchantMapping(
                ledger = LedgerType.LIVE,
                merchantKey = "highlands_coffee",
                category = ExpenseCategory.UNCATEGORIZED,
                updatedAt = 1_765_684_800_000L,
            )
        }
    }

    @Test
    fun allSupportedSourcesAreVerifiedAndHaveFixtureResources() {
        assertEquals(6, SupportedSources.all.size)
        org.junit.Assert.assertTrue(SupportedSources.all.all { it.verified })
        val fixtureFiles = listOf(
            "notifications/sources_matrix.json",
            "notifications/vietcombank.json",
            "notifications/techcombank.json",
            "notifications/mbbank.json",
            "notifications/bidv.json",
            "notifications/vietinbank.json",
            "notifications/momo.json",
        )
        for (path in fixtureFiles) {
            val stream = javaClass.classLoader?.getResourceAsStream(path)
            assertNotNull("Missing fixture resource: $path", stream)
            stream?.close()
        }
    }
}
