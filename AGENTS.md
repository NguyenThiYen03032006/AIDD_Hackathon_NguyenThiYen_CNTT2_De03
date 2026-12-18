# AGENTS.md — Quy ước làm việc cho dự án FitSlot Booking

Tài liệu quy ước bắt buộc đối với mọi AI coding agent và lập trình viên tham gia triển khai dự án **FitSlot Booking**.

---

## 1. Tài liệu tham chiếu bắt buộc
- Đọc [SPEC.md](./SPEC.md) để nắm đúng quy tắc nghiệp vụ và kiểm tra các mục `NEEDS CONFIRMATION` trước khi viết code. Không tự ý giả định nghiệp vụ chưa được xác nhận.
- Thực hiện tuần tự theo từng giai đoạn trong [PLAN.md](./PLAN.md).

## 2. Giữ nguyên công nghệ và cấu trúc starter-kit
- Giữ nguyên stack hiện tại: Java 17, Spring Boot 3.3.5, Spring Data JPA, MySQL, Gradle (`fitslot-booking/backend/`) và React + Vite (`fitslot-booking/frontend/`).
- Không nâng cấp framework, không thêm thư viện nặng/không cần thiết, không tái cấu trúc lại kiến trúc thư mục hiện có nếu không có lý do bắt buộc.

## 3. An toàn tệp nhạy cảm và tệp đề thi
- **Không sửa** `fitslot-booking/.env` và **không bao giờ commit** mật khẩu, token hoặc thông tin bí mật lên Git.
- **Không sửa hoặc xóa** `sample-agent.diff` (tệp phục vụ mục phản biện 4.4 trong `submission.md`).
- **Không áp dụng mù quáng** các đoạn code trong `sample-agent.diff` vì tệp này chứa lỗi có chủ đích.

## 4. Nguyên tắc thiết kế và code sạch
- **Không hardcode** ID (`trainerId`, `bookingId`), ngày hiện tại (luôn dùng `BookingService.getToday()` từ cấu hình `fitslot.today`), hoặc giá tiền/thời lượng buổi (luôn đọc từ `Trainer` / `Booking`).
- **Business logic đặt trong tầng Service** (`BookingService` hoặc service chuyên trách); Controller chỉ nhận request, gọi Service và trả HTTP response.
- **Tái sử dụng helper dùng chung** trong `BookingService`: `parseStrictDate`, `parseStartTime`, `timesOverlap`, `getToday`, `ACTIVE_STATUSES`.
- **Xử lý lỗi thống nhất:** Ném `ApiException(HttpStatus, message)` để `GlobalExceptionHandler` trả về `ApiErrorResponse` (`{"error": "..."}`) với đúng mã `400`, `404`, `409`.
- **Làm tròn tiền chính xác:** Khi tính phí phần trăm (đổi lịch/hủy buổi), tuyệt đối không chia số nguyên (`int / int`) trước khi làm tròn.

## 5. Bảo toàn tương thích API hiện tại
- Không làm hỏng các endpoint đang hoạt động: `GET /api/health`, `GET /api/trainers`, `GET /api/bookings`, `POST /api/bookings`.
- Mọi tham số truy vấn mới trên `GET /api/bookings` phải là tùy chọn (`required = false`), giữ nguyên key JSON (`"bookings"`, `"booking"`), định dạng ngày `YYYY-MM-DD` và giờ `HH:mm` mà `fitslot-booking/frontend/src/App.jsx` đang dùng.
- Nếu bổ sung endpoint dùng HTTP `PATCH`, nhớ cập nhật `CorsConfig.java`.

## 6. Quy trình theo giai đoạn và kiểm chứng
- **Ưu tiên thay đổi nhỏ**, phạm vi rõ ràng, dễ kiểm tra và dễ rollback theo từng nhiệm vụ trong `PLAN.md`.
- **Mỗi giai đoạn phải build và kiểm thử xong** (chạy `./gradlew test` cho Backend, `npm run build` cho Frontend khi có sửa UI, và chạy thử API/luồng thực tế) **trước khi chuyển sang giai đoạn tiếp theo**.
- Không báo cáo hoàn thành khi chưa chạy kiểm chứng thực tế sau lần sửa cuối cùng.
