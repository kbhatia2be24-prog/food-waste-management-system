package com.fwms.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwms.support.TestData;
import java.sql.Timestamp;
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
 * The administrator's screens: the registers they edit, the health panel, the audit trail and the
 * two CSV exports. It also pins down what the model screens do while the prediction service is not
 * running, which is the state the whole system has to work in until that service ships.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("The administrator's screens")
class AdminFlowIntegrationTest {

    private static final String ADMIN_EMAIL = "admin.test@fwms.local";
    private static final String MANAGER_EMAIL = "manager.test@fwms.local";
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
                + " active, created_at, updated_at) VALUES (1, 'Hostel A Mess', 'North', 60.00, 800,"
                + " TRUE, ?, ?)", now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (1, 'Priya Menon', ?, ?, 'ADMIN',"
                        + " NULL, TRUE, ?, ?)", ADMIN_EMAIL, hash, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id,"
                        + " active, created_at, updated_at) VALUES (2, 'Rahul Nair', ?, ?,"
                        + " 'MESS_MANAGER', 1, TRUE, ?, ?)", MANAGER_EMAIL, hash, now, now);

        token = tokenFor(ADMIN_EMAIL);
    }

    @Test
    @DisplayName("a mess can be added and then corrected")
    void messesCanBeManaged() throws Exception {
        authed(post("/api/admin/messes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Hostel C Mess\",\"registeredStudents\":450,\"costPerKg\":55.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Hostel C Mess"))
                .andExpect(jsonPath("$.registeredStudents").value(450))
                // The form does not ask for a location, so the name stands in rather than failing.
                .andExpect(jsonPath("$.location").value("Hostel C Mess"));

        Long newId = jdbcTemplate.queryForObject(
                "SELECT id FROM mess WHERE name = 'Hostel C Mess'", Long.class);

        authed(put("/api/admin/messes/" + newId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"registeredStudents\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredStudents").value(500))
                // A partial update leaves everything it did not mention alone.
                .andExpect(jsonPath("$.costPerKg").value(55.5));

        authed(get("/api/admin/messes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("a mess name cannot be used twice")
    void duplicateMessNamesAreRefused() throws Exception {
        authed(post("/api/admin/messes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Hostel A Mess\",\"registeredStudents\":100,\"costPerKg\":50}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("an enrolled student can sign in, be moved and be deactivated")
    void studentsCanBeManaged() throws Exception {
        authed(post("/api/admin/students")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Dev Patel\",\"email\":\"dev@fwms.local\","
                        + "\"password\":\"Student@123\",\"rollNumber\":\"CS21B099\",\"messId\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rollNumber").value("CS21B099"))
                .andExpect(jsonPath("$.messName").value("Hostel A Mess"))
                .andExpect(jsonPath("$.active").value(true));

        // The password the admin set actually works, so the account is usable immediately.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dev@fwms.local\",\"password\":\"Student@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.user.messName").value("Hostel A Mess"));

        Long studentId = jdbcTemplate.queryForObject(
                "SELECT id FROM students WHERE roll_number = 'CS21B099'", Long.class);

        authed(put("/api/admin/students/" + studentId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Deactivating has to reach the sign-in check, not just the student record.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dev@fwms.local\",\"password\":\"Student@123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("an email or roll number already in use is refused")
    void duplicateStudentsAreRefused() throws Exception {
        String body = "{\"name\":\"Dev Patel\",\"email\":\"dev@fwms.local\","
                + "\"password\":\"Student@123\",\"rollNumber\":\"CS21B099\",\"messId\":1}";
        authed(post("/api/admin/students").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        authed(post("/api/admin/students").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        authed(post("/api/admin/students")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Other\",\"email\":\"other@fwms.local\","
                        + "\"password\":\"Student@123\",\"rollNumber\":\"CS21B099\",\"messId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("the health panel reports the counts and says the model service is down")
    void healthPanelReportsTheTruth() throws Exception {
        authed(get("/api/admin/system-health"))
                .andExpect(status().isOk())
                // Nothing is serving /health in a test, and the panel says so rather than pretending.
                .andExpect(jsonPath("$.mlServiceUp").value(false))
                .andExpect(jsonPath("$.recordCounts.messes").value(1))
                .andExpect(jsonPath("$.recordCounts.users").value(2));
    }

    @Test
    @DisplayName("the model screens degrade to a readable answer while the service is unreachable")
    void modelScreensDegradeGracefully() throws Exception {
        authed(get("/api/admin/ml/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trained_at").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("not reachable")));

        // Retraining is a real request to a real service; with none there it fails honestly.
        authed(post("/api/admin/ml/retrain"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message")
                        .value(org.hamcrest.Matchers.containsString("did not answer")));
    }

    @Test
    @DisplayName("the audit log records the admin's own edits and can be filtered")
    void theAuditLogIsWrittenAndFiltered() throws Exception {
        authed(post("/api/admin/messes")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Hostel D Mess\",\"registeredStudents\":200,\"costPerKg\":48}"))
                .andExpect(status().isOk());

        authed(get("/api/admin/audit-log"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.action == 'CREATE_MESS')].userName")
                        .value(org.hamcrest.Matchers.hasItem("Priya Menon")));

        authed(get("/api/admin/audit-log").param("action", "CREATE_MESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].entity").value("Mess"))
                .andExpect(jsonPath("$[0].details").value("Hostel D Mess"));

        authed(get("/api/admin/audit-log").param("role", "STUDENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("both CSV reports come back with headers and a row per mess")
    void reportsExport() throws Exception {
        String operational = authed(get("/api/admin/reports/operational.csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(operational).startsWith("mess,date,meal");

        String financial = authed(get("/api/admin/reports/financial.csv"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(financial).startsWith("mess,cost_per_kg_inr");
        assertThat(financial).contains("\"Hostel A Mess\"");

        authed(get("/api/admin/reports/nonsense.csv"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("the cross-mess overview, forecast and anomaly screens all answer")
    void theOverviewScreensAnswer() throws Exception {
        authed(get("/api/admin/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messes.length()").value(1))
                .andExpect(jsonPath("$.messes[0].messName").value("Hostel A Mess"))
                .andExpect(jsonPath("$.combined").exists())
                .andExpect(jsonPath("$.impact").exists())
                .andExpect(jsonPath("$.leaderboard").exists());

        for (String path : new String[] { "predictions", "forecast", "anomalies", "donations",
                "analytics/monthly-trend", "analytics/predicted-vs-actual" }) {
            authed(get("/api/admin/" + path)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("a manager's token cannot reach the admin endpoints")
    void managersAreKeptOut() throws Exception {
        String managerToken = tokenFor(MANAGER_EMAIL);
        mockMvc.perform(get("/api/admin/messes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"email\":\"x@y.z\",\"password\":\"P@ssw0rd1\","
                                + "\"rollNumber\":\"X1\",\"messId\":1}"))
                .andExpect(status().isForbidden());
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
