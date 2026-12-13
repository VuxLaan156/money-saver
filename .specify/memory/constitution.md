# Student Expense Tracker Constitution

## I. Giao dịch thuộc về người dùng

Chỉ đọc thông báo từ nguồn tài chính được hỗ trợ sau khi người dùng cấp quyền. Loại thông tin định danh, số dư và dữ liệu thừa ngay khi trích xuất. Sổ giao dịch và quy tắc học từ người dùng nằm trên thiết bị, ngoài phạm vi sao lưu đám mây. Chỉ gửi mô tả đã làm sạch khi người dùng bật phân loại trực tuyến. API và nhà cung cấp AI không được nhận số tiền, nội dung thông báo gốc hoặc định danh người dùng. Không ghi nội dung giao dịch vào log ứng dụng, máy chủ hoặc số liệu vận hành.

## II. Ghi nhận ngoại tuyến và có thể sửa

Lưu giao dịch hợp lệ ngay cả khi mất mạng hoặc dịch vụ phân loại lỗi. Chỉnh sửa thủ công có quyền ưu tiên cao nhất. Khi nguồn phát lại cùng một sự kiện, ứng dụng chỉ lưu một bản ghi. Phản hồi đến muộn không được ghi đè lựa chọn của người dùng.

## III. Mọi số liệu đều truy được về sổ giao dịch

Số tiền VND dùng số nguyên, lưu chiều thu/chi riêng và tính tổng từ các giao dịch đã lưu. Giao dịch chưa phân loại vẫn đóng góp vào tổng thu/chi. Demo dùng dữ liệu hư cấu trong sổ riêng và chạy qua cùng luồng trích xuất, phân loại và tổng hợp.

## IV. Kiểm thử từ thông báo đến giao diện

Mỗi nguồn được công bố hỗ trợ phải có fixture tổng hợp cho giao dịch thu, chi và thông báo bị bỏ qua. Kiểm thử phải bao phủ mất quyền, phát lại, ngoại tuyến, sửa đồng thời với phản hồi AI, ranh giới kỳ và tính chính xác của tổng tiền. Mỗi user story phải có kịch bản nghiệm thu chạy được độc lập.

## Quản trị

Mọi thay đổi đi qua đặc tả, kế hoạch và đối chiếu yêu cầu với kiểm thử. Cập nhật constitution kèm lý do và kiểm tra tác động lên đặc tả đang dùng. Tăng major khi đổi nguyên tắc, minor khi thêm nguyên tắc và patch khi chỉnh câu chữ.

**Phiên bản** 1.0.0 · **Ban hành** 2026-12-13
