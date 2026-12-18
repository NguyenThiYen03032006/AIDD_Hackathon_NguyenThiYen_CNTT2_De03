# PLAN.md — Kế hoạch triển khai FitSlot Booking

Kế hoạch thực hiện theo từng giai đoạn nhỏ, kiểm chứng độc lập sau mỗi giai đoạn trước khi chuyển tiếp.
**Điều kiện tiên quyết:** Thực hiện tuần tự theo từng giai đoạn bám sát [SPEC.md](./SPEC.md) và kiểm chứng đầy đủ sau mỗi giai đoạn trước khi chuyển tiếp.

---

## Giai đoạn 1: Mục 4.1 — Sorting, Class Type Filter, Check-in

### Nhiệm vụ 1.1: Sửa logic sắp xếp và bổ sung lọc loại lớp trên `GET /api/bookings`
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/repository/BookingRepository.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/exception/GlobalExceptionHandler.java` (bổ sung xử lý lỗi tham số sai kiểu/thiếu tham số nếu cần)
- **Mục tiêu:**
  - Thay `findAllByOrderByStartTimeAscSessionDateAsc()` bằng `findAllByOrderBySessionDateAscStartTimeAscIdAsc()`.
  - Thêm lọc tùy chọn theo loại lớp (`ClassCategory`) kết hợp được với lọc `status`, trả `400` nếu giá trị enum không hợp lệ.
  - Bổ sung kiểm tra độ dài `memberName <= 100` ở `createBooking` (tránh lỗi SQL 500).
- **Điều kiện hoàn thành:**
  - `GET /api/bookings` không truyền tham số vẫn hoạt động tương thích ngược, danh sách xếp đúng theo `sessionDate` → `startTime` → `id`.
  - Lọc riêng hoặc kết hợp `status` và loại lớp trả đúng kết quả; giá trị sai trả HTTP `400` dạng `{"error": "..."}`.
- **Test cần chạy:**
  - Unit/Integration test cho `listBookings` (thứ tự ngày/giờ/id, lọc `status`, lọc `category`, lọc kết hợp, enum sai `400`).
  - Chạy `./gradlew test` và thử trực tiếp `GET /api/bookings` (không param, có param đúng, có param sai).
- **Rủi ro ảnh hưởng chức năng cũ:**
  - `GET /api/bookings` là API chính của bảng danh sách trên `App.jsx`: nếu đổi tên/kiểu param `status` hoặc đổi key JSON `"bookings"`, frontend hiện tại sẽ lỗi. Giữ nguyên param `status` và cấu trúc JSON cũ.

### Nhiệm vụ 1.2: Triển khai chức năng Check-in
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/config/CorsConfig.java` (nếu dùng `PATCH`, cần thêm `"PATCH"` vào `allowedMethods`)
- **Mục tiêu:**
  - Thêm API check-in theo `id` (chốt method/URL từ `SPEC.md`).
  - Validate: không tồn tại → `404`; không ở `BOOKED` → `409`; `sessionDate != getToday()` → `409`; hợp lệ → cập nhật `CHECKED_IN`.
- **Điều kiện hoàn thành:**
  - Check-in đúng ngày với booking `BOOKED` chuyển trạng thái sang `CHECKED_IN` và lưu DB.
  - Các ca lỗi trả đúng mã `404` / `409` với thông điệp rõ ràng.
- **Test cần chạy:**
  - Unit/Integration test & chạy thật trên dữ liệu mẫu: `#1` (`2026-12-22`, `BOOKED`) thành công; `#2` (khác ngày) `409`; `#11` (đã `CHECKED_IN`) `409`; `#6` (`CANCELLED`) `409`; `9999` `404`.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - `ACTIVE_STATUSES` gồm `BOOKED` và `CHECKED_IN`, nên sau khi check-in, slot đó vẫn phải chặn trùng lịch HLV khi đặt/đổi lịch mới.

---

## Giai đoạn 2: Mục 4.2 — Reschedule, Fee Calculation, History

