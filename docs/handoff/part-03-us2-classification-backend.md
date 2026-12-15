# Bàn giao Phần 3 — US2: Phân loại 3 tầng, CRUD thủ công & Backend FastAPI (T009–T012)

- **Branch:** `feat/03-us2-classification-backend`
- **Base branch:** `feat/02-us1-notification-ledger`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/feat/02-us1-notification-ledger...feat/03-us2-classification-backend?expand=1
- **Tiêu đề PR đề xuất:** `feat(us2): implement 2-tier local classifier, manual CRUD with learning, FastAPI Gemini backend, and conditional AI client (T009-T012)`

## 1. Công việc đã hoàn thành

- **T009 — Phân loại cục bộ 2 tầng (`expense/domain/usecase/`):**
  - `ClassifyExpenseLocallyUseCase.kt`: ưu tiên quy tắc cá nhân (`merchant_mappings` / `MEMORY`) trước từ điển từ khóa Việt & thương hiệu (`KEYWORD`), fallback `UNCATEGORIZED`. Gắn trực tiếp vào `NotificationIngestionPipeline` qua `ExpenseServiceModule`.
  - `ClassifyExpenseLocallyUseCaseTest.kt`: kiểm thử xung đột quy tắc cá nhân thắng từ khóa, 5 nhóm từ khóa Việt/thương hiệu và trường hợp mô tả lạ.
- **T010 — Thêm / Sửa / Xóa thủ công & Học quy tắc (`expense/ui/transaction/`):**
  - `TransactionEditorViewModel.kt` + `TransactionEditorScreen.kt`: nhập/sửa chiều thu/chi, kiểm tra số tiền VND nguyên dương, tự động ép nhóm `Thu nhập` khi chọn thu và cho chọn danh mục chi khi chọn chi, xóa giao dịch và tự lưu `merchant_mappings` trong cùng Room transaction khi sửa danh mục chi có `merchantKey`.
- **T011 — Backend FastAPI + Gemini Flash (`backend/`):**
  - `backend/app/schemas.py`, `provider.py`, `rate_limit.py`, `main.py`, `backend/requirements.txt`.
  - Triển khai chính xác `POST /v1/classify` theo `specs/001-student-expense-tracker/contracts/classify.openapi.json`: chỉ nhận `{"description": "..."}` (1–160 ký tự, cấm `extra` field), trả `200`, `413` (body vượt giới hạn), `422` (`INVALID_INPUT`), `429` (`RATE_LIMITED`), `503` (`PROVIDER_UNAVAILABLE`), không lưu và không log nội dung giao dịch.
  - **Đã chạy kiểm thử thực tế:** `.\backend\.venv\Scripts\python.exe -m pytest backend\tests -v` → **7/7 PASSED**.
- **T012 — AI Client có điều kiện (`expense/data/remote/`, `expense/di/`):**
  - `ClassifyApiService.kt`, `ExpenseNetworkModule.kt` (OkHttp/Retrofit timeout 5 giây).
  - `AiClassificationCoordinator.kt`: hàng chờ giới hạn (`Channel` capacity 32), chặn `DEMO` và khoản thu, mặc định tắt, kiểm tra `aiEnabled` + `sessionVersion` trước khi gửi và trước khi ghi, cập nhật Room có điều kiện theo `editVersion` + trạng thái `UNCATEGORIZED` (không ghi đè sửa tay, không tái tạo bản ghi đã xóa).
  - `AiClassificationCoordinatorTest.kt`: kiểm thử tắt AI, chế độ demo, bật/tắt giữa chừng, phản hồi muộn sau sửa/xóa và enum không hợp lệ.

## 2. Lệnh kiểm thử đã chạy

```powershell
.\backend\.venv\Scripts\python.exe -m pytest backend\tests -v
# Kết quả: 7 passed in 1.00s
```

## 3. Việc tiếp theo cho Phần 4 (`feat/04-us3-us4-dashboard-demo`)

- **T013:** Truy vấn biên kỳ ngày/tháng theo `Asia/Ho_Chi_Minh` → UTC `[start, end)`, cộng số nguyên VND có kiểm tra tràn + unit test ranh giới `00:00`.
- **T014:** Dashboard (tổng thu, tổng chi, chênh lệch, biểu đồ Vico theo danh mục & xu hướng, chạm danh mục lọc sổ, trạng thái trống), Compose Navigation và chuyển `MainActivity.kt` sang Compose app.
- **T015:** Simulator demo/debug (`app/src/debug/`) với fixture hư cấu, chuyển đổi sổ `LIVE`/`DEMO`, đặt lại sổ demo qua pipeline chung (0 request AI).
