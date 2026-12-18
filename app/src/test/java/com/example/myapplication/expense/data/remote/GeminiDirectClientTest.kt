package com.example.myapplication.expense.data.remote

import com.example.myapplication.expense.di.ExpenseNetworkModule
import com.example.myapplication.expense.domain.model.ExpenseCategory
import com.example.myapplication.expense.domain.usecase.DailyFinancialReport
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiDirectClientTest {

    private fun sampleReport() = DailyFinancialReport(
        reportDateLabelVi = "18/12/2026",
        monthLabelVi = "Tháng 12/2026",
        todayExpenseVnd = 64_000L,
        todayIncomeVnd = 0L,
        todayTransactionCount = 1,
        monthExpenseVnd = 1_500_000L,
        monthIncomeVnd = 3_000_000L,
        monthNetVnd = 1_500_000L,
        remainingDaysInMonth = 13,
        safeDailySpendVnd = 115_000L,
        topCategoryNameVi = "Ăn uống",
        topCategorySpentVnd = 900_000L,
        notificationTitle = "Báo cáo 21:00",
        notificationSummary = "Tóm tắt",
        adviceItems = listOf("Chi tiêu đang nằm trong tầm kiểm soát."),
    )

    @Test
    fun classifyExpenseUsesHeaderKeyFallsBackOn404AndParsesCategory() = runBlocking {
        val urls = mutableListOf<String>()
        val headerKeys = mutableListOf<String?>()
        val bodies = mutableListOf<String>()

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            urls.add(req.url.toString())
            headerKeys.add(req.header("x-goog-api-key"))
            val buf = Buffer()
            req.body!!.writeTo(buf)
            bodies.add(buf.readUtf8())

            if (req.url.toString().contains("gemini-2.5-flash")) {
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                    .code(404).message("Not Found")
                    .body("""{"error":"not found"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            } else {
                val payload = """{"candidates":[{"content":{"parts":[{"text":"{\"category\":\"FOOD_DINING\"}"}]}}]}"""
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK")
                    .body(payload.toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }.build()

        val service = OkHttpGeminiDirectService(client, ExpenseNetworkModule.provideJson())
        val category = service.classifyExpense("AIzaTestKey123", "Bánh mì buổi sáng")

        assertEquals(ExpenseCategory.FOOD_DINING, category)
        assertEquals(2, urls.size)
        assertTrue(urls.all { !it.contains("AIzaTestKey123") })
        assertEquals(listOf("AIzaTestKey123", "AIzaTestKey123"), headerKeys)
        assertTrue(bodies.first().contains("Bánh mì buổi sáng"))
    }

    @Test
    fun generateFinancialInsightsSendsAggregatedNumbersOnlyAndReturnsNullOnError() = runBlocking {
        var capturedBody = ""
        val successClient = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val buf = Buffer()
            req.body!!.writeTo(buf)
            capturedBody = buf.readUtf8()
            val innerJson = """{"summary":"Chi tiêu tháng 12 đang ổn định.","adviceItems":["Giữ chi ăn uống dưới 100.000đ/ngày.","Đặt hạn mức thêm cho Mua sắm."]}"""
            val escaped = innerJson.replace("\"", "\\\"")
            val responseBody = """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(responseBody.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()

        val service = OkHttpGeminiDirectService(successClient, ExpenseNetworkModule.provideJson())
        val insights = service.generateFinancialInsights(
            apiKey = "AIzaTestKey123",
            report = sampleReport(),
            categoryTotalsVnd = mapOf(ExpenseCategory.FOOD_DINING to 900_000L),
            budgetLimitsVnd = mapOf(ExpenseCategory.FOOD_DINING to 1_200_000L),
        )

        assertNotNull(insights)
        assertEquals("Chi tiêu tháng 12 đang ổn định.", insights!!.summary)
        assertEquals(2, insights.adviceItems.size)
        assertTrue(capturedBody.contains("1500000"))
        assertTrue(capturedBody.contains("Ăn uống"))
        assertFalse(capturedBody.contains("AIzaTestKey123"))

        // Blank key returns null without network call.
        assertNull(
            service.generateFinancialInsights(
                apiKey = "   ",
                report = sampleReport(),
                categoryTotalsVnd = emptyMap(),
                budgetLimitsVnd = emptyMap(),
            ),
        )

        // HTTP 401/500 fails gracefully to null so UI keeps local rule-based analysis.
        val errorClient = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(401).message("Unauthorized")
                .body("""{"error":"invalid key"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val failingService = OkHttpGeminiDirectService(errorClient, ExpenseNetworkModule.provideJson())
        assertNull(
            failingService.generateFinancialInsights(
                apiKey = "bad-key",
                report = sampleReport(),
                categoryTotalsVnd = emptyMap(),
                budgetLimitsVnd = emptyMap(),
            ),
        )
    }
}
