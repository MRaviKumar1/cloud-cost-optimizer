package com.costoptimizer.gateway.config;

import com.costoptimizer.gateway.filter.JwtAuthFilter;
import org.springframework.context.annotation.Primary;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class GatewayConfig {

    private final JwtAuthFilter jwtAuthFilter;

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder) {
        return builder.routes()

            // ── Auth Service ─────────────────────────────────────
            .route("auth-service", r -> r
                .path("/api/v1/auth/**")
                .filters(f -> f
                    .filter(jwtAuthFilter.apply(new JwtAuthFilter.Config()))
                    .requestRateLimiter(c -> c
                        .setRateLimiter(redisRateLimiter())
                        .setKeyResolver(ipKeyResolver()))
                    .addResponseHeader("X-Service", "auth")
                )
                .uri("lb://auth-service"))

            // ── Analysis Service ──────────────────────────────────
            .route("analysis-service", r -> r
                .path("/api/v1/anomalies/**",
                      "/api/v1/recommendations/**",
                      "/api/v1/forecast/**",
                      "/api/v1/dashboard/**",
                      "/api/v1/analysis/**")
                .filters(f -> f
                    .filter(jwtAuthFilter.apply(new JwtAuthFilter.Config()))
                    .requestRateLimiter(c -> c
                        .setRateLimiter(redisRateLimiter())
                        .setKeyResolver(orgKeyResolver()))
                    .addResponseHeader("X-Service", "analysis")
                    .retry(c -> c
                        .setRetries(2)
                        .setMethods(HttpMethod.GET))
                )
                .uri("lb://analysis-service"))

            // ── Ingestion Service ─────────────────────────────────
            .route("ingestion-service", r -> r
                .path("/api/v1/ingestion/**", "/api/v1/costs/**")
                .filters(f -> f
                    .filter(jwtAuthFilter.apply(new JwtAuthFilter.Config()))
                    .addResponseHeader("X-Service", "ingestion")
                )
                .uri("lb://ingestion-service"))

            // ── Alert Service ─────────────────────────────────────
            .route("alert-service", r -> r
                .path("/api/v1/alerts/**", "/api/v1/budgets/**")
                .filters(f -> f
                    .filter(jwtAuthFilter.apply(new JwtAuthFilter.Config()))
                    .addResponseHeader("X-Service", "alert")
                )
                .uri("lb://alert-service"))

            // ── Report Service ────────────────────────────────────
            .route("report-service", r -> r
                .path("/api/v1/reports/**")
                .filters(f -> f
                    .filter(jwtAuthFilter.apply(new JwtAuthFilter.Config()))
                    .addResponseHeader("X-Service", "report")
                )
                .uri("lb://report-service"))

            .build();
    }

    // Rate limiter: 60 requests/min burst, 30 requests/min sustained
    @Bean
    public RedisRateLimiter redisRateLimiter() {
        return new RedisRateLimiter(30, 60, 1);
    }

    // Rate limit key by IP address (for public endpoints)
    @Primary
    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(
            exchange.getRequest().getRemoteAddress() != null
                ? exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()
                : "unknown"
        );
    }

    // Rate limit key by Org ID (for authenticated endpoints)
    @Bean
    public KeyResolver orgKeyResolver() {
        return exchange -> {
            String orgId = exchange.getRequest().getHeaders().getFirst("X-Org-Id");
            return Mono.just(orgId != null ? orgId : "anonymous");
        };
    }

    // CORS configuration — allow frontend dev server
    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(List.of("http://localhost:3000", "http://localhost:5173",
                "https://*.yourdomain.com"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return new CorsWebFilter(source);
    }
}
