# Bàn giao Phần 1 — Nền tảng (Foundation: T001–T004)

- **Branch:** `feat/01-foundation`
- **Base branch:** `main`
- **Link tạo Pull Request:** https://github.com/VuxLaan156/money-saver/compare/main...feat/01-foundation?expand=1
- **Tiêu đề PR đề xuất:** `feat(foundation): restore Gradle wrapper, dependencies, notification fixtures, and Room/Hilt foundation (T001-T004)`

## 1. Công việc đã hoàn thành

- **T001 (một phần):**
  - Khôi phục đầy đủ Gradle Wrapper 9.3.1 (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`).
  - Bổ sung ignore cho Python/backend trong `.gitignore`.
  - **Chưa chạy được trên máy hiện tại:** `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest` vì máy hiện chưa cài Android SDK (`ANDROID_HOME` trống, không có `local.properties`).
- **T002:**
  - Cập nhật `build.gradle.kts` và `app/build.gradle.kts` với bộ plugin tương thích AGP 9.1.1 / Gradle 9.3.1 / built-in Kotlin 2.2.21:
    - Compose (`2.2.21`), Kotlinx Serialization (`2.2.21`), KSP (`2.3.6`), Hilt (`2.59.2`).
    - Thư viện: Navigation Compose (`2.8.8`), Room (`2.8.1` + KSP + schema export `app/schemas`), Retrofit (`2.11.0` + `converter-kotlinx-serialization`), OkHttp (`4.12.0`), Vico (`2.1.3` compose + compose-m3), `coreLibraryDesugaring` (`desugar_jdk_libs:2.1.4` cho `java.time` ở `minSdk 24`).
- **T003:**
  - Tạo ma trận nguồn và bộ fixture tổng hợp/ẩn danh tại `app/src/test/resources/notifications/`:
    - `sources_matrix.json`, `vietcombank.json`, `techcombank.json`, `mbbank.json`, `bidv.json`, `momo.json`.
    - Bao phủ đủ các mẫu: chi, thu, thông báo trễ có timestamp, thiếu timestamp (fallback), chỉ số dư, OTP, khuyến mãi, mơ hồ, thương hiệu có dấu và chuỗi nhạy cảm cần loại bỏ (STK, số dư, SĐT, mã tham chiếu).
- **T004:**
  - Tạo domain model (`expense/domain/model/`): `ExpenseEnums.kt`, `Transaction.kt`, `MerchantMapping.kt`, `SupportedSource.kt`, `NotificationModels.kt`.
  - Tạo Room v1 (`expense/data/local/`): `TransactionEntity`, `ProcessedNotificationEventEntity`, `MerchantMappingEntity`, 3 DAO, `ExpenseTypeConverters`, `ExpenseDatabase` (`exportSchema = true`), `EntityMappers`, `SharedPrefsExpenseSettingsStore` (AI mặc định `false`, có `sessionVersion`).
  - Tạo `ExpenseRepository` + `LocalExpenseRepository` (`expense/data/repository/`), Hilt modules (`expense/di/ExpenseDatabaseModule.kt`), `MoneySaverApplication`.
  - Cập nhật `backup_rules.xml`, `data_extraction_rules.xml` và `AndroidManifest.xml` (`allowBackup="false"`, exclude database và `expense_settings.xml` theo Constitution I).
  - Bổ sung unit test nền tảng `FoundationModelAndFixtureTest.kt`.

## 2. Kiểm tra cần thực hiện khi có Android SDK

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

## 3. Việc tiếp theo cho Phần 2 (`feat/02-us1-notification-ledger`)

- **T005:** Viết parser theo từng nguồn (Vietcombank, Techcombank, MB Bank, BIDV, MoMo) + sanitizer + unit test kiểm chứng 100% fixture T003.
- **T006:** Tích hợp luồng ingestion khử trùng lặp nguyên tử vào repository + kiểm thử phát lại, phát lại sau xóa, hai giao dịch trùng số tiền.
- **T007:** Đăng ký `BankNotificationService` (`NotificationListenerService`) trong `AndroidManifest.xml` + bộ kiểm tra quyền đọc thông báo.
- **T008:** Màn hình trạng thái quyền & sổ giao dịch gần đây đọc từ Room Flow.
