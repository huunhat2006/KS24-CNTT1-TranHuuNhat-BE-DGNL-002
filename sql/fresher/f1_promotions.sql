-- F1. Lệnh CREATE TABLE promotions (xem đề). Chỉ tạo bảng promotions, không sửa bảng có sẵn.
CREATE TABLE promotions (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    code             VARCHAR(20) NOT NULL UNIQUE,
    discount_percent INT         NOT NULL,
    movie_id         BIGINT,
    valid_from       DATE        NOT NULL,
    valid_to         DATE        NOT NULL,
    created_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_promotions_movie FOREIGN KEY (movie_id) REFERENCES movies (id),
    CONSTRAINT chk_promotions_discount CHECK (discount_percent >= 1 AND discount_percent <= 50),
    CONSTRAINT chk_promotions_dates CHECK (valid_to >= valid_from)
);
