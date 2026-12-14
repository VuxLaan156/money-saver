# Kế hoạch triển khai — Student Expense Tracker

**Đặc tả** [spec.md](spec.md) · [Nghiên cứu](research.md)  
**Thiết kế** [Mô hình dữ liệu](data-model.md) · [Hợp đồng API](contracts/classify.openapi.json) · [Kịch bản nghiệm thu](quickstart.md)

## Bối cảnh kỹ thuật

Workspace có module `:app` Kotlin, `minSdk 24`, `targetSdk 36`, đã bật Compose và có Material 3. Launcher hiện mở GridView khóa học. MVP dùng cấu hình Gradle, namespace `com.example.myapplication` và application ID hiện có, với tính năng mới dưới `expense/`. Đổi launcher sang dashboard của tính năng khi tích hợp MVP. Khôi phục Gradle Wrapper executable/JAR nếu thiếu trước khi lấy baseline. Dùng SDK, JDK và phiên bản plugin đã khai báo trong workspace.

- Android dùng Compose, Material 3, MVVM, Coroutines/StateFlow, Room, Retrofit với Kotlinx Serialization, Hilt và Vico. ViewModel nhận domain model, quan sát sổ qua repository và không tự gọi API.
- Backend mới dưới `backend/`, dùng FastAPI, Pydantic và cổng kết nối Gemini Flash do máy chủ cấu hình. `POST /v1/classify` trả danh mục theo JSON Schema. PostgreSQL/SQLAlchemy được xem xét khi có nhu cầu lưu trạng thái máy chủ đã xác định.
- Xác minh bằng unit test Kotlin/JUnit, instrumented test Room và Compose, pytest với nhà cung cấp AI giả, kiểm thử contract và nghiệm thu trên Pixel 9 Emulator. Việc xác nhận nguồn ngân hàng thật cần mẫu đã ẩn danh và thiết bị được phép.

## Kiểm tra constitution

| Nguyên tắc | Thiết kế đáp ứng |
| --- | --- |
| Dữ liệu thuộc về người dùng | Allowlist trước khi đọc payload, lưu mô tả đã làm sạch, loại sổ khỏi Android backup và gửi payload tối thiểu qua HTTPS khi bật AI. |
| Ghi ngoại tuyến | Lưu Room trước khi gọi mạng, unique index chống phát lại, cập nhật AI có điều kiện và không gửi lại tự động khi mạng trở lại. |
| Số liệu truy về sổ | Room cung cấp dữ liệu tổng hợp theo kỳ. Demo dùng cùng truy vấn trên tập dữ liệu riêng. |
| Kiểm thử toàn luồng | Fixture theo nguồn, ma trận FR/SC trong [tasks.md](tasks.md) và kịch bản nghiệm thu có kết quả dự kiến. |

## Kiến trúc và luồng dữ liệu

```text
app/src/main/java/com/example/myapplication/expense/
  data/{local,remote,repository,service}/
  domain/{model,usecase}/
  ui/{dashboard,transaction,settings,navigation}/
  di/
app/src/test/java/com/example/myapplication/expense/
app/src/androidTest/java/com/example/myapplication/expense/
backend/app/
backend/tests/
```

1. `BankNotificationService` nhận callback. Kiểm tra package theo allowlist và trạng thái quyền trước khi chuyển phần nội dung cần thiết vào parser theo nguồn. Chế độ demo tạo envelope tổng hợp tại chỗ, đưa vào cùng bộ xử lý với nguồn và chế độ được gắn rõ ràng.
2. Parser trả về chiều, số tiền, thời điểm ghi nhận, khóa sự kiện và mô tả đã làm sạch. Chỉ tạo khóa người bán khi khớp định danh cửa hàng/đối tác đủ tin cậy. Loại phần số dư, tài khoản, số điện thoại, tham chiếu, thông tin định danh và không giữ payload gốc.
3. Repository kiểm tra quy tắc cá nhân trước, rồi đối chiếu từ khóa đã chuẩn hóa. Lưu giao dịch và kết quả cục bộ nguyên tử. Chỉ bản ghi mới, thật, là khoản chi chưa có danh mục, đang bật AI và có mô tả an toàn mới được đưa vào hàng chờ giới hạn. Dữ liệu đã lưu vẫn hiện nếu tiến trình dừng trước khi gọi AI.
4. Retrofit gọi FastAPI với timeout toàn tuyến đề xuất 5 giây. Backend xác thực payload, giới hạn lưu lượng và kích thước, chuyển mô tả như dữ liệu đầu vào cho Gemini, kiểm tra danh mục trả về theo enum. Lỗi hoặc danh mục không xác định giữ Chưa phân loại. Trước lúc gửi và lúc áp dụng kết quả, kiểm tra AI vẫn bật và cùng phiên cài đặt. Chỉ cập nhật nếu bản ghi vẫn tồn tại, chưa phân loại và phiên bản chỉnh sửa còn khớp.
5. Room phát Flow cho sổ, dashboard và bộ lọc. Sửa danh mục thủ công và cập nhật quy tắc cá nhân trong một transaction. Tổng hợp bằng cửa sổ `[start, end)` theo múi giờ Việt Nam.
6. Màn hình Ngân sách cho chọn tháng và chỉnh hạn mức từng danh mục. Trong cùng transaction Room với thay đổi sổ hoặc hạn mức, tính lại các cặp tháng và danh mục bị ảnh hưởng, gồm cả giá trị cũ và mới. So sánh bằng số nguyên tránh tràn. Dùng trạng thái đã lưu để chỉ tạo cảnh báo khi tăng mức theo BR-12. Khi đổi tháng hoặc mở lại, đồng bộ hiển thị từ Room.
7. Dùng một thông báo Android cho mỗi danh mục và tháng hiện tại. Thay thế thông báo khi tăng mức, cập nhật im lặng hoặc thu hồi khi giảm, gỡ hạn mức hay sang tháng. Kiểm tra lại trạng thái trước khi gửi. Khi người dùng từ chối quyền gửi, vẫn hiển thị cảnh báo trên dashboard. Hạn mức và tổng chi chỉ xử lý trên thiết bị.

## Mốc triển khai

1. **Nền tảng** — kiểm tra baseline Gradle, cấu trúc feature, Room và bộ fixture.
2. **Thu chi cục bộ** — luồng quyền, parser theo nguồn, chống trùng, nhập/sửa/xóa, phân loại hai tầng cục bộ.
3. **Phân loại trực tuyến** — backend, hợp đồng JSON, lựa chọn bật/tắt, xử lý lỗi và phản hồi muộn.
4. **Dashboard và demo** — xu hướng, cơ cấu, điều hướng và demo ngoại tuyến.
5. **Ngân sách** — đặt hạn mức theo tháng, theo dõi tiến độ và cảnh báo trên thiết bị.
6. **Nghiệm thu** — chạy ma trận nguồn và ngân sách, đo SC-002 và kiểm tra rò rỉ dữ liệu.
