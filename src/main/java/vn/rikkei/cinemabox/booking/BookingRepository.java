package vn.rikkei.cinemabox.booking;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<vn.rikkei.cinemabox.bookintg.Booking, Long> {

    @Query("""
            SELECT b FROM Booking b
            JOIN FETCH b.customer
            JOIN FETCH b.showtime s
            JOIN FETCH s.movie
            WHERE b.id = :id
            """)
    Optional<vn.rikkei.cinemabox.bookintg.Booking> findDetailById(@Param("id") Long id);
}
