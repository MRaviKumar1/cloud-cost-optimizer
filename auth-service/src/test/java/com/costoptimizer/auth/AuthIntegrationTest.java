package com.costoptimizer.auth;

import com.costoptimizer.auth.dto.AuthDtos;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class AuthIntegrationTest {

    // Testcontainers spins up a REAL PostgreSQL container for tests
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
            .withDatabaseName("testdb")
            .withUsername("testuser")
            .withPassword("testpass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        // Disable Eureka in tests
        registry.add("eureka.client.enabled", () -> "false");
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    private static boolean seeded = false;

    @BeforeEach
    void setUp() throws Exception {
        if (!seeded) {
            // Register once; subsequent tests reuse the data
            register("Test Org", "admin@test.com", "Admin@1234");
            seeded = true;
        }
    }

    @Test
    @DisplayName("Register new org and admin user → 201 with tokens")
    void register_success() throws Exception {
        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest();
        req.setOrgName("New Company");
        req.setFullName("Jane Doe");
        req.setEmail("jane@newcompany.com");
        req.setPassword("Secret@1234");

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orgId").exists())
                .andExpect(jsonPath("$.userId").exists())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("Register duplicate email → 400 Bad Request")
    void register_duplicateEmail_fails() throws Exception {
        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest();
        req.setOrgName("Another Org");
        req.setFullName("Admin");
        req.setEmail("admin@test.com"); // already registered in setUp
        req.setPassword("Admin@1234");

        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Login with valid credentials → 200 with JWT")
    void login_success() throws Exception {
        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("admin@test.com");
        req.setPassword("Admin@1234");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("admin@test.com"))
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    @Test
    @DisplayName("Login with wrong password → 401 Unauthorized")
    void login_wrongPassword_fails() throws Exception {
        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("admin@test.com");
        req.setPassword("WrongPassword!");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Login with non-existent email → 401 Unauthorized")
    void login_unknownEmail_fails() throws Exception {
        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("nobody@nowhere.com");
        req.setPassword("Admin@1234");

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Refresh token → 200 with new access token")
    void refresh_success() throws Exception {
        // First login to get refresh token
        AuthDtos.LoginRequest login = new AuthDtos.LoginRequest();
        login.setEmail("admin@test.com");
        login.setPassword("Admin@1234");

        String loginJson = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andReturn().getResponse().getContentAsString();

        AuthDtos.AuthResponse loginRes = objectMapper.readValue(loginJson, AuthDtos.AuthResponse.class);

        // Now refresh
        AuthDtos.RefreshRequest req = new AuthDtos.RefreshRequest();
        req.setRefreshToken(loginRes.getRefreshToken());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    // ── Helper ──────────────────────────────────────────────────
    private void register(String orgName, String email, String password) throws Exception {
        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest();
        req.setOrgName(orgName);
        req.setFullName("Admin User");
        req.setEmail(email);
        req.setPassword(password);
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)));
    }
}
