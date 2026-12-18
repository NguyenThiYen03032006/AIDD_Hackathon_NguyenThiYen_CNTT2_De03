# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 03
- **Họ và tên:** Nguyễn Thị Yến
- **Lớp:** CNTT2
- **Link repository GitHub:** *(Chưa cấu hình remote GitHub — bổ sung link sau khi `git remote add` và `git push`)*
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.12 (Gradle toolchain trong `build.gradle`; JDK mặc định trên `PATH` của máy: 21.0.11), Node.js v24.15.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent & Quy trình phát triển AI (mục 4.5)

### 1.1 Đường dẫn các tệp quy chuẩn trong repository

```text
- Quy ước dự án: AGENTS.md
- Đặc tả kỹ thuật & nghiệp vụ: SPEC.md
- Kế hoạch triển khai theo giai đoạn: PLAN.md
- Quyết định về trường hợp học viên vắng mặt (No-show, mục 4.3): SPEC.md -> Mục 7 ("Quy tắc No-show (Mục 4.3)")
```

### 1.2 Quy trình phát triển với AI agent (mục 4.5)

1. **Thiết lập quy tắc toàn dự án (`AGENTS.md`):**
   - Khóa tech stack của starter-kit: Java 17, Spring Boot 3.3.5, Spring Data JPA, MySQL, Gradle (`fitslot-booking/backend/`) và React + Vite (`fitslot-booking/frontend/`), không thêm thư viện nặng ngoài phạm vi.
   - Bảo vệ tệp nhạy cảm và tệp đề thi: không sửa hoặc commit `fitslot-booking/.env`, không sửa hoặc xóa `sample-agent.diff`, và không áp dụng mù quáng code lỗi trong `sample-agent.diff`.
   - Quy tắc thiết kế sạch: không hardcode ID, giá tiền, thời lượng hoặc ngày hiện tại (luôn dùng `BookingService.getToday()` đọc từ `fitslot.today`); đặt toàn bộ nghiệp vụ ở `BookingService`; tái sử dụng helper (`parseStrictDate`, `parseStartTime`, `timesOverlap`, `getToday`, `ACTIVE_STATUSES`); ném `ApiException(HttpStatus, message)` để `GlobalExceptionHandler` trả `{"error": "..."}` với đúng mã `400`, `404`, `409`; tuyệt đối không chia số nguyên trước khi làm tròn tiền; giữ tương thích ngược các endpoint cũ.
2. **Đặc tả nghiệp vụ, kiểm tra dữ liệu và loại trừ phạm vi (`SPEC.md`):**
   - Hệ thống hóa đầy đủ luật nghiệp vụ cho từng mục 4.1, 4.2, 4.3, công thức tính phí/hoàn tiền/doanh thu, bảng chuẩn HTTP status (`200`, `201`, `400`, `404`, `409`), các điểm `NEEDS CONFIRMATION` về chi tiết hợp đồng JSON/làm tròn, và danh sách ca biên cần kiểm thử (Mục 10).
   - Khóa rõ phạm vi loại trừ cho No-show (Mục 7): không tự động chuyển đổi khi khởi động ứng dụng và không mở rộng enum `BookingStatus`.
3. **Chia nhỏ công việc và kiểm chứng theo giai đoạn (`PLAN.md`):**
   - Chia lộ trình thành 5 giai đoạn tuần tự: Giai đoạn 1 (Mục 4.1: Sorting, Class Type Filter, Check-in), Giai đoạn 2 (Mục 4.2: `RescheduleLog`, Reschedule, Fee, History), Giai đoạn 3 (Mục 4.3: Cancellation, No-show, Monthly Report), Giai đoạn 4 (Frontend React integration), Giai đoạn 5 (Testing, Phản biện `sample-agent.diff`, Git & Submission).
   - Mỗi nhiệm vụ đều xác định trước tệp thay đổi, mục tiêu, điều kiện hoàn thành, test bắt buộc và rủi ro hồi quy.
4. **Mức độ ghi nhận sử dụng Superpowers skills:**
   - Trong lịch sử Git và các tài liệu hiện có (`AGENTS.md`, `SPEC.md`, `PLAN.md`) không có bản ghi tường minh ghi tên các skill Superpowers đã dùng ở các bước code trước đó (riêng phiên rà soát và hoàn thiện `submission.md` áp dụng quy trình kiểm chứng `verification-before-completion` trước khi kết luận).
   - Tuy vậy, lịch sử commit và cấu trúc tài liệu phản ánh đúng quy trình kỹ thuật có kiểm chứng: chốt `SPEC.md` và `PLAN.md` trước khi code (`679bc2f`), triển khai và commit tách bạch từng hạng mục 4.1 (`1e2fd8c`, `fcbaf23`, `10e1938`), viết test cho mọi hành vi và biên lỗi, rồi mới tích hợp và kiểm tra tổng thể.
