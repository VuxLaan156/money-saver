# Bàn giao Phần 6 (Tổng kết) — Kiểm thử Nghiệm thu & Bàn giao Cuối cùng

- **Branch:** `feat/06-qa-acceptance-handoff`
- **Base branch:** `feat/05-us5-monthly-budgets`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/feat/05-us5-monthly-budgets...feat/06-qa-acceptance-handoff?expand=1
- **Tiêu đề PR đề xuất:** `test(qa): add Room instrumented acceptance & SC-002 P95 benchmark tests and final handoff (T016-T017 prep)`

## 1. Tổng hợp toàn bộ chuỗi Branch & Pull Request (Stacked PRs)

Merge lần lượt theo thứ tự từ Phần 1 → Phần 6 (hoặc tạo PR từng phần theo base branch bên dưới):

| Phần | Phạm vi Task | Branch | Base Branch | Link tạo PR | Tài liệu bàn giao |
| --- | --- | --- | --- | --- | --- |
| 1 | Foundation (T001–T004) | `feat/01-foundation` | `main` | [Tạo PR #1](https://github.com/VuxLaan156/money-saver/compare/main...feat/01-foundation?expand=1) | `docs/handoff/part-01-foundation.md` |
| 2 | US1 Notification & Ledger (T005–T008) | `feat/02-us1-notification-ledger` | `feat/01-foundation` | [Tạo PR #2](https://github.com/VuxLaan156/money-saver/compare/feat/01-foundation...feat/02-us1-notification-ledger?expand=1) | `docs/handoff/part-02-us1-notification-ledger.md` |
| 3 | US2 Classification, CRUD & FastAPI (T009–T012) | `feat/03-us2-classification-backend` | `feat/02-us1-notification-ledger` | [Tạo PR #3](https://github.com/VuxLaan156/money-saver/compare/feat/02-us1-notification-ledger...feat/03-us2-classification-backend?expand=1) | `docs/handoff/part-03-us2-classification-backend.md` |
| 4 | US3 Dashboard & US4 Demo (T013–T015) | `feat/04-us3-us4-dashboard-demo` | `feat/03-us2-classification-backend` | [Tạo PR #4](https://github.com/VuxLaan156/money-saver/compare/feat/03-us2-classification-backend...feat/04-us3-us4-dashboard-demo?expand=1) | `docs/handoff/part-04-us3-us4-dashboard-demo.md` |
| 5 | US5 Monthly Budgets & Alerts (T018–T020) | `feat/05-us5-monthly-budgets` | `feat/04-us3-us4-dashboard-demo` | [Tạo PR #5](https://github.com/VuxLaan156/money-saver/compare/feat/04-us3-us4-dashboard-demo...feat/05-us5-monthly-budgets?expand=1) | `docs/handoff/part-05-us5-monthly-budgets.md` |
| 6 | QA Acceptance & Final Handoff | `feat/06-qa-acceptance-handoff` | `feat/05-us5-monthly-budgets` | [Tạo PR #6](https://github.com/VuxLaan156/money-saver/compare/feat/05-us5-monthly-budgets...feat/06-qa-acceptance-handoff?expand=1) | `docs/handoff/part-06-qa-and-final-handoff.md` |

## 2. Trạng thái chi tiết theo `tasks.md`

- **Đã triển khai đầy đủ mã nguồn & unit test (17/20 task):** `T002`, `T003`, `T004`, `T005`, `T006`, `T007`, `T008`, `T009`, `T010`, `T011`, `T012`, `T013`, `T014`, `T015`, `T018`, `T019`, `T020`.
- **Đã chạy kiểm chứng thực tế trên máy hiện tại:**
  - `Gradle Wrapper 9.3.1` đã khôi phục (`gradlew`, `gradlew.bat`, `gradle-wrapper.jar`).
  - `backend/tests/test_classify_api.py` (FastAPI + Pydantic + rate limit + OpenAPI enum contract): **7/7 PASSED**.
- **Đã viết sẵn bộ Instrumented Test nghiệm thu (`app/src/androidTest/`):**
  - `ExpenseDatabaseAcceptanceTest.kt`: kiểm chứng A1/A3 (Room dedup, học quy tắc cá nhân, chặn AI muộn), A8/A9 (Room budget recomputation khi sửa/xóa), và **A7 / SC-002** (đo P95 nearest-rank cho 100 giao dịch tuần tự ≤ 2 giây).
- **3 hạng mục còn chờ chạy trên máy có Android SDK API 36.1 + Pixel 9 Emulator:**
  - `T001` (phần xác nhận `:app:assembleDebug` & `:app:testDebugUnitTest`).
  - `T016` (chạy nghiệm thu `quickstart.md` A1–A11 trên Pixel 9 Emulator và xác nhận nguồn thật bằng mẫu ẩn danh trên thiết bị được phép).
  - `T017` (chạy `connectedDebugAndroidTest` trên Pixel 9 Emulator ở chế độ máy bay để ghi nhận kết quả P95 thực tế, kiểm tra payload mạng và backup).

## 3. Hướng dẫn cho người tiếp theo (khi mở trên máy có Android Studio / SDK)

1. Checkout nhánh mới nhất `feat/06-qa-acceptance-handoff` (hoặc merge lần lượt PR #1 → PR #6 vào `main`).
2. Cấu hình `local.properties` với `sdk.dir=<đường dẫn Android SDK có API 36.1>`.
3. Chạy kiểm thử Android & Backend:

```powershell
# 1) Build & Unit Tests Android
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest

# 2) Instrumented Tests & SC-002 P95 trên Pixel 9 Emulator
.\gradlew.bat :app:connectedDebugAndroidTest

# 3) Backend FastAPI tests
python -m venv backend\.venv
.\backend\.venv\Scripts\python.exe -m pip install -r backend\requirements.txt
.\backend\.venv\Scripts\python.exe -m pytest backend\tests -v
```

4. Kiểm tra nhỏ có thể cần chỉnh nếu phiên bản thư viện thay đổi lúc Gradle sync lần đầu:
   - Phiên bản Vico (`2.1.3` trong `app/build.gradle.kts`): nếu nâng cấp Vico lên 3.x, đổi `columnSeries` trong `DashboardScreen.kt` sang `columnModel`.
   - Khi build thành công với Room KSP, thư mục `app/schemas/` sẽ tự xuất JSON schema v2 để phục vụ migration tương lai.
5. Sau khi chạy đạt toàn bộ `T001`, `T016`, `T017`, đánh dấu `[X]` trong `specs/001-student-expense-tracker/tasks.md` và ghi kết quả đo P95 vào hồ sơ nghiệm thu.
