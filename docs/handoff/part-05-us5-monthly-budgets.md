# Bàn giao Phần 5 — US5: Ngân sách tháng & Cảnh báo chi tiêu (T018–T020)

- **Branch:** `feat/05-us5-monthly-budgets`
- **Base branch:** `feat/04-us3-us4-dashboard-demo`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/feat/04-us3-us4-dashboard-demo...feat/05-us5-monthly-budgets?expand=1
- **Tiêu đề PR đề xuất:** `feat(us5): implement monthly category budgets, Room migration 1->2, BR-09..BR-12 alert evaluator, and Android notifications (T018-T020)`

## 1. Công việc đã hoàn thành

- **T018 — CSDL & Room Migration (`expense/data/local/`, `expense/di/`):**
  - Thêm `MonthlyBudget` / `MonthlyBudgetStatus` (`expense/domain/model/MonthlyBudget.kt`).
  - Thêm `MonthlyBudgetEntity`, `MonthlyBudgetDao`, truy vấn `listExpenseAmountsForCategoryInRange` trong `TransactionDao`.
  - Nâng `ExpenseDatabase` lên `version = 2` kèm `MIGRATION_1_2` tạo bảng `monthly_budgets` và đăng ký migration trong `ExpenseDatabaseModule`.
  - Cập nhật `resetDemoLedger()` để xóa luôn hạn mức thuộc sổ `DEMO`.
- **T019 — Giao diện Ngân sách & Cảnh báo trên Dashboard (`expense/ui/budget/`, `expense/ui/navigation/`):**
  - `BudgetViewModel.kt` + `BudgetScreen.kt`: chọn tháng theo giờ Việt Nam, hiển thị đủ 6 danh mục chi đã xác định (*Ăn uống, Di chuyển, Mua sắm, Học tập, Tiện ích, Khác*), thanh tiến độ, số còn lại hoặc số vượt, cho đặt/sửa/gỡ hạn mức cho tháng hiện tại & tương lai, khóa chỉnh sửa tháng cũ, từ chối giá trị trống/0/âm/lẻ đồng và giữ nguyên giao dịch khi gỡ hạn mức.
  - `DashboardBudgetAlertsBanner`: hiển thị cảnh báo ngay trên Dashboard (hoạt động cả khi từ chối quyền thông báo Android hoặc đang ở chế độ Demo).
  - Gắn `BudgetScreen` và `DashboardBudgetAlertsBanner` vào `ExpenseNavGraph.kt`.
- **T020 — Logic BR-09..BR-12 & Thông báo Android (`expense/domain/usecase/`, `expense/data/service/`, `expense/data/repository/`):**
  - `EvaluateMonthlyBudgetUseCase.kt`: so sánh ngưỡng 80% / 100% / >100% bằng `BigInteger` chính xác trước khi làm tròn (`spent * 5 >= limit * 4`), tránh tràn số và sai số dấu phẩy động.
  - Tính lại nguyên tử trong cùng Room `withTransaction` mỗi khi nhận thông báo, thêm/sửa/xóa giao dịch, AI phân loại xong hoặc đặt/sửa hạn mức (bao gồm cả cặp `(tháng cũ, danh mục cũ)` và `(tháng mới, danh mục mới)`).
  - `BudgetAlertNotifier.kt` + `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />`: 1 thông báo/danh mục/tháng hiện tại ở sổ `LIVE`; chỉ gửi khi tăng mức (nhảy nhiều mức chỉ báo mức cao nhất), không lặp cùng mức, thu hồi khi giảm mức hoặc gỡ hạn mức, không phát cho tháng cũ hoặc sổ `DEMO`.
  - `EvaluateMonthlyBudgetUseCaseTest.kt`: phủ đủ kịch bản A8, A9, A10, A11.

## 2. Việc tiếp theo cho Phần 6 (`feat/06-qa-acceptance-handoff`)

- Chuẩn bị bộ Instrumented Test Android (`app/src/androidTest/`) cho Room Migration `1 -> 2` và benchmark SC-002 (100 giao dịch tuần tự đo P95 nearest-rank ≤ 2 giây).
- Chạy lại toàn bộ `pytest backend/tests`, tổng hợp hồ sơ nghiệm thu & bàn giao cuối cùng cho máy có Android SDK / Pixel 9 Emulator để hoàn tất T001 (build Android) và T016–T017.
