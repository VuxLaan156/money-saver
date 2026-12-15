package com.example.myapplication.expense

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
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
        val node = ui.onAllNodesWithText(label).onFirst()
        runCatching { node.performScrollTo() }
        node.assertIsDisplayed().performClick()
    }

    private fun clickTab(label: String) {
        val matcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasText(label)
        ui.waitUntil(conditionDescription = "Tab $label", timeoutMillis = 10_000) {
            ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNode(matcher).assertIsDisplayed().performClick()
    }

    private fun clickContentDescription(description: String) {
        ui.waitUntil(conditionDescription = description, timeoutMillis = 10_000) {
            ui.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        val node = ui.onAllNodesWithContentDescription(description).onFirst()
        runCatching { node.performScrollTo() }
        node.assertIsDisplayed().performClick()
    }

    @Test
    fun offlineDemoAndManualEntry() {
        // 1. Settings -> Reset any prior demo state -> Permission status + Notification Simulator
        clickTab("Cài đặt")
        waitFor("Chưa cấp quyền")
        click("Đặt lại dữ liệu Demo")
        waitFor("Đã đặt lại toàn bộ")
        click("Notification simulator (gửi từng mẫu)")
        click("Mẫu chi tiêu (45.000 ₫)")
        waitFor("Đã ghi mẫu hợp lệ")
        click("Mẫu thu nhập (200.000 ₫)")
        waitFor("Gia dinh")
        click("Mẫu không hợp lệ (OTP / Số dư)")
        waitFor("0 bản ghi mới")

        // 2. Budget -> Set, Edit (Near -> Over), Remove
        clickTab("Ngân sách")
        waitFor("DEMO")
        click("Đặt hạn mức")
        waitFor("Hạn mức tháng (VND)")
        ui.onNodeWithText("Hạn mức tháng (VND)").performTextInput("50000")
        click("Lưu hạn mức")
        waitFor("Sắp chạm")

        click("Sửa hạn mức")
        waitFor("Hạn mức tháng (VND)")
        ui.onNodeWithText("Hạn mức tháng (VND)").performTextReplacement("40000")
        click("Lưu hạn mức")
        waitFor("Vượt hạn mức")

        ui.onAllNodesWithText("Gỡ hạn mức")[0].performClick()
        ui.waitUntil(5_000) { ui.onAllNodesWithText("Sửa hạn mức").fetchSemanticsNodes().isEmpty() }

        // 3. Transactions -> Central + Add -> Invalid decimal -> Valid -> Edit -> Delete confirm
        clickTab("Giao dịch")
        waitFor("Highlands")
        clickContentDescription("Thêm giao dịch thủ công")
        waitFor("Số tiền (VND)")
        ui.onNodeWithText("Số tiền (VND)").performTextInput("550.50")
        click("Lưu giao dịch")
        waitFor("phải là số nguyên dương")

        ui.onNodeWithText("Số tiền (VND)").performTextReplacement("55000")
        ui.onNodeWithText("Mô tả").performTextInput("Bữa trưa")
        click("Lưu giao dịch")
        waitFor("Bữa trưa")

        click("Bữa trưa")
        waitFor("Chỉnh sửa giao dịch")
        ui.onNodeWithText("Mô tả").performTextReplacement("Bữa tối")
        click("Lưu giao dịch")
        waitFor("Bữa tối")

        click("Bữa tối")
        waitFor("Xóa giao dịch")
        click("Xóa giao dịch")
        waitFor("Xóa giao dịch?")
        click("Xóa")
        waitFor("Highlands")
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("Bữa tối").fetchSemanticsNodes().isEmpty()
        }

        // 4. Dashboard -> Category breakdown drilldown -> Clear filter
        clickTab("Tổng quan")
        waitFor("Cơ cấu chi tiêu")
        click("Ăn uống (1)")
        waitFor("Xóa bộ lọc")
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("Gia dinh", substring = true).fetchSemanticsNodes().isEmpty()
        }
        waitFor("Highlands")
        click("Xóa bộ lọc")
        waitFor("Gia dinh")

        // 5. Settings -> Tạo dữ liệu mẫu + Privacy toggle + Theme toggle -> Reset -> Exit Demo
        clickTab("Cài đặt")
        click("Tạo dữ liệu mẫu")
        waitFor("giao dịch và 5 hạn mức mẫu")

        click("Tối")
        click("Sáng")
        click("Hệ thống")

        clickTab("Tổng quan")
        waitFor("Xu hướng chi tiêu")
        waitFor("Cơ cấu chi tiêu")
        clickContentDescription("Ẩn số tiền")
        waitFor("•••••••• ₫")
        clickContentDescription("Hiện số tiền")

        clickTab("Cài đặt")
        click("Đặt lại dữ liệu Demo")
        waitFor("Đã đặt lại toàn bộ")

        clickTab("Tổng quan")
        waitFor("Chưa có dữ liệu")
        click("DEMO · Thoát")
        clickTab("Giao dịch")
        waitFor("Chưa có giao dịch nào")
    }
}
