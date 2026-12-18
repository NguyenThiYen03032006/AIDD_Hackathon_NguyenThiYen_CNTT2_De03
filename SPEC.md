# SPEC.md — FitSlot Booking

Tài liệu đặc tả kỹ thuật và nghiệp vụ cho hệ thống **FitSlot Booking** (Hackathon 01 — Đề 03), tổng hợp từ codebase hiện tại trong `fitslot-booking/`, dữ liệu mẫu `fitslot-booking/database/init.sql`, phiếu nộp bài `submission.md` và các quy tắc đã xác nhận từ đề bài.

> **Quy ước đánh dấu:** Chỉ các chi tiết hợp đồng endpoint/trường JSON chưa khóa trong đề bài hoặc 2 trường hợp biên nhỏ ở Mục 6.3 mới được đánh dấu **`NEEDS CONFIRMATION`**. Toàn bộ quy tắc nghiệp vụ cốt lõi (bao gồm **No-show** ở Mục 7) đã được chốt chính thức.

---

## 1. Kiến trúc và công nghệ hiện tại

### 1.1 Tech Stack
- **Backend:** Java 17, Spring Boot 3.3.5 (`spring-boot-starter-web`, `spring-boot-starter-data-jpa`), Gradle (`fitslot-booking/backend/build.gradle`).
- **Database:** MySQL (`com.mysql:mysql-connector-j`), cấu hình `spring.jpa.hibernate.ddl-auto=update`, `spring.jpa.open-in-view=false`, `server.port=8080` (`fitslot-booking/backend/src/main/resources/application.properties`).
- **Cấu hình ngày hệ thống:** `fitslot.today=${FITSLOT_TODAY:2026-12-22}`, đọc biến môi trường từ `fitslot-booking/.env` (optional).
- **Frontend:** React + Vite (`fitslot-booking/frontend/`), dev server cổng `5173`, proxy `/api` sang `http://localhost:8080` (`vite.config.js`).
- **CORS:** `CorsConfig.java` mở `/api/**` cho origin `http://localhost:5173` với các method `GET`, `POST`, `PUT`, `DELETE`, `OPTIONS` (lưu ý chưa có `PATCH`).
- **Kiểm thử:** `spring-boot-starter-test` (JUnit 5) đã khai báo trong `build.gradle`, hiện chưa có file test nào trong `backend/src/test`.

### 1.2 Cấu trúc lớp Backend hiện tại
- **Controller:** `BookingController` (`/api/bookings`), `TrainerController` (`/api/trainers`), `HealthController` (`/api/health`).
- **Service:** `BookingService` (1 class duy nhất, không tách interface/impl, được inject bởi cả 3 controller).
- **Repository:** `BookingRepository`, `TrainerRepository` (kế thừa `JpaRepository`).
- **Entity & Enum:** `Booking`, `Trainer`, `BookingStatus` (`BOOKED`, `CHECKED_IN`, `CANCELLED`), `CancelledBy` (`MEMBER`, `GYM`), `ClassCategory` (`YOGA`, `BOXING`, `FITNESS`).
- **DTO & Error Handling:** `CreateBookingRequest`, `ApiErrorResponse` (`{"error": "..."}`), `ApiException`, `GlobalExceptionHandler` (`@RestControllerAdvice` mới xử lý `ApiException` và `HttpMessageNotReadableException`).

### 1.3 Cơ sở dữ liệu hiện tại (`fitslot-booking/database/init.sql`)
- **`trainers`**: `id` (PK), `name` (`VARCHAR(100)`), `category` (`VARCHAR(10)`), `session_price` (`INT`), `session_minutes` (`INT`). Có 6 HLV mẫu (YOGA, BOXING, FITNESS; 60 hoặc 90 phút; giá 150.000–300.000 VNĐ).
- **`bookings`**: `id` (PK), `trainer_id` (FK → `trainers.id`), `member_name` (`VARCHAR(100)`), `session_date` (`DATE`), `start_time` (`TIME`), `price` (`INT`), `status` (`VARCHAR(20)`, default `'BOOKED'`), `reschedule_count` (`INT`, default `0`), `reschedule_fee` (`INT`, default `0`), `cancel_fee` (`INT`, default `0`), `refund_amount` (`INT`, default `0`), `cancelled_by` (`VARCHAR(10)`), `cancelled_date` (`DATE`).
- **Quan hệ JPA:** `Booking.trainer` là `@ManyToOne(fetch = FetchType.EAGER, optional = false)`. `Booking.getEndTime()` tính động `startTime.plusMinutes(trainer.getSessionMinutes())` (không lưu DB).

