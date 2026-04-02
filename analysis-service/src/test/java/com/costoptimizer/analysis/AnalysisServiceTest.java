package com.costoptimizer.analysis;

import com.costoptimizer.analysis.ai.AiAnalysisResult;
import com.costoptimizer.analysis.ai.AiProvider;
import com.costoptimizer.analysis.entity.Anomaly;
import com.costoptimizer.analysis.entity.CostRecord;
import com.costoptimizer.analysis.entity.Recommendation;
import com.costoptimizer.analysis.repository.AnomalyRepository;
import com.costoptimizer.analysis.repository.CostRecordRepository;
import com.costoptimizer.analysis.repository.RecommendationRepository;
import com.costoptimizer.analysis.service.AnalysisService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AnalysisServiceTest {

    @Mock AiProvider        aiProvider;
    @Mock CostRecordRepository  costRepo;
    @Mock AnomalyRepository     anomalyRepo;
    @Mock RecommendationRepository recRepo;

    @InjectMocks AnalysisService analysisService;

    @Test
    @DisplayName("runAnalysis with no cost records returns empty report")
    void runAnalysis_noRecords_returnsEmpty() {
        UUID orgId = UUID.randomUUID();
        when(costRepo.findByOrgIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                eq(orgId), any(), any()))
            .thenReturn(List.of());

        AnalysisService.AnalysisReport report = analysisService.runAnalysis(orgId);

        assertThat(report.getAnomaliesFound()).isZero();
        assertThat(report.getRecommendationsGenerated()).isZero();
        assertThat(report.getSummary()).contains("No cost data");
        verifyNoInteractions(aiProvider);
    }

    @Test
    @DisplayName("runAnalysis with records calls AI and persists results")
    void runAnalysis_withRecords_callsAiAndPersists() {
        UUID orgId = UUID.randomUUID();
        List<CostRecord> records = List.of(
            buildRecord(orgId, "EC2", new BigDecimal("500.00")),
            buildRecord(orgId, "S3",  new BigDecimal("100.00"))
        );

        when(costRepo.findByOrgIdAndRecordedAtBetweenOrderByRecordedAtDesc(
                eq(orgId), any(), any()))
            .thenReturn(records);

        AiAnalysisResult aiResult = new AiAnalysisResult();
        AiAnalysisResult.AnomalyResult anomaly = new AiAnalysisResult.AnomalyResult();
        anomaly.setServiceName("EC2");
        anomaly.setSeverity("HIGH");
        anomaly.setRootCause("Auto-scaling spike");
        anomaly.setExplanation("EC2 costs jumped 300% due to unexpected scaling event");
        anomaly.setAmountSpike(new BigDecimal("1500.00"));
        anomaly.setBaselineAmount(new BigDecimal("500.00"));
        anomaly.setSpikePct(new BigDecimal("200.00"));

        AiAnalysisResult.RecommendationResult rec = new AiAnalysisResult.RecommendationResult();
        rec.setTitle("Switch to Reserved Instances");
        rec.setDescription("Save 30% by committing to 1-year reserved instances");
        rec.setCategory("RESERVED");
        rec.setServiceName("EC2");
        rec.setEstimatedSavings(new BigDecimal("150.00"));
        rec.setPriority("HIGH");

        aiResult.setAnomalies(List.of(anomaly));
        aiResult.setRecommendations(List.of(rec));
        aiResult.setSummary("High spend detected on EC2.");

        when(aiProvider.analyze(anyList(), anyString())).thenReturn(aiResult);

        Anomaly savedAnomaly = Anomaly.builder().id(UUID.randomUUID()).orgId(orgId).build();
        Recommendation savedRec = Recommendation.builder().id(UUID.randomUUID()).orgId(orgId).build();

        when(anomalyRepo.save(any())).thenReturn(savedAnomaly);
        when(recRepo.save(any())).thenReturn(savedRec);

        AnalysisService.AnalysisReport report = analysisService.runAnalysis(orgId);

        assertThat(report.getAnomaliesFound()).isEqualTo(1);
        assertThat(report.getRecommendationsGenerated()).isEqualTo(1);
        assertThat(report.getSummary()).isEqualTo("High spend detected on EC2.");

        verify(aiProvider).analyze(anyList(), anyString());
        verify(anomalyRepo).save(any(Anomaly.class));
        verify(recRepo).save(any(Recommendation.class));
    }

    @Test
    @DisplayName("applyRecommendation marks status as APPLIED")
    void applyRecommendation_setsStatusApplied() {
        UUID orgId = UUID.randomUUID();
        UUID recId = UUID.randomUUID();

        Recommendation rec = Recommendation.builder()
            .id(recId).orgId(orgId)
            .status(Recommendation.Status.PENDING)
            .title("Switch to Spot Instances")
            .build();

        when(recRepo.findById(recId)).thenReturn(java.util.Optional.of(rec));
        when(recRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Recommendation result = analysisService.applyRecommendation(recId, orgId);

        assertThat(result.getStatus()).isEqualTo(Recommendation.Status.APPLIED);
        assertThat(result.getAppliedAt()).isNotNull();
    }

    @Test
    @DisplayName("resolveAnomaly marks resolved = true")
    void resolveAnomaly_setsResolved() {
        UUID orgId = UUID.randomUUID();
        UUID anomalyId = UUID.randomUUID();

        Anomaly anomaly = Anomaly.builder()
            .id(anomalyId).orgId(orgId)
            .resolved(false).build();

        when(anomalyRepo.findById(anomalyId)).thenReturn(java.util.Optional.of(anomaly));
        when(anomalyRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Anomaly result = analysisService.resolveAnomaly(anomalyId, orgId);

        assertThat(result.isResolved()).isTrue();
        assertThat(result.getResolvedAt()).isNotNull();
    }

    @Test
    @DisplayName("applyRecommendation throws when org does not match")
    void applyRecommendation_wrongOrg_throws() {
        UUID orgId    = UUID.randomUUID();
        UUID wrongOrg = UUID.randomUUID();
        UUID recId    = UUID.randomUUID();

        Recommendation rec = Recommendation.builder()
            .id(recId).orgId(wrongOrg) // belongs to different org
            .build();

        when(recRepo.findById(recId)).thenReturn(java.util.Optional.of(rec));

        assertThatThrownBy(() -> analysisService.applyRecommendation(recId, orgId))
            .isInstanceOf(java.util.NoSuchElementException.class);
    }

    // ── Helpers ───────────────────────────────────────────────────

    private CostRecord buildRecord(UUID orgId, String service, BigDecimal amount) {
        return CostRecord.builder()
            .id(UUID.randomUUID())
            .orgId(orgId)
            .provider("AWS")
            .serviceName(service)
            .amount(amount)
            .currency("USD")
            .recordedAt(ZonedDateTime.now())
            .build();
    }
}
