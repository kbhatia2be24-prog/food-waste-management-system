package com.fwms.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
 * The mess selector in the admin top bar. Two messes with deliberately different figures, so a
 * screen that quietly ignores the selection shows up as the wrong number rather than as a number
 * that merely looks plausible. The first version of these screens passed the selection to one page
 * out of ten, and the one page it did reach treated "all messes" as whichever mess sorted first;
 * both faults are invisible with a single mess in the fixture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("The mess selector")
class MessFilterIntegrationTest {

    private static final String ADMIN_EMAIL = "admin.filter@fwms.local";
    private static final String PASSWORD = "Admin@1234";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void seed() throws Exception {
        TestData.clear(jdbcTemplate);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        String hash = passwordEncoder.encode(PASSWORD);

        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students,"
                + " active, created_at, updated_at) VALUES (1, 'Hostel A Mess', 'North', 60.00, 300,"
                + " TRUE, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students,"
                + " active, created_at, updated_at) VALUES (2, 'Hostel B Mess', 'East', 50.00, 200,"
                + " TRUE, ?, ?)", now, now);

        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                + " active, created_at, updated_at) VALUES (1, 'Priya Menon', ?, ?, 'ADMIN', NULL,"
                + " TRUE, ?, ?)", ADMIN_EMAIL, hash, now, now);

        // Two students in Hostel A, one in Hostel B: the roster counts have to differ.
        enrol(2, 1, "a.one@fwms.local", "R-A1", 1L);
        enrol(3, 2, "a.two@fwms.local", "R-A2", 1L);
        enrol(4, 3, "b.one@fwms.local", "R-B1", 2L);

        jdbcTemplate.update("INSERT INTO food_items (id, name, category, active, created_at,"
                + " updated_at) VALUES (1, 'Rice', 'MAIN', TRUE, ?, ?)", now, now);

        // Hostel A wastes 30 kg of the 100 kg it cooks, Hostel B wastes 5 kg of 50.
        LocalDate day = LocalDate.now().minusDays(2);
        meal(1, 1L, day, 300);
        meal(2, 2L, day, 200);
        prepared(1, 1L, 100.0);
        prepared(2, 2L, 50.0);
        served(1, 1L, 65.0, 280);
        served(2, 2L, 44.0, 190);
        wasted(1, 1L, 30.0);
        wasted(2, 2L, 5.0);

        // One meal today in each mess as well, since the forecast grid only looks forward.
        meal(3, 1L, LocalDate.now(), 300);
        meal(4, 2L, LocalDate.now(), 200);

        jdbcTemplate.update("INSERT INTO ngos (id, name, contact_person, phone, email, city,"
                + " active, created_at, updated_at) VALUES (1, 'Annadaan Trust', 'Ravi',"
                + " '9000000000', 'ngo@fwms.local', 'Patiala', TRUE, ?, ?)", now, now);
        // Two offers from Hostel A, one from Hostel B.
        donation(1, 1L, 1L);
        donation(2, 1L, 1L);
        donation(3, 2L, 2L);

        token = tokenFor(ADMIN_EMAIL);
    }

    private void enrol(long userId, long studentId, String email, String roll, Long messId) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (?, ?, ?, ?, 'STUDENT', ?, TRUE, ?, ?)",
                userId, "Student " + roll, email, passwordEncoder.encode(PASSWORD), messId, now, now);
        jdbcTemplate.update("INSERT INTO students (id, user_id, mess_id, roll_number, hostel,"
                        + " year_of_study, active, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 'Hostel', 2, TRUE, ?, ?)",
                studentId, userId, messId, roll, now, now);
    }

    private void meal(long id, Long messId, LocalDate date, int registered) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO meal (id, mess_id, meal_date, meal_type, event_type,"
                        + " registered_students, booking_cutoff_at, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'LUNCH', 'NONE', ?, ?, ?, ?)",
                id, messId, date, registered, now, now, now);
    }

    private void prepared(long id, Long mealId, double kg) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO daily_food_preparation (id, meal_id, food_item_id,"
                        + " prepared_qty_kg, recorded_by, created_at, updated_at)"
                        + " VALUES (?, ?, 1, ?, 1, ?, ?)", id, mealId, kg, now, now);
    }

    private void served(long id, Long mealId, double kg, int students) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO food_consumption (id, meal_id, served_qty_kg,"
                        + " students_served, bookings_count, recorded_by, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, ?, 1, ?, ?)",
                id, mealId, kg, students, students, now, now);
    }

    private void wasted(long id, Long mealId, double kg) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO food_waste (id, meal_id, food_item_id, waste_type,"
                        + " quantity_kg, recorded_by, created_at, updated_at)"
                        + " VALUES (?, ?, 1, 'PLATE', ?, 1, ?, ?)", id, mealId, kg, now, now);
    }

    private void donation(long id, Long messId, Long mealId) {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO donations (id, mess_id, meal_id, food_description,"
                        + " quantity_kg, available_until, pickup_location, status, reported_at,"
                        + " reported_by, created_at, updated_at)"
                        + " VALUES (?, ?, ?, 'Surplus rice', 8.0, ?, 'Gate', 'REPORTED', ?, 1, ?, ?)",
                id, messId, mealId, now, now, now, now);
    }

    @Test
    @DisplayName("names one mess and the dashboard answers for that mess alone")
    void overviewFollowsTheSelection() throws Exception {
        JsonNode all = json(authed(get("/api/admin/overview")).andExpect(status().isOk()));
        assertThat(all.get("messes")).hasSize(2);
        double combined = all.get("combined").get("wastedKg").asDouble();
        assertThat(combined).isEqualTo(35.0);

        JsonNode a = json(authed(get("/api/admin/overview").param("messId", "1")));
        assertThat(a.get("messes")).hasSize(1);
        assertThat(a.get("messes").get(0).get("messName").asText()).isEqualTo("Hostel A Mess");
        assertThat(a.get("combined").get("wastedKg").asDouble()).isEqualTo(30.0);

        JsonNode b = json(authed(get("/api/admin/overview").param("messId", "2")));
        assertThat(b.get("messes").get(0).get("messName").asText()).isEqualTo("Hostel B Mess");
        assertThat(b.get("combined").get("wastedKg").asDouble()).isEqualTo(5.0);

        // The cost column uses each mess's own rate, so a filtered total cannot be a share of the whole.
        assertThat(a.get("combined").get("wasteCostInr").asDouble()).isEqualTo(30.0 * 60.00);
        assertThat(b.get("combined").get("wasteCostInr").asDouble()).isEqualTo(5.0 * 50.00);
    }

    @Test
    @DisplayName("each mess keeps its own impact figures inside one combined answer")
    void perMessImpactIsNotTheCombinedImpact() throws Exception {
        JsonNode all = json(authed(get("/api/admin/overview")).andExpect(status().isOk()));

        // Hostel A wastes 30 kg across 280 diners, Hostel B 5 kg across 190: the per-student
        // figures must differ between the cards, and neither may be the campus average.
        double perStudentA = all.get("messes").get(0).get("overview").get("wastePerStudentAfterKg").asDouble();
        double perStudentB = all.get("messes").get(1).get("overview").get("wastePerStudentAfterKg").asDouble();
        assertThat(perStudentA).isNotEqualTo(perStudentB);
        assertThat(perStudentA).isGreaterThan(perStudentB);

        // And the figure on a card matches what asking for that mess on its own returns.
        JsonNode a = json(authed(get("/api/admin/overview").param("messId", "1")));
        assertThat(a.get("impact").get("wastePerStudentAfterKg").asDouble()).isEqualTo(perStudentA);
    }

    @Test
    @DisplayName("filters the roster, the donation board and the anomaly scan")
    void listsFollowTheSelection() throws Exception {
        authed(get("/api/admin/students")).andExpect(jsonPath("$.length()").value(3));
        authed(get("/api/admin/students").param("messId", "1"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].messName").value("Hostel A Mess"));
        authed(get("/api/admin/students").param("messId", "2"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].messName").value("Hostel B Mess"));

        authed(get("/api/admin/donations")).andExpect(jsonPath("$.length()").value(3));
        authed(get("/api/admin/donations").param("messId", "1")).andExpect(jsonPath("$.length()").value(2));
        authed(get("/api/admin/donations").param("messId", "2")).andExpect(jsonPath("$.length()").value(1));

        JsonNode scanned = json(authed(get("/api/admin/anomalies")));
        JsonNode scannedA = json(authed(get("/api/admin/anomalies").param("messId", "1")));
        assertThat(scanned.size()).isEqualTo(2);
        assertThat(scannedA.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("no mess named means every mess, not the first one")
    void allMessesMeansAllMesses() throws Exception {
        JsonNode all = json(authed(get("/api/admin/forecast").param("days", "1")));
        JsonNode one = json(authed(get("/api/admin/forecast").param("days", "1").param("messId", "1")));

        // One meal today in each of the two messes, so the unfiltered grid is twice the size.
        assertThat(one.size()).isEqualTo(1);
        assertThat(all.size()).isEqualTo(one.size() * 2);
        assertThat(messNamesIn(all)).containsExactlyInAnyOrder("Hostel A Mess", "Hostel B Mess");
        assertThat(messNamesIn(one)).containsExactly("Hostel A Mess");
    }

    private static java.util.Set<String> messNamesIn(JsonNode cells) {
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        cells.forEach(cell -> names.add(cell.get("messName").asText()));
        return names;
    }

    private JsonNode json(ResultActions actions) throws Exception {
        return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private ResultActions authed(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String tokenFor(String email) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("token").asText();
    }
}