---

## 2. Quy tắc nghiệp vụ Booking hiện tại

Áp dụng cho `POST /api/bookings` (đặt buổi mới):
1. **Dữ liệu đầu vào bắt buộc:**
   - `memberName`: không được `null` hoặc rỗng/khoảng trắng (`isBlank()`), lưu dạng đã `trim()`. (Lưu ý DB `VARCHAR(100)` — nên kiểm tra giới hạn tối đa 100 ký tự).
   - `trainerId`: không được `null`; phải tồn tại trong bảng `trainers` (nếu không → `404`).
   - `sessionDate`: bắt buộc, khớp regex `^\d{4}-\d{2}-\d{2}$` và là ngày lịch hợp lệ (`400`), không được nhỏ hơn ngày hệ thống `getToday()` (`400`).
   - `startTime`: bắt buộc, khớp regex `^\d{2}:\d{2}$` và là giờ hợp lệ (`400`), phút phải là `00` hoặc `30` (`400`).
2. **Khung giờ hoạt động:**
   - Buổi tập phải bắt đầu từ `06:00` trở đi (`OPENING_TIME`) và kết thúc muộn nhất lúc `22:00` (`CLOSING_TIME`), tức `startTime <= 22:00 - trainer.sessionMinutes` (`400`).
   - Ví dụ: HLV dạy 90 phút thì giờ bắt đầu muộn nhất là `20:30`.
3. **Kiểm tra trùng giờ HLV:**
   - Chỉ xét các buổi của cùng `trainer_id`, cùng `session_date` có `status` thuộc `ACTIVE_STATUSES = [BOOKED, CHECKED_IN]` (bỏ qua `CANCELLED`).
   - Khoảng thời gian nửa mở `[startTime, endTime)`: hai buổi trùng nhau khi `startA < endB && startB < endA`. Buổi nối tiếp đúng giờ kết thúc (vd `08:00–09:00` và `09:00–10:00`) **không** trùng.
   - Nếu trùng → `409 Conflict`.
4. **Giá và trạng thái khởi tạo:**
   - `price` = `trainer.getSessionPrice()` (snapshot giá tại thời điểm tạo).
   - `status` = `BOOKED`; các bộ đếm/phí mặc định = `0`.
   - Response thành công: HTTP `201 Created`, body `{"booking": <Booking>}`.

---

## 3. Quy tắc sắp xếp và lọc (`GET /api/bookings`)

### 3.1 Sắp xếp danh sách (Mục 4.1)
Danh sách buổi tập trả về phải được sắp xếp tăng dần theo thứ tự ưu tiên:
1. `sessionDate ASC` (sớm nhất trước).
2. `startTime ASC` (sớm nhất trước).
3. `id ASC` (tie-breaker khi cùng ngày và cùng giờ).

- **Lỗi hiện tại cần sửa:** `BookingRepository` đang dùng `findAllByOrderByStartTimeAscSessionDateAsc()` (sai thứ tự ưu tiên ngày/giờ và thiếu `IdAsc`). Cần sửa thành `findAllByOrderBySessionDateAscStartTimeAscIdAsc()`.

### 3.2 Lọc danh sách (Mục 4.1)
- **Lọc theo `status` (đã có):** query param `status` không bắt buộc; `null` hoặc rỗng thì không lọc; nếu có giá trị phải khớp `BookingStatus` (`BOOKED`, `CHECKED_IN`, `CANCELLED`), sai → `400 Bad Request`.
- **Lọc theo loại lớp (`ClassCategory`):**
  - Hỗ trợ kết hợp đồng thời cả `status` và loại lớp.
  - Các loại hợp lệ: `YOGA`, `BOXING`, `FITNESS` (lọc theo `booking.trainer.category`).
  - Giá trị không hợp lệ → `400 Bad Request`.
