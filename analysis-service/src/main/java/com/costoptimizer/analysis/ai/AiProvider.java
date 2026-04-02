package com.costoptimizer.analysis.ai;

import com.costoptimizer.analysis.entity.CostRecord;
import java.util.List;

public interface AiProvider {
    AiAnalysisResult analyze(List<CostRecord> records, String context);
    AiForecastResult forecast(List<CostRecord> records, int days);
}