package com.costoptimizer.auth.service;

import com.costoptimizer.auth.dto.AuthDtos;
import com.costoptimizer.auth.entity.Organization;
import com.costoptimizer.auth.entity.User;
import com.costoptimizer.auth.repository.OrganizationRepository;
import com.costoptimizer.auth.repository.UserRepository;
import com.costoptimizer.auth.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZonedDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository orgRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Transactional
    public AuthDtos.RegisterResponse register(AuthDtos.RegisterRequest request) {
        // Check if email is already taken
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered: " + request.getEmail());
        }

        // Create organization
        Organization org = Organization.builder()
                .name(request.getOrgName())
                .plan(Organization.Plan.FREE)
                .build();
        org = orgRepository.save(org);
        log.info("Created organization: {} ({})", org.getName(), org.getId());

        // Create admin user
        User user = User.builder()
                .orgId(org.getId())
                .email(request.getEmail())
                .fullName(request.getFullName())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(User.Role.ADMIN)
                .active(true)
                .build();
        user = userRepository.save(user);
        log.info("Created admin user: {} for org: {}", user.getEmail(), org.getId());

        // Generate tokens
        String accessToken = jwtUtil.generateAccessToken(
                user.getId(), org.getId(), user.getEmail(), user.getRole().name());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());

        AuthDtos.RegisterResponse response = new AuthDtos.RegisterResponse();
        response.setOrgId(org.getId());
        response.setUserId(user.getId());
        response.setMessage("Registration successful! Welcome to Cloud Cost Optimizer.");
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        return response;
    }

    @Transactional
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!user.isActive()) {
            throw new BadCredentialsException("Account is disabled. Contact your admin.");
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        // Update last login
        user.setLastLogin(ZonedDateTime.now());
        userRepository.save(user);

        Organization org = orgRepository.findById(user.getOrgId())
                .orElseThrow(() -> new RuntimeException("Organization not found"));

        String accessToken = jwtUtil.generateAccessToken(
                user.getId(), org.getId(), user.getEmail(), user.getRole().name());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());

        AuthDtos.AuthResponse.UserInfo userInfo = new AuthDtos.AuthResponse.UserInfo();
        userInfo.setId(user.getId());
        userInfo.setOrgId(org.getId());
        userInfo.setEmail(user.getEmail());
        userInfo.setFullName(user.getFullName());
        userInfo.setRole(user.getRole().name());
        userInfo.setOrgName(org.getName());

        AuthDtos.AuthResponse response = new AuthDtos.AuthResponse();
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        response.setExpiresIn(3600);
        response.setUser(userInfo);
        return response;
    }

    public AuthDtos.AuthResponse refreshToken(AuthDtos.RefreshRequest request) {
        String token = request.getRefreshToken();

        if (!jwtUtil.isValid(token)) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        UUID userId = jwtUtil.extractUserId(token);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("User not found"));

        Organization org = orgRepository.findById(user.getOrgId())
                .orElseThrow(() -> new RuntimeException("Organization not found"));

        String newAccessToken = jwtUtil.generateAccessToken(
                user.getId(), org.getId(), user.getEmail(), user.getRole().name());
        String newRefreshToken = jwtUtil.generateRefreshToken(user.getId());

        AuthDtos.AuthResponse response = new AuthDtos.AuthResponse();
        response.setAccessToken(newAccessToken);
        response.setRefreshToken(newRefreshToken);
        response.setExpiresIn(3600);
        return response;
    }

    public User getCurrentUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
    }
}