- **Chi tiết hợp đồng API (`NEEDS CONFIRMATION` nếu khác mặc định đề xuất):** tên query parameter dự kiến dùng `category` (nhất quán với `Trainer.category` và `sample-agent.diff`).

---

## 4. Check-in (Mục 4.1)

- **Điều kiện nghiệp vụ:**
  1. Tìm booking theo `id`: không tồn tại → `404 Not Found`.
  2. Chỉ booking ở trạng thái `BOOKED` mới được check-in; nếu đang là `CHECKED_IN` hoặc `CANCELLED` (hoặc trạng thái khác) → `409 Conflict`.
  3. `sessionDate` của booking phải bằng `TODAY` (`getToday()`); nếu khác ngày (quá khứ hoặc tương lai) → `409 Conflict`.
- **Kết quả:** Cập nhật `status = CHECKED_IN`, lưu DB và trả về `200 OK` kèm booking đã cập nhật.
- **Chi tiết hợp đồng API (`NEEDS CONFIRMATION` nếu khác mặc định đề xuất):** endpoint dự kiến `POST /api/bookings/{id}/check-in`, response `{"booking": <Booking>}`.

---

## 5. Đổi lịch, tính phí và lịch sử đổi lịch (Mục 4.2)

### 5.1 Điều kiện nghiệp vụ đổi lịch
1. **Kiểm tra booking hiện tại:**
   - Không tồn tại → `404 Not Found`.
   - Chỉ booking có `status == BOOKED` mới được đổi lịch (`409 Conflict` nếu khác `BOOKED`).
   - `sessionDate` cũ phải lớn hơn `TODAY` (`booking.sessionDate.isAfter(getToday())`); nếu diễn ra hôm nay hoặc đã qua (`<= TODAY`) → `409 Conflict`.
   - Số lần đổi tối đa là **2 lần** (`rescheduleCount < 2`); nếu đã đổi đủ 2 lần (lần 3) → `409 Conflict`.
2. **Kiểm tra ngày và giờ mới (`newDate`, `newStartTime`):**
   - `newDate` hợp lệ định dạng `YYYY-MM-DD` (`400 Bad Request`).
   - `newDate > TODAY` (`400 Bad Request` nếu `<= TODAY`).
   - `newDate <= sessionDate cũ + 7 ngày` (`400 Bad Request` nếu vượt quá 7 ngày sau `sessionDate` cũ).
   - `newStartTime` hợp lệ định dạng `HH:mm`, phút phải là `00` hoặc `30` (`400 Bad Request`).
   - Khung giờ hoạt động `06:00–22:00` tính theo thời lượng của trainer (`newStartTime >= 06:00` và `newStartTime <= 22:00 - trainer.sessionMinutes`) (`400 Bad Request`).
   - Không được trùng với chính ngày và giờ cũ (`newDate.equals(oldDate) && newStartTime.equals(oldStartTime)` → `400 Bad Request`).
3. **Kiểm tra trùng giờ HLV tại lịch mới:**
   - Không được trùng khung giờ `[newStartTime, newEndTime)` với booking khác có trạng thái `BOOKED` hoặc `CHECKED_IN` (`ACTIVE_STATUSES`) của cùng trainer trong ngày `newDate`, **loại trừ chính booking đang đổi** (`!other.getId().equals(booking.getId())`).
   - Booking `CANCELLED` **không** chiếm lịch.
   - Buổi nối tiếp đúng giờ kết thúc không trùng. Nếu trùng → `409 Conflict`.

### 5.2 Công thức tính phí đổi lịch
Phí đổi lịch tính theo **giờ bắt đầu mới (`newStartTime`)** trên giá buổi (`booking.price`):
- **Trước `12:00`** (`newStartTime < 12:00`): **10%**.
- **Từ `12:00` đến trước `17:00`** (`12:00 <= newStartTime < 17:00`): **20%**.
- **Từ `17:00` trở đi** (`newStartTime >= 17:00`): **30%**.
- **Quy tắc làm tròn:** Làm tròn đến **`1.000` VNĐ**, phần dư **`500` làm tròn lên** (`RoundingMode.HALF_UP` theo đơn vị nghìn đồng).
  - *Ví dụ kiểm chứng:* giá `185.000`, đổi sang trước `12:00` → `185.000 * 10% = 18.500` → làm tròn lên thành **`19.000` VNĐ** (tránh lỗi chia số nguyên `185000 * 10 / 100 / 1000 = 18` thành `18.000`).

