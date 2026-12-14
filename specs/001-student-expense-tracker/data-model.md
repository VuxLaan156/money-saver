# Mô hình dữ liệu

## Room trên Android

| Bảng | Trường chính và ràng buộc |
| --- | --- |
| `transactions` | `id` khóa chính; `ledger` (`LIVE` hoặc `DEMO`); `origin` (`NOTIFICATION`, `MANUAL` hoặc `SIMULATED`); `sourceId` nullable; `eventFingerprint` nullable; `direction` (`INCOME` hoặc `EXPENSE`); `amountVnd` Long > 0; `occurredAt` UTC epoch millis; `description` đã làm sạch; `merchantKey` nullable; `category`; `categorySource` (`INCOME`, `MEMORY`, `KEYWORD`, `AI`, `MANUAL` hoặc `UNCLASSIFIED`); `editVersion` ≥ 0. Index `(ledger, occurredAt)` cho lọc kỳ. |
| `processed_notification_events` | Khóa chính `(ledger, sourceId, eventFingerprint)`. Chỉ lưu fingerprint và phạm vi nguồn. Đánh dấu trong cùng transaction với lần ghi giao dịch đầu tiên. Xóa giao dịch riêng lẻ giữ dấu đã xử lý. Đặt lại demo xóa các dấu thuộc sổ demo trong cùng transaction. |
| `merchant_mappings` | Khóa chính `(ledger, merchantKey)`; `category` chỉ nhận danh mục chi đã xác định; `updatedAt` UTC epoch millis. Upsert khi sửa danh mục và có khóa đáng tin cậy. |
| `monthly_budgets` | Khóa chính `(ledger, yearMonth, category)`. Tháng dạng YYYY-MM theo giờ Việt Nam. Chỉ nhận danh mục chi đã xác định. `limitVnd` Long > 0. `alertLevel` lưu mức gần nhất (NORMAL, NEAR, REACHED, OVER). Tổng chi lấy từ transactions. Gỡ hạn mức xóa dòng tương ứng. Khi đặt lại demo, xóa cả hạn mức demo. |

`eventFingerprint` dựa trên định danh thông báo, thời điểm sự kiện gốc và các trường đã phân tích khi nguồn cung cấp đủ tín hiệu. Parser chuẩn hóa riêng từng nguồn và loại sự kiện mơ hồ thay vì suy đoán từ số dư. Với thông báo có thể bị Android cập nhật, fixture phải kiểm tra cả trường hợp phát lại và trường hợp nguồn tái sử dụng khóa cho hai sự kiện khác nhau. Nhập tay dùng khóa giao dịch mới và không tạo dấu đã xử lý.

## Trạng thái và tổng hợp

- Với thông báo trễ, lấy thời điểm giao dịch rõ ràng từ mẫu đã xác minh làm `occurredAt`, nếu thiếu dùng thời điểm nhận. Sửa ngày phải tính lại cả tháng cũ và mới.
- Giao dịch thu dùng `INCOME`. Giao dịch chi có danh mục cục bộ ở thời điểm ghi hoặc bắt đầu `UNCATEGORIZED`. AI chỉ được chuyển từ `UNCATEGORIZED` sang danh mục chi đã biết nếu `editVersion` còn khớp.
- Sửa thủ công tăng `editVersion` trong cùng lần ghi. Chuyển chiều phải đồng thời đổi nhóm Thu nhập hoặc sang danh mục chi hợp lệ.
- Tắt AI hoặc xóa bản ghi khiến kết quả đang chờ bị bỏ. Tăng số phiên cài đặt mỗi khi đổi chế độ AI để kết quả từ trước lần tắt vẫn bị bỏ sau khi bật lại. Trạng thái bật AI được lưu cục bộ, mặc định tắt, và nằm ngoài dữ liệu sổ demo.
- Tính tổng VND bằng phép cộng số nguyên có kiểm tra tràn. Tạo biên ngày/tháng từ `Asia/Ho_Chi_Minh`, chuyển sang UTC rồi lọc theo `[start, end)`. Chia cơ cấu theo danh mục chi và tính chênh lệch từ tổng thu trừ tổng chi.
- Dùng schema export và migration Room khi phát hành schema mới. Exclude cơ sở dữ liệu, dấu xử lý, quy tắc cá nhân và cài đặt AI khỏi backup hoặc chuyển dữ liệu tự động.
