package com.fwms.manager;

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

/**
 * Walks a manager's day through the real HTTP stack: open the board, publish a menu, record what
 * happened, read it back on the board, then report the surplus and clear a student's complaint.
 *
 * <p>The data is built with plain SQL rather than through the API, so the test sets up the same
 * state the seeder produces and the endpoints are the only thing under test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("The manager's day, end to end")
class ManagerFlowIntegrationTest {

    private static final String MANAGER_EMAIL = "manager.test@fwms.local";
    private static final String OTHER_MANAGER_EMAIL = "manager.other@fwms.local";
    private static final String PASSWORD = "Manager@123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long lunchId;
    private long otherMessLunchId;
    private long riceId;
    private long dalId;

    @BeforeEach
    void seed() throws Exception {
        TestData.clear(jdbcTemplate);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        String hash = passwordEncoder.encode(PASSWORD);
        LocalDate today = LocalDate.now();

        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students,"
                + " active, created_at, updated_at) VALUES (1, 'Hostel A Mess', 'North', 60.00, 800,"
                + " TRUE, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students,"
                + " active, created_at, updated_at) VALUES (2, 'Hostel B Mess', 'South', 58.00, 600,"
                + " TRUE, ?, ?)", now, now);

        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (1, 'Rahul Nair', ?, ?,"
                        + " 'MESS_MANAGER', 1, TRUE, ?, ?)", MANAGER_EMAIL, hash, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (2, 'Asha Rao', ?, ?,"
                        + " 'MESS_MANAGER', 2, TRUE, ?, ?)", OTHER_MANAGER_EMAIL, hash, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (3, 'Dev Patel',"
                        + " 'student.test@fwms.local', ?, 'STUDENT', NULL, TRUE, ?, ?)",
                hash, now, now);
        jdbcTemplate.update("INSERT INTO students (id, user_id, roll_number, hostel, mess_id,"
                + " year_of_study, active, created_at, updated_at)"
                + " VALUES (1, 3, 'CS21B001', 'Hostel A', 1, 3, TRUE, ?, ?)", now, now);

        jdbcTemplate.update("INSERT INTO food_items (id, name, category, active, created_at,"
                + " updated_at) VALUES (1, 'Jeera Rice', 'STAPLE', TRUE, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO food_items (id, name, category, active, created_at,"
                + " updated_at) VALUES (2, 'Dal Tadka', 'MAIN', TRUE, ?, ?)", now, now);
        riceId = 1L;
        dalId = 2L;

        jdbcTemplate.update("INSERT INTO ingredients (id, name, unit, created_at, updated_at)"
                + " VALUES (1, 'Rice', 'kg', ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO food_item_ingredients (id, food_item_id, ingredient_id,"
                + " qty_per_student, created_at, updated_at)"
                + " VALUES (1, 1, 1, 0.120, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO inventory (id, mess_id, ingredient_id, current_stock,"
                + " reorder_level, unit_cost, created_at, updated_at)"
                + " VALUES (1, 1, 1, 40.000, 60.000, 52.00, ?, ?)", now, now);

        jdbcTemplate.update("INSERT INTO meal (id, mess_id, meal_date, meal_type, weather,"
                        + " event_type, registered_students, booking_cutoff_at, created_at, updated_at)"
                        + " VALUES (1, 1, ?, 'LUNCH', 'SUNNY', 'NONE', 800, ?, ?, ?)",
                today, now, now, now);
        jdbcTemplate.update("INSERT INTO meal (id, mess_id, meal_date, meal_type, weather,"
                        + " event_type, registered_students, booking_cutoff_at, created_at, updated_at)"
                        + " VALUES (2, 2, ?, 'LUNCH', 'SUNNY', 'NONE', 600, ?, ?, ?)",
                today, now, now, now);
        lunchId = 1L;
        otherMessLunchId = 2L;

        jdbcTemplate.update("INSERT INTO ngos (id, name, contact_person, phone, email, city,"
                + " active, created_at, updated_at) VALUES (1, 'Annadaan Trust', 'Meera', "
                + "'9000000000', 'meera@annadaan.org', 'Pune', TRUE, ?, ?)", now, now);

        token = tokenFor(MANAGER_EMAIL);
    }

    @Test
    @DisplayName("the board asks for a forecast first, then the figures, and ends up clear")
    void theBoardTracksTheDay() throws Exception {
        // Nothing recorded yet, so the board's first ask is the forecast.
        authed(get("/api/manager/today"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mealType").value("LUNCH"))
                .andExpect(jsonPath("$[0].hasPrediction").value(false))
                .andExpect(jsonPath("$[0].nextAction").value("Request prediction"));

        // A menu has to exist before quantities can be split across dishes.
        authed(put("/api/manager/menu/" + lunchId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"foodItemIds\":[" + riceId + "," + dalId + "]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));

        authed(post("/api/manager/predictions/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + lunchId + ",\"weather\":\"RAINY\",\"eventType\":\"NONE\","
                        + "\"registered\":800,\"bookings\":600,\"previousAttendance\":580}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.predictedAttendance").value(org.hamcrest.Matchers.greaterThan(0)))
                // The model service is not running in a test, so the estimate is the honest fallback.
                .andExpect(jsonPath("$.source").value("FALLBACK"));

        authed(get("/api/manager/today"))
                .andExpect(jsonPath("$[0].hasPrediction").value(true))
                .andExpect(jsonPath("$[0].nextAction").value("Log preparation"));

        authed(post("/api/manager/daily-entry")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + lunchId + ",\"preparedKg\":200,\"studentsServed\":560,"
                        + "\"servedKg\":170,\"leftoverKg\":18,\"plateWasteKg\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preparedKg").value(200.0))
                .andExpect(jsonPath("$.wasteKg").value(27.0))
                .andExpect(jsonPath("$.actualAttendance").value(560));

        // Everything is logged and there is kitchen leftover, so the board now points at donating it.
        authed(get("/api/manager/today"))
                .andExpect(jsonPath("$[0].hasPreparation").value(true))
                .andExpect(jsonPath("$[0].hasService").value(true))
                .andExpect(jsonPath("$[0].hasWaste").value(true))
                .andExpect(jsonPath("$[0].nextAction").value("Report surplus"));

        // The two prepared rows add back to the total the manager typed, not to a rounded figure.
        Double prepared = jdbcTemplate.queryForObject(
                "SELECT SUM(prepared_qty_kg) FROM daily_food_preparation WHERE meal_id = ?",
                Double.class, lunchId);
        assertThat(prepared).isEqualTo(200.0);
    }

    @Test
    @DisplayName("re-submitting the entry corrects the day instead of doubling it")
    void resubmittingReplacesTheFigures() throws Exception {
        publishMenu();
        submitEntry(200, 170, 18, 9);
        submitEntry(180, 150, 12, 6);

        Double prepared = jdbcTemplate.queryForObject(
                "SELECT SUM(prepared_qty_kg) FROM daily_food_preparation WHERE meal_id = ?",
                Double.class, lunchId);
        Double waste = jdbcTemplate.queryForObject(
                "SELECT SUM(quantity_kg) FROM food_waste WHERE meal_id = ?", Double.class, lunchId);
        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM food_consumption WHERE meal_id = ?", Integer.class, lunchId);

        assertThat(prepared).isEqualTo(180.0);
        assertThat(waste).isEqualTo(18.0);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    @DisplayName("figures that do not add up are refused with a reason")
    void impossibleFiguresAreRefused() throws Exception {
        publishMenu();
        authed(post("/api/manager/daily-entry")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + lunchId + ",\"preparedKg\":100,\"studentsServed\":400,"
                        + "\"servedKg\":90,\"leftoverKg\":40,\"plateWasteKg\":5}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("more than what was cooked")));
    }

    @Test
    @DisplayName("an entry without a menu is refused, because quantities are stored per dish")
    void anEntryNeedsAMenu() throws Exception {
        authed(post("/api/manager/daily-entry")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + lunchId + ",\"preparedKg\":100,\"studentsServed\":400,"
                        + "\"servedKg\":90,\"leftoverKg\":5,\"plateWasteKg\":2}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("Set the menu")));
    }

    @Test
    @DisplayName("a manager cannot touch another mess's meal by changing the id")
    void anotherMessIsOutOfReach() throws Exception {
        authed(put("/api/manager/menu/" + otherMessLunchId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"foodItemIds\":[" + riceId + "]}"))
                .andExpect(status().isUnprocessableEntity());

        authed(post("/api/manager/predictions/request")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + otherMessLunchId + "}"))
                .andExpect(status().isNotFound());

        // The board only ever shows the manager's own mess, whatever is asked for.
        authed(get("/api/manager/today"))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @DisplayName("the forecast grid covers the week even where nothing has been requested")
    void theForecastGridIsNeverBlank() throws Exception {
        authed(get("/api/manager/forecast").param("days", "7"))
                .andExpect(status().isOk())
                // Only today's lunch exists in this fixture, so that is the one cell.
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].messName").value("Hostel A Mess"))
                .andExpect(jsonPath("$[0].predictedAttendance")
                        .value(org.hamcrest.Matchers.greaterThan(0)));
    }

    @Test
    @DisplayName("stock, its forecast and the purchase list all answer")
    void stockScreensAnswer() throws Exception {
        publishMenu();
        authed(get("/api/manager/inventory"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ingredient").value("Rice"))
                .andExpect(jsonPath("$[0].currentStock").value(40.0));

        authed(get("/api/manager/inventory/forecast"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].belowReorderLevel").value(true));

        // The purchase list is what still needs buying, so it is exported before the top-up.
        String csv = authed(get("/api/manager/inventory/purchase-list.csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("Rice");

        authed(post("/api/manager/inventory/1/add-stock")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentStock").value(70.0));

        // Once there is enough rice, it drops off the list.
        String afterTopUp = authed(get("/api/manager/inventory/purchase-list.csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(afterTopUp).doesNotContain("Rice");
    }

    @Test
    @DisplayName("reporting surplus notifies the NGOs and moves the offer along")
    void surplusReachesTheNgos() throws Exception {
        authed(post("/api/manager/donations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"Surplus rice and dal\",\"quantityKg\":14}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NGO_NOTIFIED"))
                .andExpect(jsonPath("$.quantityKg").value(14.0));

        Integer notified = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE recipient_ngo_id = 1", Integer.class);
        assertThat(notified).isEqualTo(1);

        Long donationId = jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM donations", Long.class);
        authed(patch("/api/manager/donations/" + donationId + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACCEPTED\",\"ngoId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.ngoName").value("Annadaan Trust"));
    }

    @Test
    @DisplayName("a student's complaint reaches the manager and can be cleared")
    void issuesAreListedAndResolved() throws Exception {
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbcTemplate.update("INSERT INTO feedback (id, meal_id, student_id, type, rating,"
                + " food_item_id, issue_category, comment, status, created_at, updated_at)"
                + " VALUES (1, 1, 1, 'ISSUE', NULL, NULL, 'QUALITY', 'The dal was cold.', 'OPEN', ?, ?)",
                now, now);

        authed(get("/api/manager/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].comment").value("The dal was cold."))
                .andExpect(jsonPath("$[0].studentName").value("Dev Patel"))
                .andExpect(jsonPath("$[0].resolved").value(false));

        authed(patch("/api/manager/issues/1/resolve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolved").value(true));
    }

    @Test
    @DisplayName("every action a manager takes lands in the audit trail")
    void actionsAreAudited() throws Exception {
        publishMenu();
        submitEntry(150, 130, 10, 5);

        Integer menuEdits = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'UPDATE_MENU'", Integer.class);
        Integer entries = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'DAILY_ENTRY'", Integer.class);
        Integer logins = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'LOGIN'", Integer.class);

        assertThat(menuEdits).isEqualTo(1);
        assertThat(entries).isEqualTo(1);
        assertThat(logins).isPositive();
    }

    @Test
    @DisplayName("the analytics screens answer even with one day of data")
    void analyticsAnswer() throws Exception {
        publishMenu();
        submitEntry(200, 170, 18, 9);

        authed(get("/api/manager/analytics/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preparedKg").value(200.0))
                .andExpect(jsonPath("$.wastedKg").value(27.0));

        authed(get("/api/manager/analytics/waste-split"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kitchenLeftoverKg").value(18.0))
                .andExpect(jsonPath("$.plateWasteKg").value(9.0));

        for (String path : new String[] { "overview-comparison", "monthly-trend",
                "predicted-vs-actual", "top-wasted-dishes", "heatmap", "recommendations" }) {
            authed(get("/api/manager/analytics/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("a student's token cannot reach the manager's endpoints")
    void studentsAreKeptOut() throws Exception {
        String studentToken = tokenFor("student.test@fwms.local");
        mockMvc.perform(get("/api/manager/today")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());
    }

    // ---- helpers ----

    private void publishMenu() throws Exception {
        authed(put("/api/manager/menu/" + lunchId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"foodItemIds\":[" + riceId + "," + dalId + "]}"))
                .andExpect(status().isOk());
    }

    private void submitEntry(double prepared, double served, double leftover, double plate)
            throws Exception {
        authed(post("/api/manager/daily-entry")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mealId\":" + lunchId + ",\"preparedKg\":" + prepared
                        + ",\"studentsServed\":500,\"servedKg\":" + served
                        + ",\"leftoverKg\":" + leftover + ",\"plateWasteKg\":" + plate + "}"))
                .andExpect(status().isOk());
    }

    private ResultActions authed(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
                                         builder) throws Exception {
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