### 5.3 Cập nhật dữ liệu và lịch sử đổi lịch
- Cập nhật trên `Booking`: `sessionDate = newDate`, `startTime = newStartTime`, `rescheduleCount = rescheduleCount + 1`, `rescheduleFee = rescheduleFee + fee`.
- Ghi nhận lịch sử đổi lịch (ngày cũ, giờ cũ, ngày mới, giờ mới, phí đổi, ngày thực hiện `TODAY`) vào bảng/entity `RescheduleLog` và cung cấp API truy vấn lịch sử của booking.
- **Chi tiết hợp đồng API (`NEEDS CONFIRMATION` nếu khác mặc định đề xuất):** endpoint đổi lịch `POST /api/bookings/{id}/reschedule` (body `{"newDate": "...", "newStartTime": "..."}`), endpoint xem chi tiết/lịch sử `GET /api/bookings/{id}` (trả `booking` và `history`).

---

## 6. Hủy buổi, phí hủy và tiền hoàn (Mục 4.3)

### 6.1 Điều kiện hủy buổi
- Tìm booking theo `id`: không tồn tại → `404 Not Found`.
- Chỉ booking ở trạng thái `BOOKED` mới được huỷ (`409 Conflict` nếu `CHECKED_IN`, `CANCELLED` hoặc trạng thái khác).
- `cancelledBy` bắt buộc và chỉ nhận **`MEMBER`** hoặc **`GYM`**; giá trị null, rỗng hoặc khác → `400 Bad Request`.
- Khi huỷ thành công: cập nhật `status = CANCELLED`, `cancelledBy`, `cancelledDate = TODAY` (`getToday()`), `cancelFee`, `refundAmount`.

### 6.2 Công thức tính phí hủy và tiền hoàn (đúng theo đề bài, không tự ý thay đổi)
Gọi `daysBefore = ChronoUnit.DAYS.between(getToday(), booking.getSessionDate())`:
- **Trường hợp `cancelledBy == MEMBER`:**
  - `daysBefore >= 3` (báo trước từ 3 ngày trở lên): `cancelFee = 0` (0%).
  - `1 <= daysBefore <= 2` (báo trước 1–2 ngày): `cancelFee = 30%` của `price`.
  - `daysBefore == 0` (huỷ cùng ngày tập): `cancelFee = 50%` của `price`.
  - `refundAmount = price - cancelFee`.
  - **Quy tắc bắt buộc:** **`MEMBER` không được hoàn `rescheduleFee`** (chỉ tính hoàn trên `price`).
- **Trường hợp `cancelledBy == GYM`:**
  - `cancelFee = 0`.
  - `refundAmount = price + rescheduleFee`.

### 6.3 Chi tiết cần lưu ý / `NEEDS CONFIRMATION`
- **`NEEDS CONFIRMATION`:**
  - **Huỷ buổi đã quá ngày (`sessionDate < TODAY`):** Công thức đề bài quy định cho `>= 3` ngày, `1–2` ngày và `cùng ngày`. Cần xác nhận xem nếu gọi huỷ cho buổi `BOOKED` có `sessionDate < TODAY` thì từ chối `409 Conflict` (không cho huỷ buổi quá khứ / giao cho quy tắc No-show) hay áp dụng mức phí `50%`.
  - **Làm tròn `cancelFee` khi `30%` lẻ nghìn:** Ví dụ `185.000 * 30% = 55.500` hoặc `175.000 * 30% = 52.500` — giữ nguyên `55.500` / `52.500` theo công thức gốc (`price * 30 / 100`) hay làm tròn đến `1.000` VNĐ như phí đổi lịch.
  - **Endpoint & request body dự kiến:** `POST /api/bookings/{id}/cancel` với body `{"cancelledBy": "MEMBER" | "GYM"}`.

---

## 7. Quy tắc No-show (Mục 4.3)

Quyết định nghiệp vụ chính thức cho trường hợp học viên vắng mặt (**No-show**): **chuyển thành `CANCELLED`, KHÔNG thêm enum `BookingStatus.NO_SHOW`**.

