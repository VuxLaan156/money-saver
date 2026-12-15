package com.example.myapplication.expense.domain.usecase

import com.example.myapplication.expense.data.repository.ExpenseRepository
import com.example.myapplication.expense.data.repository.LocalCategoryResolver
import com.example.myapplication.expense.data.service.NotificationTextSanitizer
import com.example.myapplication.expense.domain.model.CategorySource
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.model.LedgerType
import com.example.myapplication.expense.domain.model.NotificationEnvelope
import com.example.myapplication.expense.domain.model.ParsedNotification
import com.example.myapplication.expense.domain.model.TransactionDirection
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic 2-tier local expense classification (FR-004):
 * 1) Personal merchant rule (MEMORY) — always beats keyword rules on conflict.
 * 2) Normalized Vietnamese keyword & brand dictionary (KEYWORD).
 * Falls back to UNCATEGORIZED when neither tier matches.
 */
@Singleton
class ClassifyExpenseLocallyUseCase @Inject constructor(
    private val repository: ExpenseRepository,
) : LocalCategoryResolver {

    private val keywordRules: List<Pair<ExpenseCategory, List<String>>> = listOf(
        ExpenseCategory.FOOD_DINING to listOf(
            "highlands", "phuc long", "coffee", "ca phe", "tra sua", "starbucks", "katinat",
            "com tam", "banh mi", "pho", "bun bo", "bun cha", "hu tieu", "quan an", "nha hang",
            "an trua", "an sang", "an toi", "do an", "grabfood", "shopeefood", "befood",
            "lotteria", "kfc", "jollibee", "pizza", "circle k", "gs25", "ministop",
        ),
        ExpenseCategory.TRANSPORTATION to listOf(
            "grabbike", "grabcar", "grab", "xanh sm", "bebike", "becar", "taxi", "xe om",
            "xe buyt", "bus", "xang", "do xang", "petrolimex", "gui xe", "ve xe", "ve tau",
            "di chuyen", "di hoc", "chuyen di",
        ),
        ExpenseCategory.STUDY to listOf(
            "fahasa", "nha sach", "giao trinh", "sach", "hoc phi", "tieng anh", "ielts",
            "toeic", "coursera", "udemy", "van phong pham", "photo", "in an", "tai lieu",
            "but vo", "hoc tap",
        ),
        ExpenseCategory.UTILITIES to listOf(
            "tien dien", "tien nuoc", "dien nuoc", "hoa don dien", "hoa don nuoc",
            "internet", "wifi", "fpt telecom", "vnpt", "viettel", "mobifone", "vinaphone",
            "nap dien thoai", "data 4g", "tien tro", "phong tro", "tien nha", "rac",
        ),
        ExpenseCategory.SHOPPING to listOf(
            "shopee", "shopeepay", "lazada", "tiki", "sendo", "tiktok shop", "uniqlo",
            "winmart", "vinmart", "bach hoa xanh", "coopmart", "sieu thi", "mua sam",
            "quan ao", "giay dep", "phu kien", "my pham", "do gia dung",
        ),
    )

    override suspend fun resolve(
        envelope: NotificationEnvelope,
        parsed: ParsedNotification,
    ): Pair<ExpenseCategory, CategorySource> {
        if (parsed.direction == TransactionDirection.INCOME) {
            return ExpenseCategory.INCOME to CategorySource.INCOME
        }
        return classifyExpense(
            ledger = envelope.ledger,
            sanitizedDescription = parsed.sanitizedDescription,
            merchantKey = parsed.merchantKey,
        )
    }

    suspend fun classifyExpense(
        ledger: LedgerType,
        sanitizedDescription: String,
        merchantKey: String?,
    ): Pair<ExpenseCategory, CategorySource> {
        if (!merchantKey.isNullOrBlank()) {
            val personalRule = repository.findMerchantMapping(ledger, merchantKey)
            if (personalRule != null && personalRule.category.isDefinedExpense) {
                return personalRule.category to CategorySource.MEMORY
            }
        }

        val keywordMatch = matchKeyword(sanitizedDescription)
        if (keywordMatch != null) {
            return keywordMatch to CategorySource.KEYWORD
        }

        return ExpenseCategory.UNCATEGORIZED to CategorySource.UNCLASSIFIED
    }

    fun matchKeyword(description: String): ExpenseCategory? {
        val normalized = NotificationTextSanitizer.normalizeAscii(description)
        if (normalized.isBlank()) return null
        val padded = " $normalized "

        for ((category, keywords) in keywordRules) {
            for (keyword in keywords) {
                if (padded.contains(" $keyword ") || normalized.contains(keyword)) {
                    return category
                }
            }
        }
        return null
    }
}
