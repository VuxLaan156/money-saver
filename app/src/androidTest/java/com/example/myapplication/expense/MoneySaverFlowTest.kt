package com.example.myapplication.expense

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.myapplication.MainActivity
import org.junit.Rule
import org.junit.Test

class MoneySaverFlowTest {
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()

    private fun waitFor(label: String) {
        ui.waitUntil(conditionDescription = label, timeoutMillis = 10_000) {
            ui.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun click(label: String) {
        waitFor(label)
        val node = ui.onNodeWithText(label)
        if (hasAnyAncestor(hasScrollAction()).matches(node.fetchSemanticsNode())) {
            node.performScrollTo()
        }
        node.assertIsDisplayed().performClick()
    }

    @Test
    fun offlineDemoAndManualEntry() {
        click("Cài đặt")
        waitFor("Chưa cấp quyền")
        click("Mẫu chi tiêu (45.000 ₫)")
        waitFor("Đã ghi mẫu hợp lệ")
        click("Mẫu thu nhập (200.000 ₫)")
        waitFor("Gia dinh")
        click("Mẫu không hợp lệ (OTP / Số dư)")
        waitFor("0 bản ghi mới")
        click("Ngân sách")
        waitFor("Ngân sách tháng (DEMO)")
        waitFor("Đặt hạn mức")
        ui.onAllNodesWithText("Đặt hạn mức")[0].performClick()
        waitFor("Số tiền nguyên dương (VND)")
        ui.onNodeWithText("Số tiền nguyên dương (VND)").performTextInput("50000")
        click("Lưu")
        waitFor("Sắp chạm")
        click("Sửa hạn mức")
        ui.onNodeWithText("Số tiền nguyên dương (VND)").performTextReplacement("40000")
        click("Lưu")
        waitFor("Vượt hạn mức")
        click("Gỡ hạn mức")
        ui.waitUntil(5_000) { ui.onAllNodesWithText("Sửa hạn mức").fetchSemanticsNodes().isEmpty() }
        click("Sổ thu chi")
        waitFor("Sổ giao dịch (DEMO)")
        waitFor("Highlands")
        ui.onNodeWithContentDescription("Thêm giao dịch thủ công").performClick()
        waitFor("Số tiền (VND)")
        ui.onNodeWithText("Số tiền (VND)").performTextInput("550.50")
        click("Lưu")
        waitFor("phải là số nguyên dương")
        ui.onNodeWithText("Số tiền (VND)").performTextReplacement("55000")
        ui.onNodeWithText("Mô tả").performTextInput("Bữa trưa")
        click("Lưu")
        waitFor("Bữa trưa")
        click("Bữa trưa")
        waitFor("Xóa giao dịch")
        ui.onNodeWithText("Mô tả").performTextReplacement("Bữa tối")
        click("Lưu")
        waitFor("Bữa tối")
        click("Bữa tối")
        click("Xóa giao dịch")
        waitFor("Sổ giao dịch (DEMO)")
        ui.onNodeWithText("Bữa tối").assertDoesNotExist()
        click("Tổng quan")
        waitFor("Cơ cấu chi")
        click("Ăn uống (1)")
        waitFor("Highlands")
        ui.onNodeWithText("Gia dinh", substring = true).assertDoesNotExist()
        click("Ăn uống")
        waitFor("Gia dinh")
        click("Cài đặt")
        waitFor("Đặt lại dữ liệu Demo")
        click("Đặt lại dữ liệu Demo")
        waitFor("Đã đặt lại toàn bộ")
        click("Tổng quan")
        waitFor("Chưa có dữ liệu")
        click("Thoát Demo")
        click("Sổ thu chi")
        waitFor("Chưa có giao dịch nào")
    }
}
