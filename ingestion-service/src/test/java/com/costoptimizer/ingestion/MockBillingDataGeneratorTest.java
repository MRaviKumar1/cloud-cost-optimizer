package com.costoptimizer.ingestion;

import com.costoptimizer.ingestion.mock.MockBillingDataGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class MockBillingDataGeneratorTest {

    private final MockBillingDataGenerator generator = new MockBillingDataGenerator();
    private static final String ORG_ID = "00000000-0000-0000-0000-000000000001";

    @Test
    @DisplayName("generateHourlyBatch returns correct number of events")
    void generateHourlyBatch_returnsExpectedCount() {
        List<Map<String, Object>> events = generator.generateHourlyBatch(ORG_ID, 5);
        // 5 AWS + 2 GCP + 2 Azure = 9 minimum (+ possible anomaly)
        assertThat(events).hasSizeGreaterThanOrEqualTo(9);
    }

    @Test
    @DisplayName("Each event has all required fields")
    void eachEvent_hasRequiredFields() {
        List<Map<String, Object>> events = generator.generateHourlyBatch(ORG_ID, 3);

        for (Map<String, Object> event : events) {
            assertThat(event).containsKeys("orgId", "provider", "serviceName",
                    "region", "amount", "currency", "recordedAt");
            assertThat(event.get("orgId")).isEqualTo(ORG_ID);
            assertThat(event.get("currency")).isEqualTo("USD");

            // Amount must be positive
            BigDecimal amount = new BigDecimal(event.get("amount").toString());
            assertThat(amount).isPositive();

            // Provider must be one of the three supported
            String provider = (String) event.get("provider");
            assertThat(provider).isIn("AWS", "GCP", "AZURE");
        }
    }

    @Test
    @DisplayName("Events contain tags with environment and team")
    void events_hasTags() {
        List<Map<String, Object>> events = generator.generateHourlyBatch(ORG_ID, 5);
        long taggedCount = events.stream()
            .filter(e -> e.get("tags") instanceof Map)
            .filter(e -> ((Map<?,?>) e.get("tags")).containsKey("environment"))
            .count();
        assertThat(taggedCount).isGreaterThan(0);
    }

    @Test
    @DisplayName("Different runs produce varied amounts (not identical)")
    void generateHourlyBatch_producesVariance() {
        List<Map<String, Object>> batch1 = generator.generateHourlyBatch(ORG_ID, 10);
        List<Map<String, Object>> batch2 = generator.generateHourlyBatch(ORG_ID, 10);

        // Amounts should not all be identical across batches
        double sum1 = batch1.stream()
            .mapToDouble(e -> new BigDecimal(e.get("amount").toString()).doubleValue()).sum();
        double sum2 = batch2.stream()
            .mapToDouble(e -> new BigDecimal(e.get("amount").toString()).doubleValue()).sum();

        assertThat(sum1).isNotEqualTo(sum2);
    }
}