5. **Chiến lược viết test và kiểm thử tích hợp MySQL + Frontend:**
   - **Backend:** viết 8 bộ test JUnit 5 + MockMvc (`BookingControllerWebMvcTest`, `BookingServiceSortingTest`, `BookingServiceClassTypeFilterTest`, `BookingServiceCheckInTest`, `BookingServiceRescheduleTest`, `BookingServiceCancelTest`, `BookingServiceNoShowTest`, `BookingServiceMonthlyReportTest` — tổng 54 test), kết hợp `PartTree` để kiểm chứng tên method derived query trên `BookingRepository` và `RescheduleLogRepository`.
   - **Frontend:** viết 5 unit test cho lớp API client (`fitslot-booking/frontend/tests/bookingsApi.test.mjs`) chạy bằng `node --test`, và kiểm tra `npm run build`.
   - **Tích hợp MySQL & Frontend:** chạy Backend (`localhost:8080`, `FITSLOT_TODAY=2026-12-22`) nối MySQL (`fitslot_db`) và Frontend Vite (`localhost:5173`), kiểm chứng luồng thực tế với các booking tích hợp tạm thời (`#41`, `#42`, `#43`), kiểm tra tính bền vững của `reschedule_logs` sau khi khởi động lại backend, kiểm tra giao diện và console trình duyệt, sau đó dọn các booking tạm để giữ nguyên 22 booking mẫu ban đầu (`#1`–`#22`).
