package com.costoptimizer.report;

import com.costoptimizer.report.entity.Report;
import com.costoptimizer.report.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.UUID;

// ── Main Application ──────────────────────────────────────────

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class ReportServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReportServiceApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}

// ── REST Controller ───────────────────────────────────────────

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "Generate and retrieve cost reports")
class ReportController {

    private final ReportService reportService;

    @GetMapping
    @Operation(summary = "List all reports for org")
    public ResponseEntity<List<Report>> list(
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(reportService.getReports(orgId));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a specific report")
    public ResponseEntity<Report> get(
            @PathVariable UUID id,
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(reportService.getReport(id, orgId));
    }

    @PostMapping("/generate")
    @Operation(summary = "Generate a new cost report on demand")
    public ResponseEntity<Report> generate(
            @RequestHeader("X-Org-Id") UUID orgId,
            @RequestParam(defaultValue = "MONTHLY") String type,
            @RequestParam(required = false) String email) {
        Report report = reportService.generateReportForOrg(orgId, type, email);
        return ResponseEntity.ok(report);
    }
}
