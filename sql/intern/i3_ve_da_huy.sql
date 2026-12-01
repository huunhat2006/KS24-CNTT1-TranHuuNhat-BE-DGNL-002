-- I3. Danh sách vé đã huỷ (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT b.id AS booking_id,
       c.full_name AS full_name,
       c.email AS email,
       m.title AS title,
       b.created_at AS created_at
FROM bookings b
JOIN customers c ON b.customer_id = c.id
JOIN showtimes s ON b.showtime_id = s.id
JOIN movies m ON s.movie_id = m.id
WHERE b.status = 'CANCELLED'
ORDER BY b.created_at DESC;
