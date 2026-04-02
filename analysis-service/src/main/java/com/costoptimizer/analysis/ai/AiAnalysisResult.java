package com.costoptimizer.analysis.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AiAnalysisResult {
    private List<AnomalyResult> anomalies;
    private List<RecommendationResult> recommendations;
    private String summary;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AnomalyResult {
        private String serviceName;
        private String severity;
        private String rootCause;
        private String explanation;
        private BigDecimal amountSpike;
        private BigDecimal baselineAmount;
        private BigDecimal spikePct;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class RecommendationResult {
        private String title;
        private String description;
        private String category;
        private String serviceName;
        private BigDecimal estimatedSavings;
        private String priority;
    }
}