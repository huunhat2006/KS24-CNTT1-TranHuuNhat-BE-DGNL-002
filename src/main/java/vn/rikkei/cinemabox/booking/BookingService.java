package vn.rikkei.cinemabox.booking;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final BookingTxService bookingTxService;
    private final ConcurrentHashMap<Long, ReentrantLock> showtimeLocks = new ConcurrentHashMap<>();

    public BookingService(
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            ShowtimeRepository showtimeRepository,
            BookingTxService bookingTxService) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.bookingTxService = bookingTxService;
    }

    @Transactional(readOnly = true)
    public BookingDetailResponse getById(Long id) {
        Booking booking = bookingRepository.findDetailById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));
        return BookingDetailResponse.from(booking);
    }

    public BookingResponse createBooking(CreateBookingRequest request) {
        if (!customerRepository.existsById(request.customerId())) {
            throw new ResourceNotFoundException("Không tìm thấy khách hàng id=" + request.customerId());
        }
        if (!showtimeRepository.existsById(request.showtimeId())) {
            throw new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + request.showtimeId());
        }

        ReentrantLock lock = lockForShowtime(request.showtimeId());
        lock.lock();
        try {
            return bookingTxService.createBookingInTx(
                    request.customerId(),
                    request.showtimeId(),
                    request.quantity());
        } finally {
            lock.unlock();
        }
    }

    public BookingResponse cancelBooking(Long id) {
        Long showtimeId = bookingRepository.findShowtimeIdById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));

        ReentrantLock lock = lockForShowtime(showtimeId);
        lock.lock();
        try {
            return bookingTxService.cancelBookingInTx(id, showtimeId);
        } finally {
            lock.unlock();
        }
    }

    private ReentrantLock lockForShowtime(Long showtimeId) {
        ReentrantLock lock = showtimeLocks.get(showtimeId);
        if (lock == null) {
            lock = showtimeLocks.computeIfAbsent(showtimeId, id -> new ReentrantLock(true));
        }
        return lock;
    }
}
