# Đặc tả tính năng — Student Expense Tracker

**Mã tính năng** `001-student-expense-tracker`  
**Cập nhật** 2026-12-14
**Trạng thái** Bản thảo sẵn sàng lập trình  
**Nguồn** `project-overview-architecture.md`

Sinh viên tại Việt Nam có thể theo dõi các khoản thu chi nhỏ phát sinh qua ngân hàng, VietQR và ví điện tử mà không phải nhập lại từng giao dịch. Ứng dụng tự ghi nhận từ thông báo được hỗ trợ và giúp người dùng xem tiền đã chi theo danh mục.

## User stories và nghiệm thu

### US1 · P1 — Tự động ghi nhận giao dịch

Là sinh viên, tôi muốn thấy giao dịch xuất hiện trong sổ sau khi nhận thông báo để không phải nhập lại.

1. Khi đã cấp quyền và nhận thông báo chi hợp lệ 45.000 ₫, sổ hiện đúng một giao dịch chi 45.000 ₫ với mô tả đã làm sạch. Phát lại cùng sự kiện vẫn chỉ có một giao dịch.
2. Khi nhận thông báo thu hợp lệ, giao dịch được ghi đúng chiều và số tiền. Một thông báo chỉ nêu số dư, OTP, quảng cáo, có số tiền mơ hồ hoặc đến từ nguồn ngoài danh sách hỗ trợ không tạo bản ghi.
3. Khi quyền chưa được cấp hoặc bị thu hồi, màn hình cài đặt hiển thị trạng thái và lối mở cài đặt Android. Sổ hiện có và nhập thủ công vẫn dùng được.
4. Nếu kết nối mất sau khi điện thoại đã nhận thông báo hợp lệ, ứng dụng vẫn lưu giao dịch và phân loại cục bộ. Khi chưa nhận được thông báo, sổ chỉ hiển thị dữ liệu đã có. Người dùng vẫn có thể ghi tiền mặt và xem ngân sách.

### US2 · P1 — Phân loại và học từ lần sửa

Là sinh viên, tôi muốn ứng dụng ghi nhớ danh mục tôi đã chọn để lần sau cùng người bán được xếp đúng.

1. Khi quy tắc cá nhân và từ khóa cho hai danh mục khác nhau, ứng dụng dùng quy tắc cá nhân. Khi chưa có quy tắc cá nhân, từ khóa Việt hoặc tên thương hiệu có thể xác định danh mục.
2. Khi hai bước cục bộ không có kết quả, ứng dụng chỉ dùng phân loại trực tuyến nếu người dùng đã bật và mô tả có thể làm sạch an toàn. Nếu dịch vụ lỗi, hết thời gian chờ hoặc trả kết quả không dùng được, giao dịch vẫn có thể sửa với trạng thái Chưa phân loại.
3. Khi người dùng sửa danh mục chi, lựa chọn được áp dụng ngay. Với khóa người bán đủ tin cậy, lần phát sinh sau dùng danh mục đã học. Phản hồi trực tuyến đến sau lần sửa không thay đổi danh mục.
4. Khi thêm hoặc sửa thủ công, người dùng có thể lưu giao dịch thu/chi với số tiền VND hợp lệ. Khi xóa một giao dịch, sổ và tổng tiền của kỳ cập nhật.

### US3 · P2 — Xem xu hướng và cơ cấu chi tiêu

Là sinh viên, tôi muốn xem thu chi theo ngày và tháng để nhận ra tiền tập trung vào những khoản nào.

1. Khi chọn ngày hoặc tháng, màn hình hiển thị tổng thu, tổng chi, chênh lệch thu chi và biểu đồ theo danh mục chi và thời gian. Khi chạm một danh mục, người dùng thấy các khoản chi tương ứng.
2. Khi còn khoản chi chưa phân loại, khoản đó vẫn có mặt trong tổng chi và có nhóm riêng trên biểu đồ. Kỳ không có dữ liệu hiển thị trạng thái trống và tổng bằng 0.
3. Giao dịch lúc 00:00 đầu kỳ thuộc kỳ mới theo múi giờ Việt Nam. Công thức chênh lệch trong kỳ là tổng thu trừ tổng chi.

### US4 · P2 — Trình diễn trên trình giả lập

Là người kiểm thử, tôi muốn tạo thông báo mẫu từ màn hình cài đặt để kiểm tra luồng xử lý mà không cần tài khoản ngân hàng.