### Nhiệm vụ 2.1: Tạo model/bảng lịch sử đổi lịch và DTO đổi lịch
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/model/RescheduleLog.java` (tạo mới)
  - `fitslot-booking/backend/src/main/java/com/fitslot/repository/RescheduleLogRepository.java` (tạo mới)
  - `fitslot-booking/backend/src/main/java/com/fitslot/dto/RescheduleBookingRequest.java` (tạo mới)
  - `fitslot-booking/database/init.sql` *(cân nhắc đồng bộ DDL bảng lịch sử nếu được phép sửa schema init)*
- **Mục tiêu:**
  - Định nghĩa entity lưu lịch sử đổi lịch (`bookingId`, `oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `createdAt`) và DTO đầu vào đổi lịch.
- **Điều kiện hoàn thành:**
  - Ứng dụng khởi động thành công, Hibernate (`ddl-auto=update`) tạo/ánh xạ bảng không lỗi.
- **Test cần chạy:**
  - `./gradlew test` kiểm tra context load và repository query `findByBookingIdOrderByIdAsc`.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - `init.sql` có lệnh `DROP DATABASE` sẽ xóa bảng tự tạo nếu người dùng chạy lại script reset DB; cần lưu ý đồng bộ hoặc ghi rõ trong hướng dẫn chạy DB.

### Nhiệm vụ 2.2: Triển khai nghiệp vụ Đổi lịch, Tính phí và Xem lịch sử
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/repository/BookingRepository.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java`
- **Mục tiêu:**
  - Implement hàm đổi lịch `@Transactional`: validate tồn tại (`404`), trạng thái `BOOKED` (`409`), chưa tới ngày tập (`sessionDate > TODAY`, `409`), số lần đổi `< 2` (`409`), `newDate > TODAY` và `newDate <= sessionDate cũ + 7 ngày` (`400`), `newStartTime` hợp lệ (phút `00`/`30`, khung `06:00–22:00` theo thời lượng trainer) và không trùng ngày/giờ cũ (`400`), kiểm tra trùng giờ HLV chỉ xét `ACTIVE_STATUSES` (`BOOKED`, `CHECKED_IN`) và loại trừ chính `booking.id` (`409`).
  - Tính phí theo khung giờ mới (`< 12:00`: 10%, `12:00–16:59`: 20%, `>= 17:00`: 30%), làm tròn đến `1.000` VNĐ với `500` làm tròn lên (`RoundingMode.HALF_UP` theo hàng nghìn, tuyệt đối không chia số nguyên trước khi làm tròn).
  - Cập nhật `rescheduleCount`, `rescheduleFee`, lưu `RescheduleLog`, và mở API xem chi tiết/lịch sử đổi lịch.
- **Điều kiện hoàn thành:**
  - Đổi lịch thành công cập nhật đúng `Booking`, tạo bản ghi `RescheduleLog`, trả về đúng số phí và lịch sử.
  - Toàn bộ ca biên (đổi lần 3, buổi hôm nay, nối tiếp đúng giờ kết thúc, làm tròn phí, đè lên slot đã `CANCELLED`, sai định dạng ngày/giờ) pass 100%.
- **Test cần chạy:**
  - Unit/Integration test cho đủ các ca trong mục 10.2 của `SPEC.md`.
  - `./gradlew test` + chạy thật API và ghi lại bằng chứng cho `submission.md` mục 3.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Thay đổi constructor `BookingService` (inject thêm `RescheduleLogRepository`) có thể làm vỡ các test khởi tạo thủ công `BookingService` nếu có.
  - Nếu đổi lịch xong mà quên dùng `ACTIVE_STATUSES` khi check trùng, buổi đã `CANCELLED` sẽ chặn nhầm lịch mới.

---

## Giai đoạn 3: Mục 4.3 — Cancellation, No-show, Monthly Report

### Nhiệm vụ 3.1: Triển khai Hủy buổi và Tính hoàn tiền
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/dto/CancelBookingRequest.java` (tạo mới)
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java`
- **Mục tiêu:**
  - Mở API hủy buổi: validate tồn tại (`404`), `cancelledBy` chỉ nhận `MEMBER` hoặc `GYM` (sai → `400`), trạng thái hiện tại là `BOOKED` (`409`).
  - Tính `cancelFee`, `refundAmount` đúng công thức đề bài (`MEMBER`: `>=3` ngày `0%`, `1–2` ngày `30%`, cùng ngày `50%`, không hoàn `rescheduleFee`; `GYM`: `cancelFee = 0`, `refundAmount = price + rescheduleFee`), lưu `cancelledBy`, `cancelledDate = getToday()`, `status = CANCELLED`.
- **Điều kiện hoàn thành:**
  - Số liệu `cancel_fee` và `refund_amount` khớp dữ liệu đối chứng `#6`, `#12`, `#17`, `#20` trong `init.sql`, ca `MEMBER` huỷ không hoàn `rescheduleFee` và ca `GYM` huỷ buổi đã đổi lịch hoàn `price + rescheduleFee`.
