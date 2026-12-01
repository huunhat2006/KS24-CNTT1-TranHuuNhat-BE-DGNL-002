package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class Phase1Test {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String readSql(String relativePath) throws Exception {
        String content = Files.readString(Path.of("sql", relativePath), StandardCharsets.UTF_8);
        return content.replaceAll("(?m)^--.*$", "").trim().replaceAll(";$", "");
    }

    @Test
    void sqlInternI1PhimDai() throws Exception {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(readSql("intern/i1_phim_dai.sql"));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("TITLE", "GENRE", "DURATION_MIN");
        assertThat(rows).extracting(r -> r.get("TITLE"))
                .containsExactly("Lời Hứa Năm Ấy", "Ba Chàng Ngốc Ở Đà Lạt", "Nụ Cười Mùa Thu");
    }

    @Test
    void sqlInternI2SuatTheoGia() throws Exception {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(readSql("intern/i2_suat_theo_gia.sql"));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("TITLE", "ROOM_NAME", "START_TIME", "PRICE");
        assertThat(rows).extracting(r -> ((Number) r.get("PRICE")).longValue())
                .containsExactly(110000L, 100000L, 90000L);
    }

    @Test
    void sqlInternI3VeDaHuy() throws Exception {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(readSql("intern/i3_ve_da_huy.sql"));
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).keySet())
                .containsExactlyInAnyOrder("BOOKING_ID", "FULL_NAME", "EMAIL", "TITLE", "CREATED_AT");
        assertThat(rows).extracting(r -> ((Number) r.get("BOOKING_ID")).longValue())
                .containsExactly(8L, 3L);
    }

    @Test
    void sqlFresherF1PromotionsConstraints() throws Exception {
        String createSql = readSql("fresher/f1_promotions.sql");
        jdbcTemplate.execute("DROP TABLE IF EXISTS promotions");
        try {
            jdbcTemplate.execute(createSql);

            // Valid with movie_id = NULL and default created_at
            jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to) VALUES (?, ?, ?, ?, ?)",
                    "ALL10", 10, null, "2026-12-01", "2026-12-31");

            // Valid with real movie_id and valid_to == valid_from
            jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to) VALUES (?, ?, ?, ?, ?)",
                    "MOV50", 50, 1L, "2026-12-01", "2026-12-01");

            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM promotions WHERE created_at IS NOT NULL", Integer.class);
            assertThat(count).isEqualTo(2);

            // Duplicate code
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, valid_from, valid_to) VALUES (?, ?, ?, ?)",
                    "ALL10", 20, "2026-12-01", "2026-12-02"))
                    .isInstanceOf(DataAccessException.class);

            // Code > 20 chars
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, valid_from, valid_to) VALUES (?, ?, ?, ?)",
                    "123456789012345678901", 20, "2026-12-01", "2026-12-02"))
                    .isInstanceOf(DataAccessException.class);

            // discount_percent out of [1, 50]
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, valid_from, valid_to) VALUES (?, ?, ?, ?)",
                    "ZERO", 0, "2026-12-01", "2026-12-02"))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, valid_from, valid_to) VALUES (?, ?, ?, ?)",
                    "OVER50", 51, "2026-12-01", "2026-12-02"))
                    .isInstanceOf(DataAccessException.class);

            // Non-existent movie_id
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to) VALUES (?, ?, ?, ?, ?)",
                    "BADMOV", 15, 9999L, "2026-12-01", "2026-12-02"))
                    .isInstanceOf(DataAccessException.class);

            // valid_to < valid_from
            assertThatThrownBy(() -> jdbcTemplate.update(
                    "INSERT INTO promotions (code, discount_percent, valid_from, valid_to) VALUES (?, ?, ?, ?)",
                    "BADDATE", 15, "2026-12-10", "2026-12-09"))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS promotions");
        }
    }

    @Test
    @Transactional
    void sqlFresherF2DoanhThuTheoPhong() throws Exception {
        jdbcTemplate.update("INSERT INTO rooms (name, total_seats) VALUES (?, ?)", "Phòng Trống", 50);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList(readSql("fresher/f2_doanh_thu_theo_phong.sql"));
        assertThat(rows).hasSize(5);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("ROOM_NAME", "SO_SUAT", "DOANH_THU");

        Map<String, Object> emptyRoom = rows.get(4);
        assertThat(emptyRoom.get("ROOM_NAME")).isEqualTo("Phòng Trống");
        assertThat(((Number) emptyRoom.get("SO_SUAT")).longValue()).isEqualTo(0L);
        assertThat(((Number) emptyRoom.get("DOANH_THU")).longValue()).isEqualTo(0L);

        // Verify Phòng 1: 4 showtimes (ids 2, 6, 9, 13); CONFIRMED bookings: id 11 (540000), id 9 (550000); id 3 and 8 are CANCELLED
        Map<String, Object> phong1 = rows.stream()
                .filter(r -> "Phòng 1".equals(r.get("ROOM_NAME")))
                .findFirst()
                .orElseThrow();
        assertThat(((Number) phong1.get("SO_SUAT")).longValue()).isEqualTo(4L);
        assertThat(((Number) phong1.get("DOANH_THU")).longValue()).isEqualTo(1090000L);
    }

    @Test
    void sqlFresherF3PhimBanChay() throws Exception {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(readSql("fresher/f3_phim_ban_chay.sql"));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("TITLE", "SO_LUOT_DAT", "TONG_VE");
        assertThat(rows).extracting(r -> r.get("TITLE"))
                .containsExactly("Biệt Đội Sấm Sét", "Hành Tinh Cát Đỏ", "Nụ Cười Mùa Thu");
        assertThat(((Number) rows.get(0).get("TONG_VE")).longValue()).isEqualTo(9L);
    }

    @Test
    void getBookingDetailSuccessAndErrors() throws Exception {
        mvc.perform(get("/api/bookings/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.customerName").value("Nguyễn Văn An"))
                .andExpect(jsonPath("$.movieTitle").value("Hành Tinh Cát Đỏ"))
                .andExpect(jsonPath("$.startTime").value("2026-12-04T20:30:00"))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(180000))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        mvc.perform(get("/api/bookings/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(get("/api/bookings/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @Transactional
    void createAndGetCustomerFlow() throws Exception {
        String body = """
                {
                  "fullName": "Trần Thị Thu",
                  "email": "thu.tran@example.com",
                  "phone": "0912345678"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @Transactional
    void createCustomerValidationAndConflict() throws Exception {
        String invalidBody = """
                {
                  "fullName": "   ",
                  "email": "not-an-email",
                  "phone": "12345",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details.length()").value(4));

        String duplicateEmail = """
                {
                  "fullName": "Trùng Email",
                  "email": "AN.NGUYEN@example.com"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateEmail))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void listCustomersPaginationAndErrors() throws Exception {
        mvc.perform(get("/api/customers?page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(5))
                .andExpect(jsonPath("$.content[0].id").value(8));

        mvc.perform(get("/api/customers?page=10&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(8));

        mvc.perform(get("/api/customers?page=-1&size=5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=0&size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=0&size=21"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
