package com.costoptimizer.analysis.controller;

import com.costoptimizer.analysis.entity.Anomaly;
import com.costoptimizer.analysis.entity.Recommendation;
import com.costoptimizer.analysis.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Analysis", description = "AI-powered cost analysis, anomalies and recommendations")
public class AnalysisController {

    private final AnalysisService analysisService;

    // ─── Dashboard ────────────────────────────────────────────

    @GetMapping("/dashboard")
    @Operation(summary = "Get dashboard summary for org")
    public ResponseEntity<AnalysisService.DashboardSummary> dashboard(
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(analysisService.getDashboardSummary(orgId));
    }

    // ─── Analysis ─────────────────────────────────────────────

    @PostMapping("/analysis/run")
    @Operation(summary = "Trigger AI analysis for org (async)")
    public ResponseEntity<AnalysisService.AnalysisReport> runAnalysis(
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(analysisService.runAnalysis(orgId));
    }

    // ─── Anomalies ────────────────────────────────────────────

    @GetMapping("/anomalies")
    @Operation(summary = "Get anomalies for org")
    public ResponseEntity<List<Anomaly>> getAnomalies(
            @RequestHeader("X-Org-Id") UUID orgId,
            @RequestParam(defaultValue = "false") boolean unresolvedOnly) {
        return ResponseEntity.ok(analysisService.getAnomalies(orgId, unresolvedOnly));
    }

    @PostMapping("/anomalies/{id}/resolve")
    @Operation(summary = "Mark anomaly as resolved")
    public ResponseEntity<Anomaly> resolve(
            @PathVariable UUID id,
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(analysisService.resolveAnomaly(id, orgId));
    }

    // ─── Recommendations ──────────────────────────────────────

    @GetMapping("/recommendations")
    @Operation(summary = "Get AI recommendations for org")
    public ResponseEntity<List<Recommendation>> getRecommendations(
            @RequestHeader("X-Org-Id") UUID orgId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(analysisService.getRecommendations(orgId, status));
    }

    @PostMapping("/recommendations/{id}/apply")
    @Operation(summary = "Mark recommendation as applied")
    public ResponseEntity<Recommendation> apply(
            @PathVariable UUID id,
            @RequestHeader("X-Org-Id") UUID orgId) {
        return ResponseEntity.ok(analysisService.applyRecommendation(id, orgId));
    }

    // ─── Forecasting ──────────────────────────────────────────

    @GetMapping("/forecast")
    @Operation(summary = "Get AI spend forecast")
    public ResponseEntity<?> forecast(
            @RequestHeader("X-Org-Id") UUID orgId,
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(analysisService.getForecast(orgId, days));
    }
}
