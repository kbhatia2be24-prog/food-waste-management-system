package com.fwms.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwms.support.TestData;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * A student's side of the system: see the week, book a meal, rate it afterwards, and read the
 * notifications that result. The booking cutoff is the rule worth pinning down, because it is the
 * one piece of business logic a student can argue with.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("A student's week")
class StudentFlowIntegrationTest {

    private static final String STUDENT_EMAIL = "student.test@fwms.local";
    private static final String PASSWORD = "Student@123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long futureLunchId;
    private long pastLunchId;

    @BeforeEach
    void seed() throws Exception {
        TestData.clear(jdbcTemplate);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        String hash = passwordEncoder.encode(PASSWORD);
        LocalDate today = LocalDate.now();

        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students,"
                + " active, created_at, updated_at) VALUES (1, 'Hostel A Mess', 'North', 60.00, 800,"
                + " TRUE, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (1, 'Dev Patel', ?, ?, 'STUDENT',"
                        + " NULL, TRUE, ?, ?)", STUDENT_EMAIL, hash, now, now);
        jdbcTemplate.update("INSERT INTO students (id, user_id, roll_number, hostel, mess_id,"
                + " year_of_study, active, created_at, updated_at)"
                + " VALUES (1, 1, 'CS21B001', 'Hostel A', 1, 3, TRUE, ?, ?)", now, now);

        jdbcTemplate.update("INSERT INTO food_items (id, name, category, active, created_at,"
                + " updated_at) VALUES (1, 'Jeera Rice', 'STAPLE', TRUE, ?, ?)", now, now);

        // One meal three days out, whose cutoff has not passed, and one that was served yesterday.
        Timestamp openCutoff = Timestamp.valueOf(LocalDateTime.now().plusDays(3));
        Timestamp closedCutoff = Timestamp.valueOf(LocalDateTime.now().minusDays(1).minusHours(6));
        jdbcTemplate.update("INSERT INTO meal (id, mess_id, meal_date, meal_type, weather,"
                        + " event_type, registered_students, booking_cutoff_at, created_at, updated_at)"
                        + " VALUES (1, 1, ?, 'LUNCH', 'SUNNY', 'NONE', 800, ?, ?, ?)",
                today.plusDays(3), openCutoff, now, now);
        jdbcTemplate.update("INSERT INTO meal (id, mess_id, meal_date, meal_type, weather,"
                        + " event_type, registered_students, booking_cutoff_at, created_at, updated_at)"
                        + " VALUES (2, 1, ?, 'LUNCH', 'SUNNY', 'NONE', 800, ?, ?, ?)",
                today.minusDays(1), closedCutoff, now, now);
        futureLunchId = 1L;
        pastLunchId = 2L;

        jdbcTemplate.update("INSERT INTO menu (id, meal_id, created_by, notes, created_at,"
                + " updated_at) VALUES (1, 1, NULL, NULL, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO menu_items (id, menu_id, food_item_id, created_at,"
                + " updated_at) VALUES (1, 1, 1, ?, ?)", now, now);

        token = tokenFor(STUDENT_EMAIL);
    }

    @Test
    @DisplayName("the week shows this student's own mess, with the published dishes")
    void theWeekIsListed() throws Exception {
        authed(get("/api/student/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.mealId == " + futureLunchId + ")]").exists());
    }

    @Test
    @DisplayName("a booking can be made and then withdrawn while the cutoff is open")
    void bookingsCanBeChanged() throws Exception {
        authed(put("/api/student/meals/" + futureLunchId + "/attendance")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"willAttend\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.willAttend").value(true));

        authed(put("/api/student/meals/" + futureLunchId + "/attendance")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"willAttend\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.willAttend").value(false));

        // One row per student per meal, however many times they change their mind.
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM meal_attendance WHERE meal_id = ?", Integer.class,
                futureLunchId);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    @DisplayName("a booking after the cutoff is refused with the reason")
    void lateBookingsAreRefused() throws Exception {
        authed(put("/api/student/meals/" + pastLunchId + "/attendance")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"willAttend\":true}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.blankOrNullString())));
    }

    @Test
    @DisplayName("a meal can be rated once, and the second rating is refused")
    void aMealIsRatedOnce() throws Exception {
        authed(post("/api/student/meals/" + pastLunchId + "/feedback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RATING\",\"rating\":4,\"foodItemId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rating").value(4));

        authed(post("/api/student/meals/" + pastLunchId + "/feedback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RATING\",\"rating\":5,\"foodItemId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("a problem can be reported alongside a rating")
    void problemsCanBeReported() throws Exception {
        authed(post("/api/student/meals/" + pastLunchId + "/feedback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"ISSUE\",\"issueCategory\":\"QUALITY\","
                        + "\"comment\":\"The dal was cold.\"}"))
                .andExpect(status().isOk());

        authed(post("/api/student/meals/" + pastLunchId + "/feedback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"type\":\"RATING\",\"rating\":3,\"foodItemId\":1}"))
                .andExpect(status().isOk());

        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM feedback WHERE meal_id = ?", Integer.class, pastLunchId);
        assertThat(rows).isEqualTo(2);
    }

    @Test
    @DisplayName("history and the mess summary answer even with almost no data")
    void readOnlyScreensAnswer() throws Exception {
        authed(get("/api/student/history")).andExpect(status().isOk());
        authed(get("/api/student/mess-summary")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("notifications are listed, counted and can be marked read")
    void notificationsAreReadable() throws Exception {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO notifications (id, recipient_user_id, recipient_ngo_id,"
                + " channel, title, body, related_type, related_id, read_at, created_at, updated_at)"
                + " VALUES (1, 1, NULL, 'IN_APP', 'Menu published',"
                + " 'Tomorrow''s lunch menu is up.', 'Meal', 1, NULL, ?, ?)", now, now);

        authed(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].message")
                        .value(org.hamcrest.Matchers.containsString("Menu published")));

        authed(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(1));

        authed(patch("/api/notifications/1/read"))
                .andExpect(status().isOk());

        authed(get("/api/notifications/unread-count"))
                .andExpect(jsonPath("$.unread").value(0));
    }

    @Test
    @DisplayName("a request with no token is refused before it reaches any handler")
    void anonymousRequestsAreRefused() throws Exception {
        mockMvc.perform(get("/api/student/menu")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
    }

    // ---- helpers ----

    private ResultActions authed(MockHttpServletRequestBuilder builder) throws Exception {
        return mockMvc.perform(builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String tokenFor(String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return node.get("token").asText();
    }
}
