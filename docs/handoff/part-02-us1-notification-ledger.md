# Bàn giao Phần 2 — US1: Xử lý thông báo đã nhận & Sổ cục bộ (T005–T008)

- **Branch:** `feat/02-us1-notification-ledger`
- **Base branch:** `feat/01-foundation`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/feat/01-foundation...feat/02-us1-notification-ledger?expand=1
- **Tiêu đề PR đề xuất:** `feat(us1): implement bank notification parsers, atomic deduplication, listener service, and ledger/settings UI (T005-T008)`

## 1. Công việc đã hoàn thành

- **T005 — Parser theo nguồn & Sanitizer (`expense/data/service/`):**
  - `NotificationTextSanitizer.kt`: loại bỏ số dư (`SD`/`Số dư`), số tài khoản (`TK`/`Tai khoan`), mã tham chiếu (`Ref`/`Ma GD`/`FT...`), số điện thoại và chuỗi số dài; trích xuất `merchantKey` đáng tin cậy cho thương hiệu/cửa hàng đã nhận diện và hàm kiểm tra an toàn trước khi gọi AI.
  - `NotificationTimestampParser.kt`: tách thời điểm giao dịch theo múi giờ `Asia/Ho_Chi_Minh` (`dd-MM-yyyy`, `dd/MM/yyyy`, `dd/MM/yy`), tự fallback về thời điểm nhận nếu thông báo thiếu mốc giờ (FR-002, A11).
  - `BankNotificationParser.kt`: xử lý 5 nguồn mục tiêu MVP (Vietcombank, Techcombank, MB Bank, BIDV, MoMo); lọc bỏ OTP, khuyến mãi, chỉ số dư, nguồn ngoài allowlist và số tiền mơ hồ; tạo `eventFingerprint` SHA-256 ổn định chống phát lại nhưng phân biệt hai giao dịch riêng trùng số tiền.
  - `BankNotificationParserTest.kt`: kiểm chứng toàn bộ fixture JSON từ T003.
- **T006 — Ghi nhận nguyên tử & Khử trùng lặp (`expense/data/repository/`):**
  - Mở rộng `ExpenseRepository` / `LocalExpenseRepository` với `ingestParsedNotification` dùng Room `withTransaction` + `ProcessedNotificationEventDao.insertIgnore`.
  - Tạo `NotificationIngestionPipeline` (luồng chung cho cả thông báo thật và demo), `LocalCategoryResolver`, `PostIngestionHook`.
  - `NotificationIngestionDeduplicationTest.kt`: kiểm thử phát lại đồng thời, phát lại sau khi xóa (không tái tạo bản ghi) và hai sự kiện riêng trùng số tiền/mô tả.
- **T007 — Notification Listener & Quyền (`expense/data/service/`, `AndroidManifest.xml`):**
  - `NotificationPermissionChecker.kt` và `BankNotificationService.kt` (`@AndroidEntryPoint`): kiểm tra quyền + allowlist package **trước** khi đọc extras thông báo và không ghi log nội dung giao dịch (Constitution I).
  - Đăng ký `BankNotificationService` với `BIND_NOTIFICATION_LISTENER_SERVICE` trong `AndroidManifest.xml`.
- **T008 — Màn hình Quyền & Sổ giao dịch (`expense/ui/`):**
  - `VndFormatter.kt` (định dạng VND tiếng Việt + giờ `Asia/Ho_Chi_Minh`).
  - `SettingsViewModel.kt` + `SettingsScreen.kt`: hiển thị trạng thái quyền đọc thông báo, tự refresh khi `ON_RESUME`, lối mở cài đặt Android, nút bật/tắt AI (mặc định tắt) và danh sách nguồn MVP.
  - `TransactionLedgerViewModel.kt` + `TransactionLedgerScreen.kt`: hiển thị sổ từ Room `Flow`, trạng thái trống, hỗ trợ ngoại tuyến và lọc theo danh mục.

## 2. Việc tiếp theo cho Phần 3 (`feat/03-us2-classification-backend`)

- **T009:** Phân loại cục bộ 2 tầng (Quy tắc cá nhân `merchant_mappings` → Từ điển từ khóa Việt/thương hiệu) + unit test.
- **T010:** Màn hình thêm/sửa/xóa giao dịch thủ công, tự lưu quy tắc cá nhân khi sửa danh mục chi và tăng `editVersion`.
- **T011:** Khởi tạo `backend/` bằng FastAPI + Pydantic + Gemini Flash adapter + rate limit + kiểm thử `pytest` theo `contracts/classify.openapi.json`.
- **T012:** Tích hợp Retrofit client, timeout 5s, hàng chờ giới hạn và cập nhật AI có điều kiện (chặn ghi đè sau chỉnh sửa/xóa, tắt AI và chế độ demo).
