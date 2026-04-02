package com.costoptimizer.ingestion.service;

import com.costoptimizer.ingestion.mock.MockBillingDataGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class BillingIngestionService {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MockBillingDataGenerator mockGenerator;
    private final ObjectMapper objectMapper;

    @Value("${ingestion.kafka.topic:billing-events}")
    private String topic;

    @Value("${ingestion.records-per-provider:10}")
    private int recordsPerProvider;

    // Demo org ID — in production, iterate all active orgs from DB
    private static final String DEMO_ORG_ID = "00000000-0000-0000-0000-000000000001";

    /**
     * Runs every hour to ingest billing data.
     * Cron: second minute hour day month weekday
     */
    @Scheduled(cron = "0 0 * * * *")
    public void scheduledIngestion() {
        log.info("⏰ Scheduled billing ingestion started...");
        ingestForOrg(UUID.fromString(DEMO_ORG_ID));
    }

    /**
     * On startup, seed some historical data for the last 30 days.
     * This makes the dashboard useful immediately.
     */
    @Scheduled(initialDelay = 5_000, fixedDelay = Long.MAX_VALUE)
    public void seedHistoricalData() {
        log.info("🌱 Seeding 30 days of historical billing data...");
        for (int day = 0; day < 30; day++) {
            ingestBatch(DEMO_ORG_ID, recordsPerProvider);
        }
        log.info("✅ Historical data seeded. Dashboard is ready.");
    }

    /**
     * Manually trigger ingestion for a specific org.
     */
    public IngestionResult ingestForOrg(UUID orgId) {
        return ingestBatch(orgId.toString(), recordsPerProvider);
    }

    private IngestionResult ingestBatch(String orgId, int recordsPerProvider) {
        List<Map<String, Object>> events =
            mockGenerator.generateHourlyBatch(orgId, recordsPerProvider);

        int sent = 0;
        int failed = 0;

        for (Map<String, Object> event : events) {
            try {
                String json = objectMapper.writeValueAsString(event);
                String key = orgId + ":" + event.get("serviceName");

                CompletableFuture<SendResult<String, String>> future =
                    kafkaTemplate.send(topic, key, json);

                future.whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to send billing event: {}", ex.getMessage());
                        // Send to DLQ
                        kafkaTemplate.send(topic + "-dlq", key, json);
                    }
                });

                sent++;
            } catch (JsonProcessingException e) {
                log.error("Serialization failed for event: {}", e.getMessage());
                failed++;
            }
        }

        log.info("Ingestion batch complete: sent={}, failed={}, org={}", sent, failed, orgId);
        return new IngestionResult(sent, failed, orgId);
    }

    public record IngestionResult(int sent, int failed, String orgId) {}
}