6. **Quyết định nghiệp vụ trọng tâm — Xử lý học viên vắng mặt (No-show, Mục 4.3):**
   - No-show được định nghĩa là booking có `status == BOOKED` và `sessionDate < FITSLOT_TODAY`.
   - **Không** có cơ chế tự động chuyển trạng thái ở nền hoặc khi ứng dụng khởi động.
   - Quản trị viên **xác nhận thủ công** qua endpoint `POST /api/bookings/{id}/no-show` (hoặc nút `Xác nhận No-show` trên UI).
   - Sau khi xác nhận: `status = CANCELLED`, `cancelFee = price`, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = TODAY` (`getToday()`).
   - **Không** tạo thêm enum `BookingStatus.NO_SHOW` (`BookingStatus` giữ nguyên 3 giá trị: `BOOKED`, `CHECKED_IN`, `CANCELLED`).
   - Các booking No-show được đếm và tính doanh thu vào nhóm `CANCELLED` trong báo cáo tháng theo `sessionDate`.
   - Sau khi chuyển sang `CANCELLED`, booking không thể `check-in`, `reschedule`, `cancel` hoặc xác nhận No-show lại (`409 Conflict`).

---

## 2. Bằng chứng chạy thật – mục 4.1 (Thứ tự danh sách, lọc theo loại lớp, check-in)

### 2.1 Quy tắc đã triển khai

- **Sắp xếp danh sách (`GET /api/bookings`):** `BookingRepository.findAllByOrderBySessionDateAscStartTimeAscIdAsc()` sắp xếp tăng dần theo `sessionDate ASC`, tiếp đến `startTime ASC`, và `id ASC` làm tie-breaker khi trùng ngày và giờ.
- **Lọc theo loại lớp & kết hợp trạng thái (`GET /api/bookings?status=...&classType=...`):** tham số `status` và `classType` đều tùy chọn; chuỗi rỗng/thiếu tham số được coi là không lọc; chấp nhận `YOGA`, `BOXING`, `FITNESS` (theo `booking.trainer.category`); giá trị không hợp lệ trả `400 Bad Request` (`{"error": "Invalid classType filter"}`).
- **Check-in (`POST /api/bookings/{id}/check-in`):**
  - Không tìm thấy `id` → `404 Not Found` (`"Booking not found"`).
  - `status != BOOKED` (`CHECKED_IN` hoặc `CANCELLED`) → `409 Conflict` (`"Only BOOKED bookings can be checked in"`).
  - `sessionDate != getToday()` (quá khứ hoặc tương lai) → `409 Conflict` (`"Can only check in on the session date"`).
  - Hợp lệ (`BOOKED` và `sessionDate == TODAY`) → `200 OK`, cập nhật `status = CHECKED_IN` và lưu DB.

### 2.2 Kết quả API đọc trực tiếp trên backend + MySQL (`FITSLOT_TODAY=2026-12-22`)

```shell
curl.exe -s http://localhost:8080/api/health
curl.exe -s http://localhost:8080/api/bookings
curl.exe -s "http://localhost:8080/api/bookings?classType=YOGA"
curl.exe -s "http://localhost:8080/api/bookings?classType=BOXING"
curl.exe -s "http://localhost:8080/api/bookings?classType=FITNESS"
curl.exe -s "http://localhost:8080/api/bookings?status=BOOKED&classType=YOGA"
curl.exe -s "http://localhost:8080/api/bookings?status=CHECKED_IN&classType=BOXING"
curl.exe -s "http://localhost:8080/api/bookings?status=CANCELLED&classType=FITNESS"
curl.exe -s -w " [HTTP %{http_code}]" "http://localhost:8080/api/bookings?classType=PILATES"
```

| Trường hợp kiểm tra | Nguồn xác minh | Kết quả quan sát được |
|---|---|---|
| Kiểm tra ngày hệ thống (`GET /api/health`) | API chạy thật trên MySQL | `{"today":"2026-12-22","ok":true}` (`200 OK`) |
| Tổng số booking & thứ tự trả về (`GET /api/bookings`) | API chạy thật trên MySQL | Tổng `22` booking, sắp theo `sessionDate ASC -> startTime ASC -> id ASC` (`#18` `2026-11-12 08:00` ... `#1` `2026-12-22 07:00`, `#3` `2026-12-22 18:00` ... `#21` `2026-12-31 12:00`, `#8` `2026-12-31 13:00`) |
| Lọc `classType=YOGA` | API chạy thật trên MySQL | `7` booking (`200 OK`) |
| Lọc `classType=BOXING` | API chạy thật trên MySQL | `7` booking (`200 OK`) |
| Lọc `classType=FITNESS` | API chạy thật trên MySQL | `8` booking (`200 OK`) |
| Kết hợp `status=BOOKED&classType=YOGA` | API chạy thật trên MySQL | `4` booking (`200 OK`) |
| Kết hợp `status=CHECKED_IN&classType=BOXING` | API chạy thật trên MySQL | `1` booking (`200 OK`) |
| Kết hợp `status=CANCELLED&classType=FITNESS` | API chạy thật trên MySQL | `3` booking (`200 OK`) |
| `classType=PILATES` (giá trị sai) | API chạy thật trên MySQL | HTTP `400`: `{"error":"Invalid classType filter"}` |
| Tie-breaker `id ASC` khi trùng `sessionDate` + `startTime` | Automated (`BookingServiceSortingTest`, 4/4 pass) | ID nhỏ hơn luôn đứng trước (vd `#10` trước `#20`, `#15` trước `#25`) |
| Check-in hợp lệ (`BOOKED` đúng `TODAY`) | Automated (`BookingServiceCheckInTest`, 5/5 pass) | HTTP `200`, `booking.status = "CHECKED_IN"` *(không chạy lại lệnh `POST` thay đổi DB trong phiên rà soát tài liệu để giữ nguyên 22 mẫu)* |
| Check-in sai ngày (quá khứ / tương lai) | Automated (`BookingServiceCheckInTest`) | HTTP `409`: `{"error":"Can only check in on the session date"}` |
| Check-in sai trạng thái (`CHECKED_IN` / `CANCELLED`) | Automated (`BookingServiceCheckInTest`) | HTTP `409`: `{"error":"Only BOOKED bookings can be checked in"}` |
| Check-in booking không tồn tại (`id=9999`) | Automated (`BookingServiceCheckInTest`) | HTTP `404`: `{"error":"Booking not found"}` |

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

### 3.1 Quy tắc và ràng buộc đã triển khai

- **Điều kiện booking (`BookingService.rescheduleBooking`):** không tồn tại → `404`; `status != BOOKED` → `409`; `!sessionDate.isAfter(today)` (hôm nay hoặc quá khứ) → `409`; `rescheduleCount >= 2` (lần thứ 3) → `409`.
- **Ràng buộc ngày & giờ mới:** `newDate` đúng định dạng `YYYY-MM-DD` và là ngày lịch hợp lệ; `newDate > TODAY`; `newDate <= oldDate + 7` ngày; `newStartTime` đúng định dạng `HH:mm` với phút `00` hoặc `30` và trong khung `06:00–22:00` tính theo `trainer.sessionMinutes` (vd HLV 90 phút muộn nhất `20:30`); không được trùng đồng thời `oldDate` và `oldStartTime` (vi phạm các điều kiện này → `400`).
- **Kiểm tra trùng giờ HLV & ngoại lệ:** chỉ kiểm tra `ACTIVE_STATUSES` (`BOOKED`, `CHECKED_IN`) trên `findByTrainerIdAndSessionDateAndStatusIn`, loại trừ chính `booking.getId()` (`!other.getId().equals(booking.getId())`). Buổi `CANCELLED` không chặn lịch mới; buổi nối tiếp đúng giờ kết thúc (`09:00–10:00` và `10:00–11:00`, hoặc HLV 90 phút `09:00–10:30` với `07:30`/`10:30`) được phép.
- **Phí đổi lịch & làm tròn:** tính theo `newStartTime` trên `booking.price` (`< 12:00`: 10%, `12:00–16:59`: 20%, `>= 17:00`: 30%), dùng `BigDecimal` với `RoundingMode.HALF_UP` theo đơn vị `1.000` VND (500 VND làm tròn lên), cộng dồn vào `rescheduleFee` và tăng `rescheduleCount`.
- **Lưu lịch sử bền vững:** mỗi lần đổi lịch ghi 1 bản ghi `RescheduleLog` vào bảng `reschedule_logs` (`oldDate`, `oldStartTime`, `newDate`, `newStartTime`, `fee`, `executedDate`) và trả về qua `GET /api/bookings/{id}`.

