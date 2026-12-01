# Bài làm CinemaBox – Database + Backend

Họ tên: Trần Hữu Nhật
Mã sinh viên:PTIT-HN-084
Lớp: HN-KS24-CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/bookings/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Kết hợp khoá công bằng ở tầng ứng dụng theo từng suất chiếu (`ConcurrentHashMap<Long, ReentrantLock>` với `fair = true` trong `BookingService`) bao bên ngoài transaction (`BookingTxService`), kết hợp khoá bi quan `SELECT ... FOR UPDATE` (`@Lock(LockModeType.PESSIMISTIC_WRITE)` ở `ShowtimeRepository.findByIdWithLock`) bên trong `@Transactional`, và ràng buộc `CONSTRAINT ck_showtimes_available_seats CHECK (available_seats >= 0)` trong `schema.sql`. Hai suất chiếu khác nhau dùng hai `ReentrantLock` độc lập nên chạy song song, còn các luồng tranh chấp cùng một suất xếp hàng FIFO ngoài transaction nên không giữ kết nối HikariCP và không gặp `LOCK_TIMEOUT` khi chờ cổng thanh toán (~80 ms). Transaction luôn commit xong trong `BookingTxService` trước khi `BookingService` nhả lock nên luồng sau luôn đọc đúng số ghế mới nhất. Cách này đã được kiểm chứng bằng các bài test đa luồng (`TestRestTemplate` + `ExecutorService` + `CountDownLatch`) trên 1 suất, 2 suất, huỷ vé đồng thời và đặt hỗn hợp với giao dịch lỗi thanh toán trong `BookingPhase2Test`.

### Cách bạn hoàn tác khi thanh toán lỗi

`BookingTxService.createBookingInTx` chạy trong `@Transactional`: khoá hàng suất chiếu, kiểm tra đủ ghế, tính `totalAmount` (giảm 15% làm tròn xuống cho hạng `GOLD`), rồi gọi `PaymentGateway.charge(customerId, totalAmount)`. Chỉ khi cổng thanh toán trả về `paymentRef` thành công thì mới trừ `available_seats` của `Showtime` và lưu `Booking` trạng thái `CONFIRMED`. Khi `PaymentGateway.charge` ném `PaymentFailedException`, Spring tự động rollback toàn bộ transaction nên không có thay đổi nào được ghi xuống bảng `showtimes` hay `bookings`, đồng thời `GlobalExceptionHandler` bắt `PaymentFailedException` để trả về HTTP `402` với `error = "PAYMENT_FAILED"` đúng chuẩn `ApiError`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Lớp test: `vn.rikkei.cinemabox.BookingPhase2Test` (`@SpringBootTest(webEnvironment = RANDOM_PORT)`, dùng `TestRestTemplate` và `JdbcTemplate`):