- **Test cần chạy:**
  - Unit/Integration test & chạy thật: `MEMBER` báo trước 0 ngày, 1–2 ngày, `>= 3` ngày; `GYM` huỷ buổi thường & buổi đã đổi lịch; `cancelledBy` sai (`400`); huỷ buổi `CHECKED_IN`/`CANCELLED` (`409`); không tồn tại (`404`).
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Buổi sau khi `CANCELLED` phải lập tức nhả slot cho `createBooking` và `rescheduleBooking` (nhờ `ACTIVE_STATUSES` không chứa `CANCELLED`).

### Nhiệm vụ 3.2: Triển khai quy tắc No-show
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java`
  - *(Không thêm giá trị vào `BookingStatus.java`)*
- **Mục tiêu:**
  - Mở API xác nhận No-show thủ công cho quản trị viên (không tự động xử lý khi ứng dụng khởi động): kiểm tra tồn tại (`404`), `status == BOOKED` (`409`), `sessionDate < TODAY` (`409`).
  - Khi hợp lệ: cập nhật `status = CANCELLED`, `cancelFee = price`, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = getToday()`.
- **Điều kiện hoàn thành:**
  - Xác nhận thành công No-show cho ca quá khứ (`#14` ngày `2026-12-19` với `TODAY = 2026-12-22`), trả `status = CANCELLED`, `cancelFee = 250000`, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = 2026-12-22`.
  - Các ca `sessionDate >= TODAY`, `CHECKED_IN`, `CANCELLED` bị từ chối `409`; booking sau khi xác nhận No-show không thể check-in, reschedule, cancel hoặc no-show lại (`409`) và được tính vào nhóm `CANCELLED` trong báo cáo tháng theo `sessionDate`.
- **Test cần chạy:**
  - Unit/Integration test & chạy thật: `#14` thành công; `#1` (`TODAY`) `409`; `#2` (tương lai) `409`; `#11`/`#6` `409`; thử check-in/reschedule/cancel/no-show lại trên `#14` sau No-show `409`; `9999` `404`; đối chiếu kết quả trên báo cáo tháng `2026-12`.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Do không thêm `BookingStatus.NO_SHOW`, không làm xáo trộn `ACTIVE_STATUSES`, DB schema hay bộ lọc `status`; cần bảo đảm không tạo cron/startup hook tự động đổi trạng thái khi khởi động ứng dụng.

### Nhiệm vụ 3.3: Triển khai Báo cáo doanh thu theo tháng
- **File dự kiến thay đổi:**
  - `fitslot-booking/backend/src/main/java/com/fitslot/dto/MonthlyReportResponse.java` (tạo mới, hoặc `Map`/record)
  - `fitslot-booking/backend/src/main/java/com/fitslot/repository/BookingRepository.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/service/BookingService.java`
  - `fitslot-booking/backend/src/main/java/com/fitslot/controller/BookingController.java` (hoặc `ReportController.java`)
- **Mục tiêu:**
  - Mở API báo cáo tháng nhận tham số `month` định dạng `YYYY-MM` (`400` khi thiếu hoặc sai định dạng/tháng).
  - Lọc các booking có `sessionDate` thuộc tháng báo cáo, chỉ đếm và tính doanh thu cho trạng thái `CHECKED_IN` và `CANCELLED` theo công thức `price + rescheduleFee - refundAmount`, và luôn trả đủ 3 loại lớp `YOGA`, `BOXING`, `FITNESS` (kể cả loại không có dữ liệu).