1. Trên bản demo, người dùng có thể chạy mẫu thu, chi và mẫu không hợp lệ khi chưa cấp quyền đọc thông báo. Mẫu hợp lệ hiển thị trong sổ demo và cập nhật biểu đồ demo.
2. Mẫu không hợp lệ không tạo giao dịch. Thoát demo trả về sổ thật, và dữ liệu demo không được gửi đến dịch vụ AI.

### US5 · P1 — Đặt hạn mức chi theo danh mục và nhận cảnh báo

Là sinh viên, tôi muốn đặt riêng tiền ăn, đi lại và các khoản khác cho từng tháng để biết khi nào cần điều chỉnh chi tiêu.

1. Tôi đặt hạn mức Ăn uống tháng 12 là 1.000.000 ₫ và Di chuyển là 300.000 ₫. Mỗi mục hiển thị số đã chi, hạn mức và số còn lại hoặc số vượt. Tôi có thể sửa hoặc gỡ từng hạn mức.
2. Khi tiền ăn đạt 800.000 ₫, tôi thấy cảnh báo “Sắp chạm hạn mức” và còn 200.000 ₫. Đúng 1.000.000 ₫ là “Đã chạm hạn mức”. Ở 1.050.000 ₫, ứng dụng báo “Vượt hạn mức” 50.000 ₫. Hạn mức Di chuyển được tính riêng.
3. Khi tôi chuyển một khoản chi sang danh mục khác, cả hai mục cập nhật ngay. Nếu sửa hoặc xóa khiến tổng giảm, cảnh báo cũ được hạ mức hoặc gỡ.
4. Khi sang tháng 1, tôi thấy tổng chi của tháng mới và có thể đặt hạn mức khác. Xem lại tháng 12 vẫn thấy hạn mức và tổng chi tháng 12.

## Quy tắc ngân sách

| Mã | Quy tắc |
| --- | --- |
| BR-09 | Mỗi sổ, tháng và danh mục chi có tối đa một hạn mức VND nguyên dương. Cho phép đặt cho tháng hiện tại và tháng tương lai. Tháng mới mặc định chưa đặt, không chuyển phần dư hoặc phần vượt. |
| BR-10 | Chỉ cộng khoản chi thuộc đúng tháng và danh mục theo giờ Việt Nam. Khoản thu không bù trừ chi. Khoản Chưa phân loại chỉ tính vào tổng chi chung cho tới khi được gán danh mục. |
| BR-11 | So sánh số tiền chính xác trước khi làm tròn tỷ lệ hiển thị. Dưới 80% là bình thường, từ 80% đến dưới 100% là sắp chạm, đúng 100% là đã chạm, trên 100% là vượt. Mục chưa đặt hạn mức không phát cảnh báo. |
| BR-12 | Hiển thị trạng thái trong ứng dụng. Nếu được phép, gửi thông báo Android khi mục trong tháng hiện tại tăng lên mức cảnh báo mới. Nếu nhảy qua nhiều mức, chỉ báo mức cao nhất. Cùng mức không báo lặp. Khi giảm rồi tăng trở lại, cho phép báo lại. Chỉ cập nhật giao diện với kỳ cũ và sổ demo. |

## Yêu cầu chức năng

| ID | Yêu cầu |
| --- | --- |
| FR-001 | Hiển thị trạng thái quyền đọc thông báo và chỉ tiếp nhận sự kiện mới từ các nguồn đã xác minh khi có quyền. |
| FR-002 | Xác định chiều thu/chi, số tiền VND nguyên dương, thời điểm giao dịch (dùng thời điểm nhận nếu thiếu) và mô tả đã làm sạch. Bỏ qua mẫu mơ hồ hoặc không có giao dịch. |
| FR-003 | Lưu giao dịch trích xuất từ thông báo đã nhận mà không phụ thuộc kết nối AI. Khử trùng lặp khi phát lại, kể cả sau khi khởi động lại. Hai sự kiện riêng có cùng số tiền và mô tả vẫn là hai giao dịch. |
| FR-004 | Với khoản chi, phân loại theo quy tắc cá nhân → từ khóa → AI tùy chọn → Chưa phân loại. Danh mục gồm Ăn uống, Di chuyển, Mua sắm, Học tập, Tiện ích, Khác và Chưa phân loại. Khoản thu dùng nhóm Thu nhập. |
| FR-005 | Hỗ trợ thêm, sửa, xóa và lưu quy tắc cá nhân khi người dùng sửa danh mục của giao dịch chi có khóa người bán đáng tin cậy. Bảo toàn sửa đổi khi phản hồi đến muộn. |
| FR-006 | Phân loại trực tuyến mặc định tắt, chỉ gửi mô tả đã làm sạch sau khi được bật. Bỏ qua gọi AI nếu không đủ dữ liệu an toàn. Tắt cài đặt dừng lần gửi mới và vô hiệu hóa kết quả đang chờ. |
| FR-007 | Hiển thị sổ, tổng, cơ cấu chi và xu hướng của kỳ. Tính tất cả số liệu từ sổ cục bộ và dùng múi giờ `Asia/Ho_Chi_Minh`. |
| FR-008 | Có trình mô phỏng với giao dịch tổng hợp, sổ demo riêng và luồng xử lý chung. Demo hoạt động ngoại tuyến và có thể đặt lại. |
| FR-009 | Cho phép đặt, xem, sửa và gỡ hạn mức riêng theo tháng cho từng danh mục chi đã xác định, gồm cả Khác. Từ chối giá trị rỗng, bằng 0, âm hoặc lẻ đồng khi lưu. Gỡ hạn mức giữ nguyên giao dịch. |
| FR-010 | Hiển thị tiến độ, số còn lại hoặc vượt và cảnh báo theo BR-09 đến BR-12. Tính lại khi thay đổi hạn mức, thêm, sửa, xóa, phân loại lại giao dịch hoặc đổi tháng. Quyền gửi cảnh báo độc lập với quyền đọc thông báo ngân hàng. |

