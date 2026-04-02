package com.costoptimizer.analysis.service;

import com.costoptimizer.analysis.ai.AiAnalysisResult;
import com.costoptimizer.analysis.ai.AiForecastResult;
import com.costoptimizer.analysis.ai.AiProvider;
import com.costoptimizer.analysis.entity.Anomaly;
import com.costoptimizer.analysis.entity.CostRecord;
import com.costoptimizer.analysis.entity.Recommendation;
import com.costoptimizer.analysis.repository.AnomalyRepository;
import com.costoptimizer.analysis.repository.CostRecordRepository;
import com.costoptimizer.analysis.repository.RecommendationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalysisService {

    private final AiProvider aiProvider;
    private final CostRecordRepository costRepo;
    private final AnomalyRepository anomalyRepo;
    private final RecommendationRepository recRepo;

    // ─── Run AI Analysis Every 6 Hours ───────────────────────

    @Scheduled(fixedDelay = 21_600_000) // 6 hours
    public void runScheduledAnalysisForAllOrgs() {
        log.info("Starting scheduled AI analysis for all orgs...");
        // In production: get all active org IDs from auth-service
        // For now this is triggered per-org via API
        log.info("Scheduled analysis pass complete.");
    }

    @Transactional
    @CacheEvict(value = {"anomalies", "recommendations", "dashboard"}, allEntries = true)
    public AnalysisReport runAnalysis(UUID orgId) {
        log.info("Running AI analysis for org: {}", orgId);

        ZonedDateTime to   = ZonedDateTime.now();
        ZonedDateTime from = to.minusDays(30);

        List<CostRecord> records =
            costRepo.findByOrgIdAndRecordedAtBetweenOrderByRecordedAtDesc(orgId, from, to);

        if (records.isEmpty()) {
            log.warn("No cost records found for org: {}. Skipping analysis.", orgId);
            return AnalysisReport.empty(orgId);
        }

        // Call AI provider (OpenAI or Gemini based on config)
        String context = "Organization %s — last 30 days, %d records".formatted(orgId, records.size());
        AiAnalysisResult aiResult = aiProvider.analyze(records, context);

        // Persist anomalies
        List<Anomaly> savedAnomalies = new ArrayList<>();
        if (aiResult.getAnomalies() != null) {
            for (AiAnalysisResult.AnomalyResult ar : aiResult.getAnomalies()) {
                Anomaly a = Anomaly.builder()
                    .orgId(orgId)
                    .serviceName(ar.getServiceName())
                    .severity(parseSeverity(ar.getSeverity()))
                    .rootCause(ar.getRootCause())
                    .aiExplanation(ar.getExplanation())
                    .amountSpike(ar.getAmountSpike())
                    .baselineAmount(ar.getBaselineAmount())
                    .spikePct(ar.getSpikePct())
                    .build();
                savedAnomalies.add(anomalyRepo.save(a));
            }
        }

        // Persist recommendations
        List<Recommendation> savedRecs = new ArrayList<>();
        if (aiResult.getRecommendations() != null) {
            for (AiAnalysisResult.RecommendationResult rr : aiResult.getRecommendations()) {
                Recommendation r = Recommendation.builder()
                    .orgId(orgId)
                    .title(rr.getTitle())
                    .description(rr.getDescription())
                    .category(rr.getCategory())
                    .serviceName(rr.getServiceName())
                    .estimatedSavings(rr.getEstimatedSavings())
                    .priority(parsePriority(rr.getPriority()))
                    .aiGenerated(true)
                    .build();
                savedRecs.add(recRepo.save(r));
            }
        }

        log.info("Analysis complete for org {}: {} anomalies, {} recommendations",
            orgId, savedAnomalies.size(), savedRecs.size());

        return AnalysisReport.builder()
            .orgId(orgId)
            .anomaliesFound(savedAnomalies.size())
            .recommendationsGenerated(savedRecs.size())
            .summary(aiResult.getSummary())
            .analysedAt(ZonedDateTime.now())
            .build();
    }

    @Cacheable(value = "anomalies", key = "#orgId")
    public List<Anomaly> getAnomalies(UUID orgId, boolean unresolvedOnly) {
        return unresolvedOnly
            ? anomalyRepo.findByOrgIdAndResolvedFalseOrderByDetectedAtDesc(orgId)
            : anomalyRepo.findByOrgIdOrderByDetectedAtDesc(orgId);
    }

    @Transactional
    public Anomaly resolveAnomaly(UUID anomalyId, UUID orgId) {
        Anomaly a = anomalyRepo.findById(anomalyId)
            .filter(x -> x.getOrgId().equals(orgId))
            .orElseThrow(() -> new NoSuchElementException("Anomaly not found: " + anomalyId));
        a.setResolved(true);
        a.setResolvedAt(ZonedDateTime.now());
        return anomalyRepo.save(a);
    }

    @Cacheable(value = "recommendations", key = "#orgId + #status")
    public List<Recommendation> getRecommendations(UUID orgId, String status) {
        if (status != null && !status.isBlank()) {
            return recRepo.findByOrgIdAndStatusOrderByEstimatedSavingsDesc(
                orgId, Recommendation.Status.valueOf(status.toUpperCase()));
        }
        return recRepo.findByOrgIdOrderByEstimatedSavingsDesc(orgId);
    }

    @Transactional
    @CacheEvict(value = "recommendations", allEntries = true)
    public Recommendation applyRecommendation(UUID recId, UUID orgId) {
        Recommendation r = recRepo.findById(recId)
            .filter(x -> x.getOrgId().equals(orgId))
            .orElseThrow(() -> new NoSuchElementException("Recommendation not found: " + recId));
        r.setStatus(Recommendation.Status.APPLIED);
        r.setAppliedAt(ZonedDateTime.now());
        return recRepo.save(r);
    }

    @Cacheable(value = "forecast", key = "#orgId + #days")
    public AiForecastResult getForecast(UUID orgId, int days) {
        ZonedDateTime to   = ZonedDateTime.now();
        ZonedDateTime from = to.minusDays(90);
        List<CostRecord> records =
            costRepo.findByOrgIdAndRecordedAtBetweenOrderByRecordedAtDesc(orgId, from, to);
        return aiProvider.forecast(records, days);
    }

    @Cacheable(value = "dashboard", key = "#orgId")
    public DashboardSummary getDashboardSummary(UUID orgId) {
        ZonedDateTime now       = ZonedDateTime.now();
        ZonedDateTime monthAgo  = now.minusDays(30);
        ZonedDateTime twoMonths = now.minusDays(60);

        BigDecimal thisMonth = Optional.ofNullable(
            costRepo.totalSpendForOrg(orgId, monthAgo, now)).orElse(BigDecimal.ZERO);
        BigDecimal lastMonth = Optional.ofNullable(
            costRepo.totalSpendForOrg(orgId, twoMonths, monthAgo)).orElse(BigDecimal.ZERO);

        BigDecimal potentialSavings = recRepo.totalPotentialSavings(orgId);
        long openAnomalies = anomalyRepo.countByOrgIdAndResolvedFalse(orgId);

        double changePercent = 0;
        if (lastMonth.compareTo(BigDecimal.ZERO) > 0) {
            changePercent = thisMonth.subtract(lastMonth)
                .divide(lastMonth, 4, java.math.RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .doubleValue();
        }

        List<Object[]> byService = costRepo.sumByServiceNameForOrg(orgId, monthAgo, now);
        List<Object[]> byProvider = costRepo.sumByProviderForOrg(orgId, monthAgo, now);

        return DashboardSummary.builder()
            .orgId(orgId)
            .totalSpendThisMonth(thisMonth)
            .totalSpendLastMonth(lastMonth)
            .spendChangePercent(changePercent)
            .potentialSavings(potentialSavings)
            .openAnomalies(openAnomalies)
            .topServicesBySpend(byService)
            .spendByProvider(byProvider)
            .build();
    }

    // ─── Helpers ─────────────────────────────────────────────

    private Anomaly.Severity parseSeverity(String s) {
        try { return Anomaly.Severity.valueOf(s.toUpperCase()); }
        catch (Exception e) { return Anomaly.Severity.MEDIUM; }
    }

    private Recommendation.Priority parsePriority(String s) {
        try { return Recommendation.Priority.valueOf(s.toUpperCase()); }
        catch (Exception e) { return Recommendation.Priority.MEDIUM; }
    }

    // ─── Result Types ─────────────────────────────────────────

    @lombok.Data @lombok.Builder
    public static class AnalysisReport {
        private UUID orgId;
        private int anomaliesFound;
        private int recommendationsGenerated;
        private String summary;
        private ZonedDateTime analysedAt;

        public static AnalysisReport empty(UUID orgId) {
            return AnalysisReport.builder()
                .orgId(orgId).anomaliesFound(0)
                .recommendationsGenerated(0)
                .summary("No cost data found for analysis.")
                .analysedAt(ZonedDateTime.now()).build();
        }
    }

    @lombok.Data @lombok.Builder
    public static class DashboardSummary {
        private UUID orgId;
        private BigDecimal totalSpendThisMonth;
        private BigDecimal totalSpendLastMonth;
        private double spendChangePercent;
        private BigDecimal potentialSavings;
        private long openAnomalies;
        private List<Object[]> topServicesBySpend;
        private List<Object[]> spendByProvider;
    }
}
