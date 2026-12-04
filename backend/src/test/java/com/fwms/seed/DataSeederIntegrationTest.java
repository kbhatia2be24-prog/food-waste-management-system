package com.fwms.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Loads the real generated CSVs into an in-memory database, which is the only way to know that the
 * files, the migration and the entities agree: a wrong column order, a missing foreign key or an
 * enum value the schema rejects all fail here rather than on a developer's first start.
 *
 * <p>It runs against its own H2 database so that it cannot disturb the other integration tests,
 * which share one.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fwms_seed;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "fwms.seed.enabled=true",
        "fwms.seed.dir=../database/seed"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DataSeederIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    private long count(String table) {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return value == null ? 0L : value;
    }

    @Test
    @DisplayName("every seed file is loaded, in full")
    void everyTableIsPopulated() {
        assertThat(count("mess")).isEqualTo(3);
        assertThat(count("users")).isEqualTo(1954);
        assertThat(count("students")).isEqualTo(1950);
        assertThat(count("food_items")).isEqualTo(22);
        assertThat(count("ingredients")).isEqualTo(9);
        assertThat(count("food_item_ingredients")).isEqualTo(68);
        assertThat(count("ngos")).isEqualTo(3);
        assertThat(count("inventory")).isEqualTo(27);
        assertThat(count("meal")).isEqualTo(4176);
        assertThat(count("menu")).isEqualTo(4176);
        assertThat(count("menu_items")).isEqualTo(12591);
        assertThat(count("daily_food_preparation")).isEqualTo(12376);
        assertThat(count("meal_attendance")).isEqualTo(101294);
        assertThat(count("food_consumption")).isEqualTo(4104);
        assertThat(count("food_waste")).isEqualTo(16205);
        assertThat(count("donations")).isEqualTo(45);
    }

    @Test
    @DisplayName("the seeded demo accounts can actually sign in")
    void seededAccountsCanSignIn() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"manager.a@fwms.local\",\"password\":\"Manager@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("MESS_MANAGER"))
                .andExpect(jsonPath("$.user.messName").value("Hostel A Mess"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@fwms.local\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    @Test
    @DisplayName("a seeded student resolves to their mess and student record")
    void seededStudentHasFullProfile() throws Exception {
        String email = jdbcTemplate.queryForObject(
                "SELECT u.email FROM users u JOIN students s ON s.user_id = u.id ORDER BY s.id LIMIT 1",
                String.class);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Student@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.user.student.rollNumber").isString())
                .andExpect(jsonPath("$.user.messName").isString());
    }

    @Test
    @DisplayName("enum-backed columns round-trip through the entities")
    void enumColumnsAreReadable() {
        // If any CSV value fell outside the Java enums, reading these back would fail.
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT waste_type FROM food_waste", String.class))
                .containsExactlyInAnyOrder("KITCHEN_LEFTOVER", "PLATE_WASTE", "SPOILAGE");
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT category FROM food_items", String.class))
                .containsExactlyInAnyOrder("BREAKFAST", "STAPLE", "MAIN", "SIDE", "DESSERT");
        assertThat(jdbcTemplate.queryForList("SELECT DISTINCT status FROM donations", String.class))
                .isSubsetOf("REPORTED", "NGO_NOTIFIED", "ACCEPTED", "PICKED_UP", "COMPLETED",
                        "CANCELLED", "EXPIRED");
    }
}
