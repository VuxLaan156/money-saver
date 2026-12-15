# Money Saver · Hồ sơ đối chiếu nghiệm thu (cập nhật 15/12/2026)

Nhánh kiểm chứng bổ sung: `feat/08-acceptance-gaps` (tiếp nối `feat/07-ui-ux-redesign` đã hợp nhất vào `main`).

## Tổng hợp kết quả chạy mới nhất

- **Android Build & Unit Tests (`.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`)**: Qua **34/34** kiểm thử JVM trên 12 test suite (0 lỗi, 0 bỏ qua), gồm kiểm thử parser 5 nguồn (27 mẫu), khử trùng lặp phát lại, `BankNotificationListenerHandlerTest` (guard quyền + allowlist trước khi đọc payload), `AiClassificationCoordinatorTest` + `AiClassificationEndToEndTest` (OkHttp/Retrofit ↔ HTTP server cục bộ), `EvaluateMonthlyBudgetUseCaseTest` (ngưỡng BR-09–BR-12 và hạ mức rồi tăng lại), `PeriodAggregationTest`, `DemoSimulatorTest` và `VndFormatterAndEditorTest`.
- **Android Instrumented Tests (`.\gradlew.bat :app:connectedDebugAndroidTest` trên Pixel 9 AVD, Android 16)**: Qua **13/13** kiểm thử trên thiết bị thật ảo hóa (0 lỗi, 0 bỏ qua):
  - `ExampleInstrumentedTest`: 1/1
  - `ExpenseDatabaseAcceptanceTest`: 11/11 (bao phủ Room migration v1→v2, A1, A2 qua `cmd notification allow_listener`/`disallow_listener`, A3 kể cả phản hồi AI sau khi xóa, A5 ranh giới 00:00 + Uncategorized, A7/SC-002, A8 qua đóng/mở lại Room, A9 chuyển & xóa khoản chi, A10 từ chối quyền & tách demo, A11 giao dịch trễ qua tháng, và T020 dùng `NotificationManager` thật thay thế/thu hồi khi sang tháng/chèn xóa đồng thời).
  - `MoneySaverFlowTest`: 1/1 (luồng Compose UI end-to-end qua tất cả 5 màn hình mới + Demo + Ngân sách + Nhập/Sửa/Xóa).
- **SC-002 Latency (A7)**: 100 sự kiện tuần tự vào Room trên Pixel 9 đạt **p95 = 9 ms** (`MoneySaverQA: SC-002 count=100 p95=9ms`) so với ngưỡng 2.000 ms.
- **Backend FastAPI (`.\backend\.venv\Scripts\python.exe -m pytest backend\tests -v`)**: Qua **9/9** kiểm thử, bao gồm contract OpenAPI, giới hạn kích thước 413, rate limit 429, từ chối trường thừa 422, và `GeminiFlashProvider` mock transport (thiếu API key, schema đầu ra, HTTP 500, timeout).

## Ma trận nghiệm thu A1–A11

| Ca | Trạng thái | Bằng chứng kiểm chứng |
| --- | --- | --- |
| A1 · US1 | Đạt | `BankNotificationParserTest`, `NotificationIngestionDeduplicationTest`, `ExpenseDatabaseAcceptanceTest.scenarioA1FullMatrixSixEventsProduceExactlyThreeRecords` (6 mẫu -> đúng 3 bản ghi). |
| A2 · US1 | Đạt (với nguồn giả lập/fixture) | `ExpenseDatabaseAcceptanceTest.scenarioA2AndroidNotificationListenerGrantAndRevoke` kiểm chứng bật/tắt `NotificationListenerService` thật trên Android 16; `BankNotificationListenerHandlerTest` kiểm chứng 0 lần đọc payload khi tắt quyền hoặc nguồn chưa xác minh và hoạt động đúng với nguồn đã xác minh. Còn chờ mẫu ẩn danh trên thiết bị thật để đổi cờ `verified = true` cho 5 app ngân hàng. |
| A3 · US2 | Đạt | `ClassifyExpenseLocallyUseCaseTest`, `AiClassificationCoordinatorTest`, `ExpenseDatabaseAcceptanceTest.scenarioA1AndA3RoomDeduplicationPersonalLearningAndLateAiGuard` (kể cả xóa rồi AI phản hồi muộn). |
| A4 · US2 | Đạt (HTTP nội bộ & provider giả) | `AiClassificationCoordinatorTest`, `AiClassificationEndToEndTest` (OkHttp/Retrofit ↔ `HttpServer` nội bộ), `backend/tests/test_classify_api.py` (9/9). Chỉ còn xác nhận khi triển khai server HTTPS thật với `GEMINI_API_KEY` thật. |
| A5 · US3 | Đạt | `PeriodAggregationTest`, `ExpenseDatabaseAcceptanceTest.scenarioA5RoomPeriodBoundsAndUncategorized`. |
| A6 · US4 | Đạt | `DemoSimulatorTest`, `MoneySaverFlowTest.offlineDemoAndManualEntry`. |
| A7 · SC-002 | Đạt | `ExpenseDatabaseAcceptanceTest.scenarioA7Sc002Latency100SequentialEventsP95Under2Seconds` (`p95 = 9 ms`). |
| A8 · US5 | Đạt | `EvaluateMonthlyBudgetUseCaseTest.scenarioA8ExactThresholdsAndNonRepeatingCumulativeAlerts`, `ExpenseDatabaseAcceptanceTest.scenarioA8RoomCumulativeAlertsAcrossReopen` (tích lũy 0, 1, 1, 2, 3, 3 qua mở lại DB). |
| A9 · US5 | Đạt | `EvaluateMonthlyBudgetUseCaseTest`, `ExpenseDatabaseAcceptanceTest.scenarioA8AndA9RoomBudgetTransitionsAcrossEditAndDelete`. |
| A10 · US5 | Đạt | `EvaluateMonthlyBudgetUseCaseTest`, `ExpenseDatabaseAcceptanceTest.scenarioA10RoomRemoveLimitNextMonthDemoAndDeniedPermission`, `MoneySaverFlowTest`. |
| A11 · US1, US5 | Đạt | `EvaluateMonthlyBudgetUseCaseTest`, `ExpenseDatabaseAcceptanceTest.delayedExpenseUsesTransactionMonthAndMissingDateUsesReceiptMonth`. |

## Task hoàn thiện bổ sung

- **T020 (Đạt — `[X]`)**: Bổ sung tag theo tháng/danh mục cho `AndroidBudgetAlertNotifier`, tự thu hồi thông báo tháng cũ (`cancelStaleMonthAlerts`), đồng bộ khi mở màn Ngân sách, và khóa `alertDispatchMutex` + kiểm tra lại trạng thái Room mới nhất trước khi gửi/hủy thông báo để chống stale khi cập nhật đồng thời; kiểm chứng trên `NotificationManager` thật của Android 16.
- **T007 & T012 & T016**: Đã hoàn thiện toàn bộ hạ tầng kiểm thử và cơ chế an toàn trong mã nguồn; chỉ giữ mở phần phụ thuộc bên ngoài (xác minh package/mẫu ẩn danh của 5 app ngân hàng thật trên thiết bị thật và chạy với `GEMINI_API_KEY` + HTTPS backend thật).
