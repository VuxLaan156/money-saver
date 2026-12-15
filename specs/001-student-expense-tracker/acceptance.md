# Money Saver · Review tích hợp ngày 15/12/2026

Nhánh local `codex/money-saver-review` kế thừa cả sáu nhánh tính năng. Điểm nghiệm thu 80/100 tính theo 16 trong 20 task, mỗi task 5 điểm. Bốn task chưa đủ bằng chứng nhận 0 điểm dù đã có mã nguồn.

| Nhánh | Kết quả review và kiểm chứng |
| --- | --- |
| main · eb9be5f | Có đặc tả và app mẫu. Cả 6 commit tính năng nằm sau main. |
| feat/01 · 96e494c | T001–T004. Đồng bộ Compose BOM 2025.05.01 để sửa lỗi FlowRow khi mở trình nhập liệu. Build thành công, xuất schema Room v2 và kiểm tra 27 mẫu của 5 nguồn. |
| feat/02 · 00b81cb | T005, T006, T008. Sửa parser ký hiệu đ, tránh nhận nhầm phần cuối VND là nhãn ND và sửa kiểu trả về của test chống trùng. Kiểm tra phát lại đồng thời, sau khi mở lại Room và sau khi xóa. Giao diện hoạt động khi chưa cấp quyền. |
| feat/03 · e988997 | T009–T011. Kiểm tra ưu tiên quy tắc cá nhân, thêm/sửa/xóa, từ chối số lẻ, hợp đồng API và giới hạn kích thước lúc đọc request. Bổ sung quyền Internet và cấu hình Gradle `moneySaver.classifyUrl` cho địa chỉ HTTPS kết thúc bằng dấu /. |
| feat/04 · dd2d795 | T013–T015. Kiểm tra biên kỳ, tổng chưa phân loại, demo thu/chi, mẫu lỗi, đặt lại và thoát. Sửa điều hướng để giữ kỳ khi lọc danh mục và xóa được bộ lọc. |
| feat/05 · 4e1c252 | T018–T019. Thử migration từ cấu trúc v1 dựng lại, giữ quy tắc cũ và thêm hạn mức. Kiểm tra đặt, sửa, gỡ hạn mức trong Compose. Bổ sung nút xin quyền gửi cảnh báo. |
| feat/06 · 211fc60 | T017. Bổ sung kiểm thử trên Room lưu đĩa, mở lại cơ sở dữ liệu, thông báo đến trễ qua tháng, luồng giao diện và đo độ trễ. |

## Kết quả chạy

- Gradle 9.3.1, JDK 25.0.2, compile SDK 36.1. Chạy `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:connectedDebugAndroidTest --continue`. Qua 25 kiểm thử JVM và 7 kiểm thử Android, gồm hai bài mẫu của dự án.
- Pixel_9 AVD, Android 16, debug, chế độ máy bay. A7 đo 100 sự kiện riêng từ khi vào pipeline đến lúc truy vấn Flow thấy bản ghi. Phần tử thứ 95 sau khi sắp xếp là **8 ms** so với ngưỡng 2.000 ms. Phép đo kết thúc ở Room, chưa đo thời gian vẽ khung hình.
- `python -m pytest backend/tests -q` qua 7 kiểm thử với provider giả. Kiểm thử Retrofit chặn request tại OkHttp, xác nhận JSON chỉ có description đã làm sạch. Kiểm thử AI bao phủ timeout, mất mạng, phản hồi muộn, tắt rồi bật lại, dữ liệu demo và mô tả chứa email hoặc số tiền.
- Manifest debug đóng gói có allowBackup=false. Kiểm tra hai tệp quy tắc sao lưu loại database và expense_settings.xml khỏi sao lưu và chuyển thiết bị.

## Phần còn mở

- **T007 và T016**. Vietcombank, Techcombank, MB Bank, BIDV và MoMo đã qua mẫu tổng hợp. Chưa có nguồn được xác minh trên thiết bị thật. Listener chỉ nhận nguồn đã xác minh nên hiện cả năm nguồn đều tắt trong sổ thật. Còn kiểm tra A2 với cấp và thu hồi quyền cùng mẫu đã ẩn danh từ từng ứng dụng.
- **T012**. Cần xác nhận luồng Android đến máy chủ HTTPS thực và Gemini. Địa chỉ mặc định api.moneysaver.local là cấu hình mẫu. Các kiểm thử hiện dùng provider giả và interceptor.
- **T020**. Đã qua kiểm thử các ngưỡng, chuyển danh mục, xóa, demo và giao dịch trễ. Còn kiểm tra gửi và thu hồi thông báo hệ thống khi thay đổi quyền, cập nhật đồng thời và sang tháng.