### 3.2 Kết quả kiểm thử tự động & tích hợp

| Ca kiểm thử / Tình huống | Nguồn xác minh | Kết quả quan sát được |
|---|---|---|
| Các mốc giờ & làm tròn phí (`<12:00` 10%, `12:00–16:59` 20%, `>=17:00` 30%; `175.000*10%=17.500 -> 18.000`; `185.000*10%=18.500 -> 19.000`; `175.000*30%=52.500 -> 53.000`; `123.000*10%=12.300 -> 12.000`) | Automated (`BookingServiceRescheduleTest`, 19/19 pass) | HTTP `200`, tính đúng `fee`, `rescheduleCount` và `rescheduleFee` tích lũy |
| Trùng lịch `BOOKED` / `CHECKED_IN`, bỏ qua `CANCELLED`, nối tiếp đúng giờ kết thúc, dời đè giờ cũ của chính mình | Automated (`BookingServiceRescheduleTest`) | Trùng `BOOKED`/`CHECKED_IN` → `409`; đè lên `CANCELLED`, nối tiếp đúng giờ kết thúc và tự dịch giờ → `200` |
| Giới hạn tối đa 2 lần (lần 3), đổi buổi diễn ra hôm nay/quá khứ, đổi buổi `CHECKED_IN`/`CANCELLED` | Automated (`BookingServiceRescheduleTest`) | Toàn bộ trả `409 Conflict` |
| Sai định dạng ngày/giờ, `newDate <= TODAY`, `newDate > oldDate + 7`, ngoài `06:00–22:00`, trùng lịch cũ | Automated (`BookingServiceRescheduleTest`) | Toàn bộ trả `400 Bad Request`; riêng `newDate == oldDate + 7` và giờ kết thúc đúng `22:00` → `200` |
| Bền vững lịch sử `reschedule_logs` sau khi khởi động lại backend (`GET /api/bookings/{id}`) | API chạy thật trên MySQL + Automated | `GET /api/bookings/8` và `GET /api/bookings/21` vẫn đọc được `rescheduleCount = 1`, `rescheduleFee = 37000` và `history` có 1 bản ghi từ MySQL sau restart (`executedDate: "2026-12-22"`) |
| **Tích hợp thực tế — Booking `#41`** (giá `185.000` VND) đổi sang `12:00`, sau đó `MEMBER` hủy | Hồ sơ kiểm thử tích hợp MySQL + Frontend | Đổi sang `12:00` (20%): phí đổi **`37.000` VND**. Sau đó `MEMBER` hủy (báo trước 1–2 ngày, 30% làm tròn lên): phí hủy **`56.000` VND**, tiền hoàn **`129.000` VND** (không hoàn phí đổi lịch) |
| **Tích hợp thực tế — Booking `#42`** (giá `150.000` VND) đổi sang `17:00`, sau đó `GYM` hủy | Hồ sơ kiểm thử tích hợp MySQL + Frontend | Đổi sang `17:00` (30%): phí đổi **`45.000` VND**. Sau đó `GYM` hủy: phí hủy `0`, tiền hoàn **`195.000` VND** (`150.000 + 45.000`) |

> **Lưu ý dữ liệu:** Các booking tích hợp tạm thời (`#41`, `#42`) đã được dọn sạch sau kiểm thử, bảo toàn 22 booking mẫu (`#1`–`#22`).

---

## 4. Bằng chứng chạy thật – mục 4.3 (Huỷ buổi, No-show và báo cáo tháng)

### 4.1 Quy tắc đã triển khai

- **Hủy buổi (`POST /api/bookings/{id}/cancel`):**
  - Validate `id` (`404`), `status == BOOKED` (`409`), `cancelledBy` thuộc `{MEMBER, GYM}` (`400`).
  - `MEMBER`: báo trước `>= 3` ngày → `cancelFee = 0`; `1–2` ngày → `30%` giá gốc; cùng ngày (`0` ngày) → `50%` giá gốc (làm tròn `RoundingMode.HALF_UP` đến `1.000` VND); `refundAmount = price - cancelFee` (không hoàn `rescheduleFee`).
  - `GYM`: `cancelFee = 0`, `refundAmount = price + rescheduleFee`.
