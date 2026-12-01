package vn.rikkei.cinemabox.booking;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

/** DTO chi tiết một vé đặt. */
public record BookingDetailResponse(
        Long id,
        String customerName,
        String movieTitle,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime startTime,
        Integer quantity,
        Long totalAmount,
        String status) {

    public static BookingDetailResponse from(vn.rikkei.cinemabox.bookintg.Booking booking) {
        return new BookingDetailResponse(
                booking.getId(),
                booking.getCustomer().getFullName(),
                booking.getShowtime().getMovie().getTitle(),
                booking.getShowtime().getStartTime(),
                booking.getQuantity(),
                booking.getTotalAmount(),
                booking.getStatus());
    }
}
