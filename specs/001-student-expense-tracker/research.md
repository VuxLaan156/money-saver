# Quyết định thiết kế

| Chủ đề | Quyết định và lý do |
| --- | --- |
| Thứ tự phân loại | Dùng quy tắc cá nhân trước từ khóa, theo luồng chi tiết trong tài liệu nguồn. Cách này bảo toàn lựa chọn người dùng khi có xung đột. |
| Nền Android | Tái sử dụng module `:app`, namespace và application ID. Dùng package con `expense` cho các lớp mới. Compose đã được bật, còn launcher cũ dùng XML. |
| DI và biểu đồ | Chọn Hilt và Vico trong các phương án của tài liệu để có một phương án DI và một thư viện biểu đồ cho kế hoạch. Chốt phiên bản tương thích với AGP/Kotlin và SDK khi kiểm tra baseline. |
| Nguồn thông báo | Các ngân hàng và ví mục tiêu cần bảng kiểm xác minh package, mẫu thu/chi và kiểu thông báo không giao dịch. Fixture tổng hợp bổ sung các biến thể dấu phân cách hàng nghìn, nội dung có số dư, thương hiệu có dấu và giao dịch đồng số tiền. |
| Hiệu năng | Dùng từ điển chuẩn hóa chạy cục bộ. Mục tiêu dưới 1 ms cho dò từ khóa trong mô tả nguồn được giữ như chỉ số tham khảo khi profiling. SC-002 đo độ trễ mà người dùng quan sát được, gồm cả parser, ghi sổ và giao diện. |
| AI và lưu trữ backend | Chọn Gemini Flash làm provider đầu tiên, mock khi kiểm thử. Backend phân loại không trạng thái vì các bảng nghiệp vụ đều ở Room. Hoãn PostgreSQL/SQLAlchemy đến khi có nhu cầu lưu trạng thái rõ ràng. |
| Mặc định của AI | AI tắt mặc định. Làm sạch theo hướng chỉ lấy cụm mô tả cần thiết. Khi phần an toàn không xác định được, giữ Chưa phân loại để người dùng sửa. |
| Demo | Đặt công cụ mô phỏng trong bản demo/debug. Dùng namespace dữ liệu riêng nhưng chung parser và repository, tránh yêu cầu cấp quyền và tạo giao dịch thật. |
| Kết nối | Chuyển tiền diễn ra bên ngoài Money Saver. Duy trì xử lý cục bộ cho thông báo đã nhận, xem sổ, ngân sách và nhập tiền mặt. Chế độ máy bay kiểm tra bằng dữ liệu mô phỏng. |
| Hạn mức | Chọn ngưỡng sớm 80% để người dùng còn 20% ngân sách điều chỉnh. Mỗi tháng đặt độc lập để phù hợp các tháng có học phí hoặc khoản chi bất thường. |
| Mục tiêu thị trường | Các ước tính PAM/SAM/SOM là bối cảnh trong tài liệu nguồn. Phạm vi nghiệm thu tập trung vào luồng ghi nhận, phân loại và tổng hợp giao dịch. |