- **Xác nhận No-show thủ công (`POST /api/bookings/{id}/no-show`):**
  - Chỉ nhận booking `BOOKED` có `sessionDate < TODAY`; cập nhật `status = CANCELLED`, `cancelFee = price`, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = TODAY`.
- **Báo cáo tháng (`GET /api/reports/monthly?month=YYYY-MM`):**
  - Validate `month` theo `YYYY-MM` (`400` nếu thiếu/sai); lọc theo `sessionDate` thuộc tháng; chỉ đếm và tính doanh thu cho `CHECKED_IN` và `CANCELLED` (bao gồm No-show); luôn trả đủ `YOGA`, `BOXING`, `FITNESS`; công thức mỗi booking: `price + rescheduleFee - refundAmount`.

### 4.2 Kết quả kiểm thử tự động, tích hợp và API báo cáo thật

```shell
curl.exe -s "http://localhost:8080/api/reports/monthly?month=2026-12"
curl.exe -s "http://localhost:8080/api/reports/monthly?month=2026-11"
curl.exe -s "http://localhost:8080/api/reports/monthly?month=2026-01"
curl.exe -s -w " [HTTP %{http_code}]" "http://localhost:8080/api/reports/monthly?month=2026-13"
```

| Ca kiểm thử / Tình huống | Nguồn xác minh | Kết quả quan sát được |
|---|---|---|
| `MEMBER` hủy báo trước `>= 3` ngày (giá `150.000` VND) | Automated (`BookingServiceCancelTest`, 10/10 pass) & Tích hợp | `status = CANCELLED`, `cancelFee = 0`, `refundAmount = 150.000` VND |
| `MEMBER` hủy báo trước `2` ngày (giá `150.000` VND) | Automated (`BookingServiceCancelTest`) & Tích hợp | `status = CANCELLED`, `cancelFee = 45.000` VND, `refundAmount = 105.000` VND |
| `MEMBER` hủy báo trước `1` ngày (giá `150.000` VND) | Automated (`BookingServiceCancelTest`) & Tích hợp | `status = CANCELLED`, `cancelFee = 45.000` VND, `refundAmount = 105.000` VND |
| `MEMBER` hủy cùng ngày tập (`0` ngày, giá `150.000` VND) | Automated (`BookingServiceCancelTest`) & Tích hợp | `status = CANCELLED`, `cancelFee = 75.000` VND, `refundAmount = 75.000` VND |
| `GYM` hủy buổi thường (giá `150.000` VND, chưa đổi lịch) | Automated (`BookingServiceCancelTest`) & Tích hợp | `status = CANCELLED`, `cancelFee = 0`, `refundAmount = 150.000` VND *(buổi đã đổi lịch `#42`: hoàn `195.000` VND)* |
| `cancelledBy` sai (`STAFF`, `"member"`, rỗng, null) / `CHECKED_IN` hoặc `CANCELLED` / `id=9999` | Automated (`BookingServiceCancelTest`) | Lần lượt trả `400`, `409`, `404` |
| **Tích hợp thực tế — No-show booking `#43`** (giá `250.000` VND) | Hồ sơ kiểm thử tích hợp + `BookingServiceNoShowTest` (6/6 pass) | Xác nhận thủ công thành `status = CANCELLED`, `cancelFee = 250.000` VND, `refundAmount = 0`, `cancelledBy = MEMBER`, `cancelledDate = 2026-12-22`; các thao tác `check-in`/`reschedule`/`cancel`/`no-show` sau đó đều trả `409`; xác nhận trên booking hôm nay/tương lai trả `409` |
| **Báo cáo tháng `2026-12` (baseline 22 mẫu)** | API chạy thật trên MySQL | `totalCheckedInCount = 4`, `totalCancelledCount = 3`, `totalRevenue = 1.040.000` VND (`YOGA`: 1 checked-in, 1 cancelled, `230.000`; `BOXING`: 0, 0, `0`; `FITNESS`: 3 checked-in, 2 cancelled, `810.000`) |
| **Báo cáo tháng `2026-11`** | API chạy thật trên MySQL | `totalCheckedInCount = 2`, `totalCancelledCount = 1`, `totalRevenue = 520.000` VND (`YOGA`: 1, 0, `150.000`; `BOXING`: 1, 0, `220.000`; `FITNESS`: 0, 1, `150.000`) |
| **Báo cáo tháng `2026-01` (tháng trống)** | API chạy thật trên MySQL | Đủ cả 3 loại lớp `YOGA`, `BOXING`, `FITNESS` với `checkedInCount = 0`, `cancelledCount = 0`, `revenue = 0`, tổng cộng đều `0` |
| Tham số báo cáo sai (`month=2026-13`) | API chạy thật trên MySQL + `BookingServiceMonthlyReportTest` (4/4 pass) | HTTP `400`: `{"error":"month is not a valid calendar month"}` (cùng `400` cho thiếu `month`, `""`, `12-2026`, `abc`) |