- `createBookingStandardAndGoldDiscountAndBoundary()`: kiểm tra đặt vé hạng `STANDARD` trả `201` đủ 8 trường JSON (gồm `paymentRef` và `createdAt` định dạng `yyyy-MM-dd'T'HH:mm:ss`), giảm 15% làm tròn xuống tới đồng cho hạng `GOLD`, đặt đúng hết số ghế còn lại và trả `409 NOT_ENOUGH_SEATS` khi đã hết ghế.
- `createBookingValidationBadRequestAndNotFound()`: kiểm tra thiếu trường / `quantity` ngoài `[1, 8]` trả `400 VALIDATION_FAILED` kèm `details`; JSON lỗi hoặc sai kiểu trả `400 BAD_REQUEST`; `customerId` / `showtimeId` không tồn tại trả `404 NOT_FOUND` và không làm thay đổi dữ liệu.
- `paymentFailedRollsBackAllChanges()`: kiểm tra giao dịch vượt hạn mức `1.000.000` đồng bị `FakePaymentGateway` từ chối trả `402 PAYMENT_FAILED`, `available_seats` giữ nguyên và không có vé `CONFIRMED` nào được tạo.
- `databaseConstraintRejectsNegativeAvailableSeats()`: kiểm tra trực tiếp ràng buộc `CHECK (available_seats >= 0)` trong H2 từ chối câu lệnh cập nhật `available_seats` thành giá trị âm.
- `cancelBookingFlowAndErrorsAndConcurrency()`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển trạng thái sang `CANCELLED`, trả `200` đúng cấu trúc `BookingResponse`, trả lại ghế có thể đặt lại, kiểm tra huỷ đồng thời cùng một vé chỉ có 1 request `200` và các request khác nhận `409 INVALID_STATE`, vé không tồn tại trả `404 NOT_FOUND`, id sai kiểu trả `400 BAD_REQUEST`.
- `concurrentBookingsSingleShowtimeNeverOversellsOrFalselyRejects()`: 25 luồng đồng thời đặt vào 1 suất 10 ghế — đúng 10 thành công (`201`), 15 `409 NOT_ENOUGH_SEATS`, `available_seats = 0`, tổng vé `CONFIRMED` bằng 10 và đều có `payment_ref`.
- `concurrentBookingsTwoShowtimesIndependentAndExact()`: 20 luồng đồng thời đặt vào 2 suất chiếu khác nhau — không suất nào bán vượt, số ghế còn lại khớp tổng vé đã bán trên từng suất.
- `concurrentMixedValidAndPaymentFailuresKeepDataAndStatusCodesExact()`: đặt đồng thời hỗn hợp vé hợp lệ và vé bị từ chối thanh toán (`> 1.000.000` đồng) ở cả trường hợp ghế sát nút lẫn dư ghế — vé lỗi thanh toán không làm vé hợp lệ bị từ chối nhầm `409`, mã trả về (`201` / `402` / `409`) và số ghế cuối cùng đều chính xác.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Thiết kế cơ chế chống bán vượt vé khi nhiều luồng gọi `POST /api/bookings` và chờ `FakePaymentGateway` 80 ms | Gợi ý tách `BookingTxService` (`@Transactional` + `PESSIMISTIC_WRITE`) được bọc bởi `ReentrantLock(true)` theo `showtimeId` trong `BookingService`; cân nhắc phương án trừ ghế trước rồi bù trừ nhưng cảnh báo nguy cơ từ chối nhầm `409` khi vé lỗi thanh toán đang giữ tạm ghế | **Giữ** mô hình `ReentrantLock` ngoài transaction + `PESSIMISTIC_WRITE` trong transaction; **bỏ** phương án giữ ghế tạm rồi bù trừ. Đã kiểm chứng bằng test `concurrentMixedValidAndPaymentFailuresKeepDataAndStatusCodesExact` và `concurrentBookingsSingleShowtimeNeverOversellsOrFalselyRejects`: cả khi trộn request lỗi thanh toán, toàn bộ request hợp lệ vẫn đặt hết được ghế và không timeout H2/HikariCP |
| 2 | Xử lý rollback khi `PaymentGateway.charge()` ném `PaymentFailedException` và ánh xạ mã lỗi API chuẩn `ApiError` | Gợi ý giữ luồng kiểm tra ghế + `charge()` + trừ ghế + lưu vé trong `@Transactional`, chỉ ghi thay đổi sau khi `charge()` thành công, đồng thời thêm `NotEnoughSeatsException`, `InvalidStateException` và các handler trong `GlobalExceptionHandler` | **Giữ** toàn bộ và rà soát thứ tự gọi để không làm bẩn dữ liệu nếu có test chạy trong `@Transactional`. Kiểm chứng bằng `paymentFailedRollsBackAllChanges` và `createBookingValidationBadRequestAndNotFound`: trả đúng `402 PAYMENT_FAILED`, `409 NOT_ENOUGH_SEATS`, `400 VALIDATION_FAILED`, `404 NOT_FOUND` |
| 3 | Triển khai phần nâng cao: huỷ vé an toàn đồng thời, ràng buộc DB `available_seats >= 0`, và viết bộ test JUnit 5 cho Pha 2 | Gợi ý thêm `CHECK (available_seats >= 0)` trong `schema.sql`, endpoint `POST /api/bookings/{id}/cancel` dùng chung `ReentrantLock` theo `showtimeId` + `findByIdWithLock` trên `Booking`, và viết `BookingPhase2Test` dùng `RANDOM_PORT` + `TestRestTemplate` | **Giữ** và **sửa** `Booking.java` từ package `bookintg` về `booking` cho đồng bộ thư mục dự án, đồng thời bổ sung dọn dữ liệu test ở `@AfterEach` trong `BookingPhase2Test` để không ảnh hưởng dữ liệu mẫu của `Phase1Test`. Kiểm chứng bằng `./gradlew test --rerun-tasks` (tất cả 20 test ở 3 lớp `TuKiemTraTest`, `Phase1Test`, `BookingPhase2Test` đều xanh) và `./gradlew bootJar` thành công |