- **Điều kiện hoàn thành:**
  - Trả đúng số liệu tổng hợp cho `2026-11` (có `BOXING` = `0` vẫn xuất hiện) và `2026-12` (đối chiếu tay với `init.sql`), trả giá trị `0` cho tháng trống, trả `400` khi sai tham số.
- **Test cần chạy:**
  - Unit/Integration test và chạy thật API báo cáo tháng cho ít nhất 2 tháng có dữ liệu, 1 tháng trống, và các tham số lỗi.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Không làm ảnh hưởng luồng CRUD booking cũ; chú ý không thay đổi `FITSLOT_TODAY` mặc định khi test nếu không phục hồi lại.

---

## Giai đoạn 4: Frontend Integration

### Nhiệm vụ 4.1: Cập nhật API client và giao diện React cho 4.1 – 4.3
- **File dự kiến thay đổi:**
  - `fitslot-booking/frontend/src/api/bookingsApi.js`
  - `fitslot-booking/frontend/src/App.jsx`
  - `fitslot-booking/frontend/src/styles.css` (nếu cần bổ sung style cho modal/bảng lịch sử/báo cáo)
- **Mục tiêu:**
  - Thêm bộ lọc loại lớp (`ClassCategory`), nút hành động `Check-in`, `Đổi lịch`, `Hủy buổi` (chọn `MEMBER`/`GYM`), `Xác nhận No-show` (cho booking `BOOKED` có `sessionDate < today`), xem lịch sử đổi lịch, và màn hình/khối hiển thị báo cáo doanh thu theo tháng.
  - Hiển thị đầy đủ trạng thái (`BOOKED`, `CHECKED_IN`, `CANCELLED`), phí đổi lịch, phí huỷ, tiền hoàn và thông báo lỗi `err.message` từ `ApiErrorResponse`.
- **Điều kiện hoàn thành:**
  - Toàn bộ thao tác tạo mới, lọc, check-in, đổi lịch, huỷ, xem lịch sử, xem báo cáo chạy thông suốt trên trình duyệt qua Vite (`localhost:5173`) nối Backend (`localhost:8080`).
  - `npm run build` trong `fitslot-booking/frontend/` thành công không lỗi.
- **Test cần chạy:**
  - `npm run build` trong `fitslot-booking/frontend/`.
  - Kiểm thử giao diện thủ công qua trình duyệt với các luồng thành công & thông báo lỗi 400/404/409.
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Form đặt buổi (`handleCreate`) và bảng booking hiện tại dễ bị lỗi state nếu sửa cấu trúc `filters` hoặc không đồng bộ `refreshList()` sau khi thao tác check-in/reschedule/cancel.

---

## Giai đoạn 5: Testing, Git và Submission

### Nhiệm vụ 5.1: Phản biện `sample-agent.diff` (Mục 4.4) và tổng hợp kiểm thử
- **File dự kiến thay đổi:**
  - `submission.md`
  - Các file test trong `fitslot-booking/backend/src/test/java/com/fitslot/...`
- **Mục tiêu:**
  - Chạy lại toàn bộ test Backend (`./gradlew test`), build Frontend (`npm run build`), và chạy các kịch bản thật (API/UI) cho các mục 4.1, 4.2, 4.3.
  - Hoàn thiện bảng phản biện `sample-agent.diff` (Mục 5 trong `submission.md`) kèm ví dụ định lượng trên dữ liệu mẫu `init.sql`.
  - Điền đầy đủ bằng chứng chạy thật, kết quả `git log --oneline`, `git diff --stat`, `git status`, `npm run build` vào `submission.md`.
- **Điều kiện hoàn thành:**
  - `./gradlew test` pass 100%, `npm run build` thành công, `submission.md` điền đủ 6 mục, không có tệp ngoài phạm vi hoặc tệp nhạy cảm (`.env`) bị commit.
- **Test cần chạy:**
  - `./gradlew test` (trong `fitslot-booking/backend/`)
  - `npm run build` (trong `fitslot-booking/frontend/`)
  - `git status`, `git diff --stat`
- **Rủi ro ảnh hưởng chức năng cũ:**
  - Kiểm tra kỹ `git status` để chắc chắn `.env` không bị track và `sample-agent.diff` còn nguyên vẹn (không bị sửa hay xóa).
