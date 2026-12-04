package com.fwms.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

/**
 * Exercises the two endpoints the React client needs before it can render anything: signing in and
 * re-reading the stored session. It runs the real security filter chain against an in-memory
 * database built by the Flyway migration, so it covers the wiring as well as the logic.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    private static final String MANAGER_EMAIL = "manager.a@fwms.local";
    private static final String STUDENT_EMAIL = "student.a1@fwms.local";
    private static final String DISABLED_EMAIL = "retired@fwms.local";
    private static final String PASSWORD = "Manager@123";
    private static final String REJECTED = "Email or password is incorrect.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void resetData() {
        TestData.clear(jdbcTemplate);

        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        String hash = passwordEncoder.encode(PASSWORD);

        jdbcTemplate.update("INSERT INTO mess (id, name, location, cost_per_kg, registered_students, active,"
                        + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                1L, "Hostel A Mess", "North campus", 64.59, 800, true, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id, active,"
                        + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                1L, "Priya Menon", "admin@fwms.local", hash, "ADMIN", null, true, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id, active,"
                        + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                2L, "Rajesh Khurana", MANAGER_EMAIL, hash, "MESS_MANAGER", 1L, true, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id, active,"
                        + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                3L, "Ananya Sharma", STUDENT_EMAIL, hash, "STUDENT", null, true, now, now);
        jdbcTemplate.update("INSERT INTO users (id, full_name, email, password_hash, role, mess_id, active,"
                        + " created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                4L, "Former Manager", DISABLED_EMAIL, hash, "MESS_MANAGER", 1L, false, now, now);
        jdbcTemplate.update("INSERT INTO students (id, user_id, roll_number, hostel, mess_id, year_of_study,"
                        + " active, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                7L, 3L, "1024030007", "Hostel A", 1L, 2, true, now, now);
    }

    @Test
    @DisplayName("a manager signs in and gets a token plus their own mess")
    void managerSignsIn() throws Exception {
        String body = mockMvc.perform(login(MANAGER_EMAIL, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.expiresAt").isString())
                .andExpect(jsonPath("$.user.id").value(2))
                .andExpect(jsonPath("$.user.fullName").value("Rajesh Khurana"))
                .andExpect(jsonPath("$.user.role").value("MESS_MANAGER"))
                .andExpect(jsonPath("$.user.messId").value(1))
                .andExpect(jsonPath("$.user.messName").value("Hostel A Mess"))
                .andExpect(jsonPath("$.user.student").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(body).get("token").asText()).isNotBlank();
    }

    @Test
    @DisplayName("an admin is scoped to no mess")
    void adminHasNoMess() throws Exception {
        mockMvc.perform(login("admin@fwms.local", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.user.messId").doesNotExist());
    }

    @Test
    @DisplayName("a student's profile carries their student record and their mess")
    void studentProfileIsComplete() throws Exception {
        mockMvc.perform(login(STUDENT_EMAIL, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.user.messId").value(1))
                .andExpect(jsonPath("$.user.messName").value("Hostel A Mess"))
                .andExpect(jsonPath("$.user.student.rollNumber").value("1024030007"))
                .andExpect(jsonPath("$.user.student.hostel").value("Hostel A"))
                .andExpect(jsonPath("$.user.student.yearOfStudy").value(2));
    }

    @Test
    @DisplayName("a wrong password, an unknown email and a disabled account are indistinguishable")
    void badCredentialsAreUniform() throws Exception {
        mockMvc.perform(login(MANAGER_EMAIL, "WrongPassword1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value(REJECTED));

        mockMvc.perform(login("nobody@fwms.local", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(REJECTED));

        mockMvc.perform(login(DISABLED_EMAIL, PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value(REJECTED));
    }

    @Test
    @DisplayName("a malformed login body comes back as field errors the form can show")
    void validationFailureNamesFields() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    @DisplayName("the token from login is accepted by /api/auth/me")
    void meReturnsTheProfileForAValidToken() throws Exception {
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor(STUDENT_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(STUDENT_EMAIL))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.student.rollNumber").value("1024030007"));
    }

    @Test
    @DisplayName("/api/auth/me refuses a missing, a garbage and a revoked token")
    void meRefusesBadTokens() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/auth/me"));

        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());

        String token = tokenFor(MANAGER_EMAIL);
        jdbcTemplate.update("UPDATE users SET active = FALSE WHERE id = 2");
        mockMvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("the browser's preflight from the frontend origin is allowed")
    void corsPreflightIsAllowed() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    @DisplayName("an origin that is not the configured frontend is refused")
    void corsRejectsOtherOrigins() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header(HttpHeaders.ORIGIN, "http://evil.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(String email,
                                                                                             String password) {
        return post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private String tokenFor(String email) throws Exception {
        String body = mockMvc.perform(login(email, PASSWORD))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = objectMapper.readTree(body);
        return node.get("token").asText();
    }
}
