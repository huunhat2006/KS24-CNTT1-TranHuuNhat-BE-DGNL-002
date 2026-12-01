-- F3. Phim bán chạy (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title AS title,
       COUNT(b.id) AS so_luot_dat,
       SUM(b.quantity) AS tong_ve
FROM movies m
JOIN showtimes s ON s.movie_id = m.id
JOIN bookings b ON b.showtime_id = s.id
WHERE b.status = 'CONFIRMED'
GROUP BY m.id, m.title
HAVING COUNT(b.id) >= 2
ORDER BY tong_ve DESC, title ASC;