## Đối tượng nghiệp vụ

- **Giao dịch** có chiều thu/chi, số tiền VND, thời điểm, mô tả đã làm sạch, danh mục và nguồn ghi nhận.
- **Quy tắc cá nhân** ghi nhớ một danh mục chi từ lần sửa gần nhất cho khóa người bán đủ tin cậy.
- **Nguồn hỗ trợ** định danh ứng dụng gửi, mẫu thông báo đã xác minh và trạng thái hỗ trợ.
- **Hạn mức tháng** gắn một số tiền tối đa với một danh mục chi trong tháng đã chọn.

## Điều kiện thành công

| ID | Chỉ số nghiệm thu đề xuất |
| --- | --- |
| SC-001 | 100% mẫu thu/chi hợp lệ trong tập nghiệm thu được trích đúng số tiền và chiều. 100% mẫu ngoài nguồn, mơ hồ hoặc không phải giao dịch bị bỏ qua. Mỗi nguồn công bố hỗ trợ có fixture dương và âm. |
| SC-002 | P95 ≤ 2 giây từ lúc nhận callback hoặc chạy mẫu demo đến lúc giao dịch xuất hiện trong sổ khi ứng dụng đang mở, ở chế độ máy bay trên Pixel 9 Emulator với 100 mẫu hợp lệ. |
| SC-003 | 100% tình huống kiểm thử mục đã học, phát lại và AI phản hồi sau chỉnh sửa giữ đúng danh mục và số lượng bản ghi. |
| SC-004 | Tổng thu, tổng chi, cơ cấu chi và chênh lệch khớp chính xác với bộ dữ liệu chuẩn, gồm giao dịch ở ranh giới ngày/tháng. |
| SC-005 | 100% request ghi nhận tại API giả lập chỉ chứa mô tả đã làm sạch, và số request bằng 0 khi AI bị tắt, nội dung không làm sạch được hoặc đang ở chế độ demo. |
| SC-006 | Tất cả ca A8–A11 phải đúng số tiền, mức cảnh báo và số lần gửi. Không phát thông báo trùng sau khi mở lại ứng dụng hoặc phát lại sự kiện. |

## Phạm vi và giả định

- Nguồn mục tiêu MVP gồm Vietcombank, Techcombank, MB Bank, BIDV và MoMo. Chỉ bật nguồn đã xác minh định danh ứng dụng và mẫu thông báo. ZaloPay là ví dụ về thị trường trong tài liệu nguồn.
- Dùng tiếng Việt và VND. Chênh lệch trên dashboard là kết quả thu trừ chi trong kỳ, độc lập với số dư tại ngân hàng.
- Money Saver chỉ ghi sổ. Người dùng chuyển tiền trong ứng dụng ngân hàng hoặc ví. Nếu nguồn gửi thông báo trễ, Money Saver xử lý khi nhận được và dùng thời điểm giao dịch khi xác định được, nếu thiếu thì dùng thời điểm nhận. Không tự suy đoán giao dịch bị bỏ lỡ. Đồng bộ nhiều thiết bị và truy vấn lịch sử tài khoản nằm ngoài MVP.
- Chế độ demo dùng mẫu hư cấu. Các mẫu từ mô tả kiến trúc là ví dụ nghiệp vụ, không phải thông báo thực cần thu thập hoặc phát lại.
