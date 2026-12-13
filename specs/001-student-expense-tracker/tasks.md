# Danh sách công việc — Student Expense Tracker

`[P]` là công việc có thể làm song song với công việc cùng pha khi đã có đầu vào. Các đường dẫn tính từ gốc dự án. `<expense>` là `app/src/main/java/com/example/myapplication/expense/`.

## Pha 1 — Nền tảng

- [ ] T001 Kiểm tra baseline Gradle và SDK, bổ sung Wrapper nếu thiếu, xác nhận `:app:assembleDebug` và `:app:testDebugUnitTest` chạy được trước khi thêm tính năng.
- [ ] T002 Thêm cấu hình Android cho Navigation Compose, Room/KSP, Retrofit/Serialization, Hilt và Vico trong `app/build.gradle.kts` và cấu hình plugin liên quan. Xác nhận tương thích với baseline T001.
- [ ] T003 [P] Tạo fixture và ma trận package/mẫu thu, chi, dữ liệu mơ hồ, số dư, OTP, nhiễu, phát lại cho từng nguồn mục tiêu tại `app/src/test/resources/notifications/`. Giữ thông báo hư cấu hoặc đã ẩn danh.
- [ ] T004 Tạo domain model, Room schema, DAO, repository cục bộ, cấu hình DI và backup rules theo [data-model.md](data-model.md) tại `<expense>/domain/`, `<expense>/data/local/`, `<expense>/di/` và `app/src/main/res/xml/`.

## Pha 2 — US1, ghi nhận và lưu ngoại tuyến

- [ ] T005 [US1] Viết parser theo nguồn và test trích xuất, làm sạch, bỏ qua trường hợp mơ hồ với fixture T003 tại `<expense>/data/service/` và `app/src/test/`. FR-002, SC-001.
- [ ] T006 [US1] Ghi giao dịch và dấu phát lại nguyên tử tại `<expense>/data/repository/`. Kiểm thử phát lại đồng thời, phát lại sau khởi động, sau khi xóa và trường hợp hai giao dịch trùng số tiền. FR-003, SC-003.
- [ ] T007 [US1] Đăng ký listener, lọc nguồn đã xác minh và kiểm tra thông báo mới sau khi cấp/thu hồi quyền tại `app/src/main/AndroidManifest.xml` và `<expense>/data/service/`. FR-001.
- [ ] T008 [US1] Xây màn hình quyền và sổ gần đây, hiển thị giao dịch từ Flow trong `<expense>/ui/settings/` và `<expense>/ui/transaction/`. Kiểm thử quyền bị từ chối, mất mạng, mở lại sổ. FR-001, FR-003.

## Pha 3 — US2, phân loại và chỉnh sửa

- [ ] T009 [US2] Tích hợp quy tắc cá nhân → từ khóa vào giao dịch chi trước lần ghi đầu tiên. Kiểm thử xung đột và mô tả không có khóa rõ ràng tại `<expense>/domain/usecase/`. FR-004, SC-003.
- [ ] T010 [US2] Hoàn thiện thêm/sửa/xóa, lưu quy tắc cùng lần sửa và cập nhật Flow trong `<expense>/ui/transaction/` và `<expense>/data/repository/`. FR-005, SC-003.
- [ ] T011 [P] [US2] Tạo FastAPI, cấu hình Gemini Flash phía server, validation và giới hạn lưu lượng với provider giả, dựa trên [hợp đồng](contracts/classify.openapi.json) tại `backend/app/` và `backend/tests/`. FR-006, SC-005.
- [ ] T012 [US2] Tích hợp cài đặt bật/tắt, sanitizer cho payload, Retrofit, timeout và cập nhật kết quả có điều kiện tại `<expense>/data/remote/` và `<expense>/data/repository/`. Kiểm thử bật/tắt trong lúc chờ, lỗi, kết quả muộn sau khi sửa/xóa và chặn demo. Phụ thuộc T010–T011. FR-004, FR-006, SC-003, SC-005.

## Pha 4 — US3 và US4, dashboard và demo

- [ ] T013 [US3] Tạo truy vấn biên kỳ, tổng hợp chính xác và kiểm thử ranh giới tại `<expense>/data/local/`. FR-007, SC-004.
- [ ] T014 [US3] Tạo dashboard, charts tương tác, trạng thái trống và điều hướng từ launcher hiện có tại `<expense>/ui/dashboard/`, `<expense>/ui/navigation/` và `app/src/main/java/com/example/myapplication/MainActivity.kt`. FR-007, SC-004.
- [ ] T015 [US4] Tạo simulator demo/debug với fixture hư cấu, đặt lại sổ demo và nối vào pipeline chung tại `app/src/debug/` và `<expense>/ui/settings/`. FR-008, SC-005.

## Pha 5 — Nghiệm thu

- [ ] T016 Chạy [quickstart.md](quickstart.md) trên Pixel 9 Emulator. Xác minh fixture từng nguồn, trạng thái quyền, CRUD và chế độ demo. FR-001–FR-008, SC-001, SC-003–SC-005.
- [ ] T017 Đo P95 với 100 giao dịch tổng hợp theo SC-002, kiểm tra payload mạng và backup. Ghi kết quả và danh sách nguồn đã xác minh vào hồ sơ nghiệm thu của feature. SC-002, SC-005.

## Mốc có thể trình diễn

Hoàn thành T008 để trình diễn ghi sổ tự động ngoại tuyến. Sau T012 có thể nghiệm thu ba tầng phân loại. T014 và T015 hoàn thiện dashboard và demo. Pha 5 phụ thuộc toàn bộ các pha trước.
