# Bàn giao Phần 4 — US3 & US4: Dashboard, Biểu đồ Vico & Chế độ Demo (T013–T015)

- **Branch:** `feat/04-us3-us4-dashboard-demo`
- **Base branch:** `feat/03-us2-classification-backend`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/feat/03-us2-classification-backend...feat/04-us3-us4-dashboard-demo?expand=1
- **Tiêu đề PR đề xuất:** `feat(us3,us4): implement period aggregation, Vico dashboard, Compose navigation, and offline demo simulator (T013-T015)`

## 1. Công việc đã hoàn thành

- **T013 — Biên kỳ & Tổng hợp chính xác (`expense/data/local/`, `expense/domain/usecase/`):**
  - `PeriodBounds.kt`: tính khoảng `[startInclusiveUtcMs, endExclusiveUtcMs)` theo múi giờ `Asia/Ho_Chi_Minh` cho cả ngày và tháng (giao dịch lúc `00:00` đầu kỳ thuộc kỳ mới).
  - `AggregatePeriodUseCase.kt`: cộng/trừ số nguyên VND có kiểm tra tràn (`Math.addExact`/`Math.subtractExact`), tính tổng thu, tổng chi, chênh lệch (`thu - chi`), cơ cấu theo danh mục (giữ nhóm riêng cho `Chưa phân loại`) và dữ liệu xu hướng theo giờ/ngày.
  - `PeriodAggregationTest.kt`: kiểm chứng kịch bản A5 và kiểm tra tràn số nguyên.
- **T014 — Dashboard, Vico Charts & Navigation (`expense/ui/dashboard/`, `expense/ui/navigation/`, `MainActivity.kt`):**
  - `DashboardViewModel.kt` + `DashboardScreen.kt`: chuyển đổi kỳ Ngày/Tháng, lùi/tiến kỳ, thẻ Tổng thu / Tổng chi / Chênh lệch, biểu đồ cột Vico (`CartesianChartHost`), danh sách cơ cấu danh mục có thể chạm để lọc sổ giao dịch, trạng thái trống với tổng `0 ₫`, và banner chế độ Demo có nút thoát nhanh.
  - `ExpenseNavGraph.kt`: thanh điều hướng 4 mục (*Tổng quan*, *Sổ thu chi*, *Ngân sách*, *Cài đặt*) + tuyến thêm/sửa giao dịch.
  - Cập nhật `MainActivity.kt` (`@AndroidEntryPoint`) chuyển launcher từ GridView khóa học cũ sang `MyApplicationTheme { ExpenseNavGraph() }`.
- **T015 — Trình mô phỏng Demo/Debug (`app/src/debug/`, `app/src/release/`, `expense/data/service/`, `expense/ui/settings/`):**
  - `DemoNotificationSimulator.kt` + `DemoFeatureConfig` (bật trong `debug`, tắt trong `release`): phát mẫu chi, mẫu thu và mẫu không hợp lệ (OTP/số dư) vào sổ `DEMO` qua **cùng `NotificationIngestionPipeline`** với luồng thật, không yêu cầu quyền thông báo, hoạt động hoàn toàn ngoại tuyến và không gọi AI.
  - `DemoSimulatorViewModel.kt` + `DemoSimulatorSection.kt`: gắn trực tiếp vào `SettingsScreen` kèm nút bật/tắt chế độ Demo và đặt lại sổ Demo.
  - `DemoSimulatorTest.kt`: kiểm chứng kịch bản A6 (tách sổ `LIVE`/`DEMO`, 0 request AI, đặt lại sổ).

## 2. Lưu ý khi build Android

- Kiểm tra phiên bản API Vico (`2.1.3`): trong `DashboardScreen.kt` đang dùng `columnSeries { series(...) }`. Nếu người build nâng cấp Vico lên 3.x thì đổi sang `columnModel { series(...) }`.

## 3. Việc tiếp theo cho Phần 5 (`feat/05-us5-monthly-budgets`)

- **T018:** Thêm bảng `monthly_budgets`, Room Migration `1 -> 2`, truy vấn tổng chi theo tháng/danh mục và test migration.
- **T019:** Màn hình Ngân sách (`expense/ui/budget/`) cho phép đặt/sửa/gỡ hạn mức tháng từng danh mục chi đã xác định, kiểm tra đầu vào nghiêm ngặt và hiển thị cảnh báo/tiến độ trên cả màn hình Ngân sách & Dashboard.
- **T020:** Use case đánh giá ngân sách theo BR-09..BR-12 bằng phép nhân số nguyên chính xác (80%/100%), tính lại nguyên tử khi sửa/xóa/chuyển danh mục/đổi tháng và thông báo Android không lặp (tách biệt quyền gửi thông báo và chế độ demo) + unit test phủ A8–A11.
