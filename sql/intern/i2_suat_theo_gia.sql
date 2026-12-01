-- I2. Suất chiếu giá từ 90.000 đến 110.000 còn ghế (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
SELECT m.title AS title,
       r.name AS room_name,
       s.start_time AS start_time,
       s.price AS price
FROM showtimes s
JOIN movies m ON s.movie_id = m.id
JOIN rooms r ON s.room_id = r.id
WHERE s.price BETWEEN 90000 AND 110000
  AND s.available_seats >= 1
ORDER BY s.price DESC, s.start_time ASC;