### 7.1 Điều kiện và cơ chế kích hoạt
1. Người quản trị phải **chủ động gọi API xác nhận No-show** (dự kiến `POST /api/bookings/{id}/no-show`), **không** tự động xử lý khi ứng dụng khởi động.
2. Tìm booking theo `id`: không tồn tại → `404 Not Found`.
3. Chỉ xử lý booking có `status == BOOKED`; nếu đang ở `CHECKED_IN` hoặc `CANCELLED` → `409 Conflict`.
4. `sessionDate` phải nhỏ hơn `TODAY` (`booking.sessionDate.isBefore(getToday())`); nếu `sessionDate >= TODAY` → `409 Conflict`.

### 7.2 Kết quả và ràng buộc sau khi xác nhận No-show
- **Cập nhật trên `Booking`:**
  - `status = CANCELLED`
  - `cancelFee = price`
  - `refundAmount = 0`
  - `cancelledBy = MEMBER`
  - `cancelledDate = TODAY` (`getToday()`)
- **Không thêm `BookingStatus.NO_SHOW`:** Enum `BookingStatus` giữ nguyên 3 giá trị (`BOOKED`, `CHECKED_IN`, `CANCELLED`).
- **Không thể thao tác lại:** Booking sau khi chuyển sang `CANCELLED` không thể `check-in`, `reschedule`, `cancel` hoặc xác nhận No-show lần nữa (`409 Conflict`).
- **Ghi nhận vào Báo cáo tháng:** Booking No-show được đếm và tính doanh thu vào nhóm `CANCELLED` trong báo cáo tháng theo `sessionDate` (doanh thu = `price + rescheduleFee - 0 = price + rescheduleFee`).

---

## 8. Báo cáo doanh thu theo tháng (Mục 4.3)

### 8.1 Quy tắc đã xác nhận từ đề bài
1. **Tham số đầu vào:**
   - Query param `month` theo định dạng `YYYY-MM` (vd `2026-12`).
   - Thiếu tham số, sai định dạng, hoặc tháng không hợp lệ → `400 Bad Request`.
2. **Phạm vi dữ liệu:**
   - Chỉ lấy các booking có **`sessionDate`** thuộc tháng báo cáo (`YYYY-MM`).
3. **Nhóm theo loại lớp:**
   - Luôn trả về đầy đủ cả 3 loại lớp: **`YOGA`**, **`BOXING`**, **`FITNESS`**, kể cả loại lớp không có dữ liệu trong tháng (hiển thị giá trị `0`).
4. **Trạng thái được đếm và tính doanh thu:**
   - Chỉ đếm các booking có trạng thái **`CHECKED_IN`** và **`CANCELLED`** (bao gồm các booking No-show đã được xác nhận chuyển sang `CANCELLED`).
   - Doanh thu chỉ tính trên các booking có trạng thái **`CHECKED_IN`** và **`CANCELLED`**.
5. **Công thức doanh thu trên mỗi booking hợp lệ (`CHECKED_IN` / `CANCELLED`):**
   $$\text{Doanh thu} = \text{price} + \text{rescheduleFee} - \text{refundAmount}$$
   - Với `CHECKED_IN`: `refundAmount = 0` → doanh thu = `price + rescheduleFee`.
   - Với `CANCELLED` do `MEMBER` (huỷ thường): `refundAmount = price - cancelFee` → doanh thu = `cancelFee + rescheduleFee`.
   - Với `CANCELLED` do `MEMBER` (từ No-show): `refundAmount = 0` → doanh thu = `price + rescheduleFee`.
   - Với `CANCELLED` do `GYM`: `refundAmount = price + rescheduleFee` → doanh thu = `0`.

### 8.2 Chi tiết hợp đồng API (`NEEDS CONFIRMATION` nếu có yêu cầu schema cụ thể)
- Đường dẫn endpoint (vd `GET /api/reports/monthly?month=YYYY-MM`) và tên các key JSON cụ thể trong response (vd tổng hợp toàn tháng + chi tiết từng loại lớp `YOGA`, `BOXING`, `FITNESS` gồm số buổi `CHECKED_IN`, số buổi `CANCELLED`, tổng doanh thu).

---

## 9. Quy tắc HTTP Status

