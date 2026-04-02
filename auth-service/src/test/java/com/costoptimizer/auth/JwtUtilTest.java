package com.costoptimizer.auth;

import com.costoptimizer.auth.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class JwtUtilTest {

    private JwtUtil jwtUtil;

    private static final String SECRET =
        "test-secret-key-that-is-long-enough-for-hmac-sha256-algorithm";
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ORG_ID  = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET, 3_600_000L, 604_800_000L);
    }

    @Test
    @DisplayName("Generated access token is valid")
    void accessToken_isValid() {
        String token = jwtUtil.generateAccessToken(USER_ID, ORG_ID, "user@test.com", "ADMIN");
        assertThat(jwtUtil.isValid(token)).isTrue();
    }

    @Test
    @DisplayName("Access token contains correct claims")
    void accessToken_correctClaims() {
        String token = jwtUtil.generateAccessToken(USER_ID, ORG_ID, "user@test.com", "ADMIN");

        assertThat(jwtUtil.extractUserId(token)).isEqualTo(USER_ID);
        assertThat(jwtUtil.extractOrgId(token)).isEqualTo(ORG_ID);
        assertThat(jwtUtil.extractRole(token)).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Refresh token is valid")
    void refreshToken_isValid() {
        String token = jwtUtil.generateRefreshToken(USER_ID);
        assertThat(jwtUtil.isValid(token)).isTrue();
        assertThat(jwtUtil.extractUserId(token)).isEqualTo(USER_ID);
    }

    @Test
    @DisplayName("Tampered token is invalid")
    void tamperedToken_isInvalid() {
        String token = jwtUtil.generateAccessToken(USER_ID, ORG_ID, "user@test.com", "ADMIN");
        String tampered = token.substring(0, token.length() - 5) + "XXXXX";
        assertThat(jwtUtil.isValid(tampered)).isFalse();
    }

    @Test
    @DisplayName("Expired token fails validation")
    void expiredToken_isInvalid() {
        // Create util with 1ms expiry
        JwtUtil shortLived = new JwtUtil(SECRET, 1L, 1L);
        String token = shortLived.generateAccessToken(USER_ID, ORG_ID, "user@test.com", "VIEWER");

        // Wait for expiry
        try { Thread.sleep(50); } catch (InterruptedException ignored) {}

        assertThat(shortLived.isValid(token)).isFalse();
    }

    @Test
    @DisplayName("Empty token is invalid")
    void emptyToken_isInvalid() {
        assertThat(jwtUtil.isValid("")).isFalse();
        assertThat(jwtUtil.isValid("not.a.jwt")).isFalse();
    }
}