> **Xác nhận trạng thái dữ liệu mẫu:** Toàn bộ các booking tích hợp tạm thời (`#41`, `#42`, `#43`) đã được dọn dẹp sau khi kiểm thử xong, giữ nguyên 22 booking mẫu (`#1`–`#22`) trong MySQL (`GET /api/bookings` trả về đúng 22 bản ghi).

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

Bảng tổng hợp 3 lỗi logic nghiệp vụ trong `sample-agent.diff` (đối chiếu với `SPEC.md`, `AGENTS.md` và bộ dữ liệu mẫu `init.sql` với `FITSLOT_TODAY = 2026-12-22`):

| STT | Đoạn mã lỗi (`sample-agent.diff`) | Vì sao sai nghiệp vụ | Hậu quả khi chạy thật (ví dụ dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|---|
| 1 | `BookingService.checkInBooking` (dòng 280–283):<br>`Booking booking = bookingRepository.findById(bookingId).orElse(null);`<br>`if (booking == null \|\| booking.getStatus() != BookingStatus.BOOKED) {`<br>`  throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be checked in");`<br>`}` | Gộp trường hợp không tìm thấy booking (`booking == null`) chung nhánh với sai trạng thái, làm trả về HTTP `409 Conflict` thay vì `404 Not Found` (mặc dù helper `findBooking(bookingId)` đã có ngay phía trên ở dòng 260–263). Theo `SPEC.md` Mục 4 & 9, ID không tồn tại phải trả `404`. | Gọi `POST /api/bookings/9999/check-in` (trong `init.sql` chỉ có ID `1`–`22`, `9999` không tồn tại) bị trả về **`409 Conflict`** (`{"error": "Only BOOKED sessions can be checked in"}`) thay vì **`404 Not Found`** (`{"error": "Booking not found"}`). | Tìm booking trước để ném `404` nếu không tồn tại, rồi mới kiểm tra trạng thái:<br>`Booking booking = findBooking(bookingId);`<br>`if (booking.getStatus() != BookingStatus.BOOKED) {`<br>`  throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be checked in");`<br>`}` |
| 2 | `BookingRepository.java` (dòng 148) & `BookingService.rescheduleBooking` (dòng 317–319):<br>`bookingRepository.findByTrainerIdAndSessionDate(trainer.getId(), newDate).stream()`<br>`  .filter(other -> !other.getId().equals(booking.getId()))`<br>`  .anyMatch(other -> timesOverlap(newStartTime, newEndTime, other.getStartTime(), other.getEndTime()));` | Truy vấn tất cả booking của HLV trong `newDate` mà không lọc theo `ACTIVE_STATUSES` (`BOOKED`, `CHECKED_IN`), khiến các buổi đã `CANCELLED` vẫn chặn lịch mới. Theo `SPEC.md` Mục 5.1(3), chỉ `BOOKED` và `CHECKED_IN` mới chiếm khung giờ HLV. | Booking `#6` (HLV `#6` `Dang Mai Linh`, `2026-12-26` `18:00`–`19:00`) đã có `status = CANCELLED` nên slot này trống. Khi đổi lịch booking `#7` (`Hoang Duc Anh`, HLV `#6`, `2026-12-28` `07:00`, `BOOKED`, `reschedule_count = 0`) sang `2026-12-26` `18:00`, hệ thống chặn nhầm với **`409 Conflict`** (`"The trainer already has a session at the new time"`) dù slot hợp lệ. | Lọc theo `ACTIVE_STATUSES` bằng `findByTrainerIdAndSessionDateAndStatusIn`:<br>`bookingRepository.findByTrainerIdAndSessionDateAndStatusIn(trainer.getId(), newDate, ACTIVE_STATUSES).stream()`<br>`  .filter(other -> !other.getId().equals(booking.getId()))`<br>`  .anyMatch(other -> timesOverlap(newStartTime, newEndTime, other.getStartTime(), other.getEndTime()));` |
| 3 | `BookingService.rescheduleBooking` (dòng 324–325):<br>`int percent = reschedulePercent(newStartTime);`<br>`int fee = Math.round(booking.getPrice() * percent / 100 / 1000) * 1000;` | Toàn bộ toán hạng đều là `int`, nên phép chia nguyên `booking.getPrice() * percent / 100 / 1000` thực hiện **trước** khi gọi `Math.round(...)`, cắt cụt mọi phần dư dưới `1.000` VND (kể cả `500` VND) thay vì làm tròn nửa lên (`RoundingMode.HALF_UP`) theo `SPEC.md` Mục 5.2 & `AGENTS.md` Mục 4. | Booking `#8` (HLV `#1` `Nguyen Thu Ha`, giá `185.000` VND) đổi sang `< 12:00` (10%): phí đúng là `185.000 × 10% = 18.500` VND → phải làm tròn lên **`19.000` VND**, nhưng `185000 * 10 / 100 / 1000 = 18` chỉ thu **`18.000` VND** (thiếu `1.000` VND). Tương tự, `#8` đổi sang `17:00` (30%, `55.500`) bị tính sai thành **`55.000` VND** thay vì **`56.000` VND**; `#7` (`175.000` VND) ở mức 10% (`17.500`) bị tính **`17.000` VND** thay vì **`18.000` VND**. | Dùng số thập phân chính xác (`BigDecimal`) với `RoundingMode.HALF_UP` (không chia nguyên trước):<br>`int fee = BigDecimal.valueOf((long) booking.getPrice() * percent)`<br>`  .divide(BigDecimal.valueOf(100_000L), 0, RoundingMode.HALF_UP)`<br>`  .intValueExact() * 1000;` |

*(Tệp `sample-agent.diff` được giữ nguyên hoàn toàn không chỉnh sửa.)*

---

## 6. Tổng hợp kiểm chứng, Git và phạm vi sửa (mục 4.5)

### 6.1 Tổng hợp kết quả kiểm chứng

**Kiểm thử tự động (chạy mới và xác nhận trực tiếp):**
- **Backend Gradle tests (`.\gradlew.bat test --rerun-tasks`):** **54/54 passed** (`0` failures, `0` errors, `0` skipped) trên 8 lớp test (`BookingControllerWebMvcTest`: 2, `BookingServiceCancelTest`: 10, `BookingServiceCheckInTest`: 5, `BookingServiceClassTypeFilterTest`: 4, `BookingServiceMonthlyReportTest`: 4, `BookingServiceNoShowTest`: 6, `BookingServiceRescheduleTest`: 19, `BookingServiceSortingTest`: 4).
- **Frontend API tests (`node --test tests\bookingsApi.test.mjs`):** **5/5 passed**.
- **Frontend production build (`npm run build`):** **thành công** (`vite v5.4.21`, 32 modules transformed, `dist/` built in 538ms, 0 lỗi).
- **Kiểm tra khoảng trắng / conflict marker (`git diff --check`):** **passed** (0 lỗi).

**Kiểm chứng tích hợp & thủ công:**
- **Bền vững dữ liệu MySQL & khởi động lại backend:** **thành công** — xác nhận bảng `bookings` và `reschedule_logs` lưu/đọc ổn định qua các endpoint `GET /api/health`, `GET /api/bookings`, `GET /api/bookings/{id}`, `GET /api/reports/monthly` trên phiên bản backend/MySQL đang chạy, cùng hồ sơ kiểm thử tích hợp `#41`–`#43` trước khi dọn booking tạm.
- **Kiểm thử giao diện trình duyệt (`http://localhost:5173`):** **thành công** theo hồ sơ chạy tích hợp trước đó, không ghi nhận lỗi console hay lỗi hiển thị UI *(chưa thao tác lại trên trình duyệt trong phiên chỉ rà soát tài liệu này)*.

### 6.2 Hiện trạng Git và an toàn nộp bài

Kết quả `git log --oneline`:

```text
10e1938 (HEAD -> master) feat: add booking check-in
fcbaf23 feat: filter bookings by class type
1e2fd8c fix: sort bookings by session date, start time and id
679bc2f docs: add project specification and implementation plan
2f456e8 chore: preserve original starter-kit baseline
```

Kết quả `git diff --stat 2f456e8 HEAD` (phạm vi đã commit từ commit gốc đến `HEAD` cho chuẩn bị + mục 4.1):

```text
 AGENTS.md                                          |  35 +++
 PLAN.md                                            | 174 ++++++++++++++
 SPEC.md                                            | 256 +++++++++++++++++++++
 .../com/fitslot/controller/BookingController.java  |  11 +-
 .../com/fitslot/repository/BookingRepository.java  |   2 +-
 .../java/com/fitslot/service/BookingService.java   |  51 +++-
 .../fitslot/service/BookingServiceCheckInTest.java | 162 +++++++++++++
 .../service/BookingServiceClassTypeFilterTest.java | 204 ++++++++++++++++
 .../fitslot/service/BookingServiceSortingTest.java | 224 ++++++++++++++++++
 fitslot-booking/frontend/src/App.jsx               |  29 ++-
 fitslot-booking/frontend/src/api/bookingsApi.js    |  11 +-
 submission.md                                      |  83 +++++++
 12 files changed, 1223 insertions(+), 19 deletions(-)
```

Kết quả `git diff --stat 2f456e8` (**so với commit starter-kit gốc `2f456e8`**, bao gồm cả các commit tới `HEAD` và toàn bộ thay đổi chưa commit trên các tệp đang được track ở working tree):

```text
 AGENTS.md                                          |  35 ++
 PLAN.md                                            | 174 +++++++++
 SPEC.md                                            | 256 +++++++++++++
 .../com/fitslot/controller/BookingController.java  |  39 +-
 .../fitslot/exception/GlobalExceptionHandler.java  |  14 +
 .../src/main/java/com/fitslot/model/Booking.java   |   2 +
 .../com/fitslot/repository/BookingRepository.java  |   4 +-
 .../java/com/fitslot/service/BookingService.java   | 287 ++++++++++++++-
 .../fitslot/service/BookingServiceCheckInTest.java | 165 +++++++++
 .../service/BookingServiceClassTypeFilterTest.java | 206 +++++++++++
 .../fitslot/service/BookingServiceSortingTest.java | 226 ++++++++++++
 fitslot-booking/database/init.sql                  |  12 +
 fitslot-booking/frontend/src/App.jsx               | 402 ++++++++++++++++++++-
 fitslot-booking/frontend/src/api/bookingsApi.js    |  52 ++-
 fitslot-booking/frontend/src/styles.css            |   9 +
 submission.md                                      | 268 ++++++++++++++
 16 files changed, 2128 insertions(+), 23 deletions(-)
```

Kết quả `git diff --stat` (**các thay đổi chưa commit hiện tại so với `HEAD` `10e1938`**, trên các tệp đang được track):

```text
 .../com/fitslot/controller/BookingController.java  |  28 ++
 .../fitslot/exception/GlobalExceptionHandler.java  |  14 +
 .../src/main/java/com/fitslot/model/Booking.java   |   2 +
 .../com/fitslot/repository/BookingRepository.java  |   2 +
 .../java/com/fitslot/service/BookingService.java   | 236 ++++++++++++-
 .../fitslot/service/BookingServiceCheckInTest.java |   7 +-
 .../service/BookingServiceClassTypeFilterTest.java |   4 +-
 .../fitslot/service/BookingServiceSortingTest.java |   4 +-
 fitslot-booking/database/init.sql                  |  12 +
 fitslot-booking/frontend/src/App.jsx               | 385 ++++++++++++++++++++-
 fitslot-booking/frontend/src/api/bookingsApi.js    |  41 +++
 fitslot-booking/frontend/src/styles.css            |   9 +
 submission.md                                      | 249 +++++++++++--
 13 files changed, 947 insertions(+), 46 deletions(-)
```

*Lưu ý phạm vi thống kê trên:* `git diff --stat` chỉ thống kê các tệp đang được Git track; các tệp mới cho mục 4.2, 4.3 (`ReportController.java`, `RescheduleLog.java`, `RescheduleLogRepository.java`, 6 DTO, `BookingControllerWebMvcTest.java`, 4 lớp test service mới, `fitslot-booking/frontend/tests/bookingsApi.test.mjs`, `fitslot-booking/frontend/package-lock.json`) cùng bản nháp trung gian `problem-4.4-review-draft.md` hiện là **untracked files** trong working tree (chưa `git add`).

**Đánh giá an toàn nộp bài & phạm vi sửa:**
- Commit đầu tiên `2f456e8` bảo toàn nguyên vẹn toàn bộ starter-kit ban đầu (`35` tệp) và hiện đã có `4` commit tiến độ (`>= 3` commit).
- `fitslot-booking/.env` không bị track hoặc stage (`git ls-files fitslot-booking/.env` rỗng); `sample-agent.diff` còn nguyên vẹn (`git diff sample-agent.diff` rỗng); `node_modules/`, `.gradle/`, `build/`, `dist/` đã được loại trừ trong `.gitignore` và không bị stage; không có tệp rác hay script kiểm thử tạm trong repository.
- **Việc cần hoàn tất trước khi nộp:** loại bỏ/không stage bản nháp trung gian `problem-4.4-review-draft.md` khỏi repository cuối cùng, commit toàn bộ phần triển khai 4.2, 4.3 và bản cập nhật `submission.md`, sau đó tạo/gắn remote GitHub (`git remote add`), push và điền link repository vào phần đầu `submission.md`.
