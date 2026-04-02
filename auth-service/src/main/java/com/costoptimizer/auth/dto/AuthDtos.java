package com.costoptimizer.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

// ─── Request DTOs ─────────────────────────────────────────────

public class AuthDtos {

    @Data
    public static class RegisterRequest {
        @NotBlank(message = "Organization name is required")
        private String orgName;

        @NotBlank(message = "Full name is required")
        private String fullName;

        @Email(message = "Valid email is required")
        @NotBlank
        private String email;

        @NotBlank
        @Size(min = 8, message = "Password must be at least 8 characters")
        private String password;
    }

    @Data
    public static class LoginRequest {
        @Email @NotBlank
        private String email;

        @NotBlank
        private String password;
    }

    @Data
    public static class RefreshRequest {
        @NotBlank
        private String refreshToken;
    }

    @Data
    public static class InviteUserRequest {
        @Email @NotBlank
        private String email;

        @NotBlank
        private String fullName;

        private String role = "VIEWER";
    }

    // ─── Response DTOs ──────────────────────────────────────────

    @Data
    public static class AuthResponse {
        private String accessToken;
        private String refreshToken;
        private String tokenType = "Bearer";
        private long expiresIn;
        private UserInfo user;

        @Data
        public static class UserInfo {
            private UUID id;
            private UUID orgId;
            private String email;
            private String fullName;
            private String role;
            private String orgName;
        }
    }

    @Data
    public static class RegisterResponse {
        private UUID orgId;
        private UUID userId;
        private String message;
        private String accessToken;
        private String refreshToken;
    }

    @Data
    public static class ErrorResponse {
        private int status;
        private String error;
        private String message;
        private long timestamp = System.currentTimeMillis();

        public ErrorResponse(int status, String error, String message) {
            this.status = status;
            this.error = error;
            this.message = message;
        }
    }
}