| HTTP Status | Ý nghĩa chuẩn trong hệ thống | Ví dụ tình huống |
|---|---|---|
| **`200 OK`** | Truy vấn / cập nhật trạng thái thành công | `GET /api/bookings`, `GET /api/health`, check-in, đổi lịch, xem lịch sử, huỷ buổi, báo cáo tháng. |
| **`201 Created`** | Tạo tài nguyên mới thành công | `POST /api/bookings`. |
| **`400 Bad Request`** | Lỗi JSON, thiếu trường bắt buộc, sai định dạng ngày/giờ/tháng, sai giá trị enum filter/request, vi phạm ràng buộc dữ liệu đầu vào | JSON malformed; `status=ABC`; loại lớp ngoài `YOGA`/`BOXING`/`FITNESS`; `cancelledBy` ngoài `MEMBER`/`GYM`; `sessionDate` quá khứ khi tạo mới; `newDate <= TODAY` hoặc `newDate > sessionDate + 7`; `newStartTime` sai bước 30p hoặc ngoài `06:00–22:00`; `newDate`/`newStartTime` trùng lịch cũ; `month` sai định dạng `YYYY-MM`; sai kiểu path/query param. |
| **`404 Not Found`** | Không tìm thấy bản ghi theo ID | `trainerId` không tồn tại khi tạo booking; `bookingId` không tồn tại khi xem chi tiết, check-in, đổi lịch, huỷ buổi. |
| **`409 Conflict`** | Tài nguyên tồn tại và input hợp lệ cú pháp, nhưng xung đột lịch hoặc sai trạng thái/thời điểm nghiệp vụ | Trùng giờ HLV (tạo mới hoặc đổi lịch với `BOOKED`/`CHECKED_IN`); check-in buổi không `BOOKED` hoặc `sessionDate != TODAY`; đổi lịch buổi không `BOOKED`, `sessionDate <= TODAY`, hoặc đã đổi 2 lần; huỷ buổi đã `CHECKED_IN` hoặc đã `CANCELLED`; xác nhận No-show cho buổi không `BOOKED` hoặc `sessionDate >= TODAY`. |

> **Lưu ý kỹ thuật:** `GlobalExceptionHandler` cần bổ sung handler cho `MethodArgumentTypeMismatchException` (vd `/api/bookings/abc` → `400`) và `MissingServletRequestParameterException` (`400`) để luôn trả về `ApiErrorResponse` (`{"error": "..."}`).

---

## 10. Các trường hợp biên cần kiểm thử

### 10.1 Mục 4.1 — Sắp xếp, lọc loại lớp, check-in
1. **Sắp xếp:** Hai booking khác ngày mà ngày sau có `startTime` nhỏ hơn ngày trước → ngày nhỏ hơn đứng trước; hai booking cùng `sessionDate` và `startTime` → `id` nhỏ hơn đứng trước.
2. **Lọc:** Lọc riêng `status`, lọc riêng loại lớp (`YOGA`, `BOXING`, `FITNESS`), lọc kết hợp cả hai; giá trị sai trả `400`; chuỗi rỗng không lọc.
3. **Check-in:**
   - Thành công: booking `BOOKED` có `sessionDate == TODAY` (`#1`, `#3` với `TODAY = 2026-12-22`).
   - Sai ngày: booking `BOOKED` ở tương lai (`#2` ngày `2026-12-24`) hoặc quá khứ (`#14` ngày `2026-12-19`) → `409`.
   - Sai trạng thái: booking đang `CHECKED_IN` (`#11`) hoặc `CANCELLED` (`#6`) → `409`.
   - Không tồn tại: `id = 9999` → `404`.

### 10.2 Mục 4.2 — Đổi lịch, tính phí, lịch sử
1. **Tính phí & làm tròn `500` lên `1.000`:**
   - Đổi sang `< 12:00` (10%), `12:00–16:59` (20%), `>= 17:00` (30%); kiểm tra ranh giới `11:30`, `12:00`, `16:30`, `17:00`.
   - Ca làm tròn `500`: HLV `#1` giá `185.000` đổi sang `< 12:00` → `18.500` làm tròn lên **`19.000`**; HLV `#6` giá `175.000` đổi sang `< 12:00` → `17.500` làm tròn lên **`18.000`**; HLV `#6` đổi sang `17:00` → `52.500` làm tròn lên **`53.000`**.
