package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.IngestionResult
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.MerchantMapping
import com.example.myapplication.expense.domain.model.MonthlyBudget
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.Transaction
import com.example.myapplication.expense.domain.model.TransactionOrigin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassifyExpenseLocallyUseCaseTest {

    private class FakeMappingRepo(
        private val mappings: MutableMap<Pair<LedgerType, String>, MerchantMapping> = mutableMapOf(),
    ) : ExpenseRepository {
        override fun observeTransactions(ledger: LedgerType): Flow<List<Transaction>> = emptyFlow()
        override fun observeTransactionsInRange(
            ledger: LedgerType,
            startInclusiveUtcMs: Long,
            endExclusiveUtcMs: Long,
        ): Flow<List<Transaction>> = emptyFlow()
        override suspend fun getTransactionById(id: String): Transaction? = null
        override suspend fun findMerchantMapping(ledger: LedgerType, merchantKey: String): MerchantMapping? =
            mappings[ledger to merchantKey]
        override suspend fun ingestParsedNotification(
            ledger: LedgerType,
            origin: TransactionOrigin,
            parsed: ParsedNotification,
            category: ExpenseCategory,
            categorySource: CategorySource,
            processedAt: Long,
        ): IngestionResult = IngestionResult.Ignored
        override suspend fun insertManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun updateManualTransaction(transaction: Transaction): Transaction = transaction
        override suspend fun applyAiClassificationIfUnchanged(
            transactionId: String,
            ledger: LedgerType,
            category: ExpenseCategory,
            expectedEditVersion: Int,
        ): Boolean = false
        override suspend fun deleteTransaction(id: String): Boolean = false
        override fun observeMonthlyBudgets(ledger: LedgerType, yearMonth: String): Flow<List<MonthlyBudget>> = emptyFlow()
        override suspend fun upsertMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
            limitVnd: Long,
        ): MonthlyBudget = MonthlyBudget(ledger, yearMonth, category, limitVnd)
        override suspend fun removeMonthlyBudget(
            ledger: LedgerType,
            yearMonth: String,
            category: ExpenseCategory,
        ): Boolean = false
        override suspend fun resetDemoLedger() = Unit
    }

    @Test
    fun personalRuleOverridesConflictingKeywordRule() = runTest {
        val repo = FakeMappingRepo(
            mutableMapOf(
                (LedgerType.LIVE to "highlands_coffee") to MerchantMapping(
                    ledger = LedgerType.LIVE,
                    merchantKey = "highlands_coffee",
                    category = ExpenseCategory.STUDY,
                    updatedAt = 1_765_684_800_000L,
                ),
            ),
        )
        val useCase = ClassifyExpenseLocallyUseCase(repo)

        val (category, source) = useCase.classifyExpense(
            ledger = LedgerType.LIVE,
            sanitizedDescription = "Highlands Coffee Nguyen Trai",
            merchantKey = "highlands_coffee",
        )
        assertEquals(ExpenseCategory.STUDY, category)
        assertEquals(CategorySource.MEMORY, source)
    }

    @Test
    fun keywordDictionaryMatchesVietnameseAndBrandsWhenNoPersonalRuleExists() = runTest {
        val useCase = ClassifyExpenseLocallyUseCase(FakeMappingRepo())

        assertEquals(
            ExpenseCategory.FOOD_DINING to CategorySource.KEYWORD,
            useCase.classifyExpense(LedgerType.LIVE, "Cơm Tấm Sài Gòn", "com_tam_sai_gon"),
        )
        assertEquals(
            ExpenseCategory.TRANSPORTATION to CategorySource.KEYWORD,
            useCase.classifyExpense(LedgerType.LIVE, "GrabBike chuyến đi trường ĐH", "grab"),
        )
        assertEquals(
            ExpenseCategory.STUDY to CategorySource.KEYWORD,
            useCase.classifyExpense(LedgerType.LIVE, "Nhà sách Fahasa mua giáo trình", "fahasa"),
        )
        assertEquals(
            ExpenseCategory.UTILITIES to CategorySource.KEYWORD,
            useCase.classifyExpense(LedgerType.LIVE, "Thanh toán hóa đơn điện nước", null),
        )
        assertEquals(
            ExpenseCategory.SHOPPING to CategorySource.KEYWORD,
            useCase.classifyExpense(LedgerType.LIVE, "ShopeePay đơn hàng phụ kiện", "shopee"),
        )
    }

    @Test
    fun unknownDescriptionFallsBackToUncategorized() = runTest {
        val useCase = ClassifyExpenseLocallyUseCase(FakeMappingRepo())

        val result = useCase.classifyExpense(
            ledger = LedgerType.LIVE,
            sanitizedDescription = "Quán cô Ba ngã tư",
            merchantKey = null,
        )
        assertEquals(ExpenseCategory.UNCATEGORIZED to CategorySource.UNCLASSIFIED, result)
    }
}
