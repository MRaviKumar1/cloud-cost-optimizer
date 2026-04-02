package com.costoptimizer.analysis.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AiForecastResult {
    private BigDecimal predicted30Days;
    private BigDecimal predicted60Days;
    private BigDecimal predicted90Days;
    private String trend;
    private String explanation;
    private List<DailyForecast> dailyBreakdown;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DailyForecast {
        private String date;
        private BigDecimal predictedAmount;
    }
}