2. **Trùng lịch & nối tiếp:**
   - Trùng một phần với booking `BOOKED` hoặc `CHECKED_IN` của cùng HLV → `409`.
   - Buổi nối tiếp đúng giờ kết thúc (vd `08:00–09:00` và `09:00–10:00`, hoặc HLV 90 phút `09:00–10:30` nối tiếp `07:30` / `10:30`) → thành công.
   - Đổi lịch đè vào slot của một buổi `CANCELLED` (`#6`, `#12`) → thành công.
   - Đổi lịch dịch 30 phút trong cùng ngày giao với khung giờ cũ của chính mình → thành công.
3. **Giới hạn & điều kiện biên:**
   - Đổi lần 3 trên booking đã đổi 2 lần (`#9`) → `409`.
   - Đổi buổi diễn ra đúng `TODAY` (`#1`, `#3` ngày `2026-12-22`) → `409`.
   - `newDate <= TODAY` hoặc `newDate > sessionDate + 7` (tính từ `sessionDate` cũ) → `400`; `newDate == sessionDate + 7` → hợp lệ.
   - `newStartTime` của HLV 90 phút (`#2`, `#4`) tại `20:30` (kết thúc `22:00`) → hợp lệ; tại `21:00` (kết thúc `22:30`) → `400`.
   - Đổi sang đúng `sessionDate` và `startTime` cũ → `400`.
   - Xem lịch sử sau khi đổi: đủ các bản ghi theo thứ tự và tổng `fee` khớp `booking.rescheduleFee`.

### 10.3 Mục 4.3 — Hủy buổi, No-show, Báo cáo tháng
1. **Hủy buổi:**
   - `MEMBER` huỷ: báo trước `>= 3` ngày (`cancelFee = 0`, `refundAmount = price`), `1–2` ngày (`30%`), cùng ngày (`50%`).
   - `MEMBER` huỷ buổi đã từng đổi lịch (`#9` hoặc buổi mới đổi) → `refundAmount = price - cancelFee` (không hoàn `rescheduleFee`).
   - `GYM` huỷ buổi thường & buổi đã đổi lịch → `cancelFee = 0`, `refundAmount = price + rescheduleFee`.
   - `cancelledBy` sai (`"STAFF"`, rỗng, null) → `400`.
   - Huỷ buổi `CHECKED_IN` (`#11`) hoặc `CANCELLED` (`#6`) → `409`.
   - Không tồn tại → `404`.
2. **No-show:**
   - Thành công: xác nhận No-show cho booking `#14` (`sessionDate = 2026-12-19 < TODAY = 2026-12-22`, `status = BOOKED`) → `status = CANCELLED`, `cancelFee = 250000`, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = 2026-12-22`.
   - Sai ngày: xác nhận No-show cho booking hôm nay (`#1`, `2026-12-22`) hoặc tương lai (`#2`, `2026-12-24`) → `409`.
   - Sai trạng thái / thao tác lặp: xác nhận No-show cho buổi `CHECKED_IN` (`#11`) hoặc đã `CANCELLED` (`#6`), hoặc gọi lại No-show / check-in / reschedule / cancel trên `#14` sau khi đã thành `CANCELLED` → `409`.
   - Không tồn tại: `id = 9999` → `404`.
   - Đối chiếu báo cáo tháng `2026-12`: sau khi `#14` xác nhận No-show, `#14` được tính vào nhóm `CANCELLED` theo `sessionDate` với doanh thu `250.000` VNĐ.
3. **Báo cáo tháng:**
   - Tháng `2026-12` và `2026-11` (đối chiếu tay bằng dữ liệu `init.sql`: chỉ tính `CHECKED_IN` + `CANCELLED` theo `sessionDate`, kiểm tra cả loại lớp không có dữ liệu trong `2026-11` là `BOXING` vẫn phải xuất hiện với giá trị `0`).
   - Tháng không có dữ liệu (vd `2026-01`): đủ cả `YOGA`, `BOXING`, `FITNESS` với số liệu `0`.
   - Tham số sai (`month=2026-13`, `month=12-2026`, `month=abc`, thiếu `month`) → `400`.
