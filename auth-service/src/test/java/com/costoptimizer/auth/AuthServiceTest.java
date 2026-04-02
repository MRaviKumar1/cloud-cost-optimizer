package com.costoptimizer.auth;

import com.costoptimizer.auth.dto.AuthDtos;
import com.costoptimizer.auth.entity.Organization;
import com.costoptimizer.auth.entity.User;
import com.costoptimizer.auth.repository.OrganizationRepository;
import com.costoptimizer.auth.repository.UserRepository;
import com.costoptimizer.auth.security.JwtUtil;
import com.costoptimizer.auth.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock OrganizationRepository orgRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtUtil jwtUtil;

    @InjectMocks AuthService authService;

    @Test
    @DisplayName("Register with new email creates org and user")
    void register_newEmail_success() {
        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest();
        req.setOrgName("Acme Corp");
        req.setFullName("Alice");
        req.setEmail("alice@acme.com");
        req.setPassword("Secret@123");

        when(userRepository.existsByEmail("alice@acme.com")).thenReturn(false);
        when(passwordEncoder.encode("Secret@123")).thenReturn("$2a$hashed");

        Organization savedOrg = Organization.builder()
            .id(UUID.randomUUID()).name("Acme Corp").build();
        when(orgRepository.save(any())).thenReturn(savedOrg);

        User savedUser = User.builder()
            .id(UUID.randomUUID()).orgId(savedOrg.getId())
            .email("alice@acme.com").role(User.Role.ADMIN).build();
        when(userRepository.save(any())).thenReturn(savedUser);
        when(jwtUtil.generateAccessToken(any(), any(), any(), any())).thenReturn("access-token");
        when(jwtUtil.generateRefreshToken(any())).thenReturn("refresh-token");

        AuthDtos.RegisterResponse res = authService.register(req);

        assertThat(res.getOrgId()).isEqualTo(savedOrg.getId());
        assertThat(res.getUserId()).isEqualTo(savedUser.getId());
        assertThat(res.getAccessToken()).isEqualTo("access-token");
        verify(orgRepository).save(any(Organization.class));
        verify(userRepository).save(any(User.class));
    }

    @Test
    @DisplayName("Register with duplicate email throws exception")
    void register_duplicateEmail_throws() {
        AuthDtos.RegisterRequest req = new AuthDtos.RegisterRequest();
        req.setEmail("taken@test.com");
        req.setPassword("pass");
        req.setOrgName("Org");
        req.setFullName("User");

        when(userRepository.existsByEmail("taken@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("already registered");
    }

    @Test
    @DisplayName("Login with correct credentials returns tokens")
    void login_correctCredentials_success() {
        UUID userId = UUID.randomUUID();
        UUID orgId  = UUID.randomUUID();

        User user = User.builder()
            .id(userId).orgId(orgId)
            .email("bob@test.com")
            .passwordHash("$2a$hashed")
            .role(User.Role.ANALYST)
            .active(true).build();

        Organization org = Organization.builder()
            .id(orgId).name("Bob's Org").build();

        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("bob@test.com");
        req.setPassword("MyPass@123");

        when(userRepository.findByEmail("bob@test.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("MyPass@123", "$2a$hashed")).thenReturn(true);
        when(orgRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(userRepository.save(any())).thenReturn(user);
        when(jwtUtil.generateAccessToken(any(), any(), any(), any())).thenReturn("access-jwt");
        when(jwtUtil.generateRefreshToken(any())).thenReturn("refresh-jwt");

        AuthDtos.AuthResponse res = authService.login(req);

        assertThat(res.getAccessToken()).isEqualTo("access-jwt");
        assertThat(res.getUser().getEmail()).isEqualTo("bob@test.com");
        assertThat(res.getUser().getRole()).isEqualTo("ANALYST");
    }

    @Test
    @DisplayName("Login with wrong password throws BadCredentialsException")
    void login_wrongPassword_throws() {
        User user = User.builder()
            .id(UUID.randomUUID()).orgId(UUID.randomUUID())
            .email("bob@test.com").passwordHash("$2a$hashed")
            .active(true).build();

        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("bob@test.com");
        req.setPassword("WrongPass!");

        when(userRepository.findByEmail("bob@test.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPass!", "$2a$hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(req))
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    @DisplayName("Login with inactive account throws BadCredentialsException")
    void login_inactiveAccount_throws() {
        User user = User.builder()
            .id(UUID.randomUUID()).orgId(UUID.randomUUID())
            .email("inactive@test.com").passwordHash("hash")
            .active(false).build();

        AuthDtos.LoginRequest req = new AuthDtos.LoginRequest();
        req.setEmail("inactive@test.com");
        req.setPassword("pass");

        when(userRepository.findByEmail("inactive@test.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(req))
            .isInstanceOf(BadCredentialsException.class)
            .hasMessageContaining("disabled");
    }
}
