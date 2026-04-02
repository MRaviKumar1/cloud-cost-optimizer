package com.costoptimizer.ingestion.mock;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;
import java.util.*;

/**
 * Generates realistic mock billing data for AWS, GCP, and Azure.
 * In production, replace this with real API calls to:
 *   - AWS Cost Explorer API (aws-sdk-java)
 *   - GCP Cloud Billing API
 *   - Azure Cost Management REST API
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class MockBillingDataGenerator {

    private final Random random = new Random();

    // Realistic AWS services with typical cost ranges
    private static final List<ServiceConfig> AWS_SERVICES = List.of(
        new ServiceConfig("EC2",         "us-east-1", 200, 2000),
        new ServiceConfig("RDS",         "us-east-1", 100, 800),
        new ServiceConfig("S3",          "us-east-1",  10, 300),
        new ServiceConfig("Lambda",      "us-west-2",   5,  50),
        new ServiceConfig("CloudFront",  "us-east-1",  20, 200),
        new ServiceConfig("ECS",         "us-west-2",  80, 600),
        new ServiceConfig("ElastiCache", "us-east-1",  40, 300),
        new ServiceConfig("SQS",         "us-east-1",   2,  20),
        new ServiceConfig("SNS",         "us-east-1",   1,  10),
        new ServiceConfig("DynamoDB",    "us-east-1",  10, 200)
    );

    private static final List<ServiceConfig> GCP_SERVICES = List.of(
        new ServiceConfig("Compute Engine", "us-central1", 150, 1500),
        new ServiceConfig("Cloud SQL",      "us-central1",  80,  600),
        new ServiceConfig("BigQuery",       "us-central1",  30,  400),
        new ServiceConfig("Cloud Storage",  "us-central1",   5,  100),
        new ServiceConfig("GKE",            "us-central1", 100,  800)
    );

    private static final List<ServiceConfig> AZURE_SERVICES = List.of(
        new ServiceConfig("Virtual Machines",  "eastus", 180, 1800),
        new ServiceConfig("Azure SQL",         "eastus", 120,  900),
        new ServiceConfig("Blob Storage",      "eastus",  10,  200),
        new ServiceConfig("Azure Kubernetes",  "eastus", 200, 1500),
        new ServiceConfig("Azure Functions",   "eastus",   5,   50)
    );

    private static final List<String> ENVIRONMENTS = List.of("production", "staging", "development");
    private static final List<String> TEAMS        = List.of("backend", "frontend", "data", "devops", "ml");

    /**
     * Generate a batch of billing events for a given org.
     * Simulates 1 hour of billing data across all cloud providers.
     */
    public List<Map<String, Object>> generateHourlyBatch(String orgId, int recordsPerProvider) {
        List<Map<String, Object>> events = new ArrayList<>();

        // AWS events
        for (int i = 0; i < recordsPerProvider; i++) {
            ServiceConfig svc = AWS_SERVICES.get(random.nextInt(AWS_SERVICES.size()));
            events.add(buildEvent(orgId, "AWS", svc, randomTags()));
        }

        // GCP events
        for (int i = 0; i < recordsPerProvider / 2; i++) {
            ServiceConfig svc = GCP_SERVICES.get(random.nextInt(GCP_SERVICES.size()));
            events.add(buildEvent(orgId, "GCP", svc, randomTags()));
        }

        // Azure events
        for (int i = 0; i < recordsPerProvider / 2; i++) {
            ServiceConfig svc = AZURE_SERVICES.get(random.nextInt(AZURE_SERVICES.size()));
            events.add(buildEvent(orgId, "AZURE", svc, randomTags()));
        }

        // Occasionally inject an anomaly spike (10% chance)
        if (random.nextDouble() < 0.10) {
            events.add(generateAnomaly(orgId));
            log.info("Injected cost anomaly spike for org: {}", orgId);
        }

        log.info("Generated {} billing events for org: {}", events.size(), orgId);
        return events;
    }

    private Map<String, Object> buildEvent(String orgId, String provider,
                                            ServiceConfig svc, Map<String, String> tags) {
        double amount = svc.minCost + (svc.maxCost - svc.minCost) * random.nextDouble();
        // Add small random variance to simulate real-world fluctuations
        amount = amount * (0.85 + random.nextDouble() * 0.30);

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("orgId",         orgId);
        event.put("provider",      provider);
        event.put("serviceName",   svc.name);
        event.put("region",        svc.region);
        event.put("amount",        BigDecimal.valueOf(amount).setScale(6, RoundingMode.HALF_UP));
        event.put("currency",      "USD");
        event.put("usageQuantity", BigDecimal.valueOf(random.nextDouble() * 100).setScale(2, RoundingMode.HALF_UP));
        event.put("usageUnit",     "Hrs");
        event.put("tags",          tags);
        event.put("recordedAt",    ZonedDateTime.now().toString());
        return event;
    }

    private Map<String, Object> generateAnomaly(String orgId) {
        // Simulate a massive EC2 spike (5-10x normal)
        Map<String, Object> event = buildEvent(orgId, "AWS",
            new ServiceConfig("EC2", "us-east-1", 5000, 15000), randomTags());
        log.warn("ANOMALY: Injected EC2 spike of ${}", event.get("amount"));
        return event;
    }

    private Map<String, String> randomTags() {
        return Map.of(
            "environment", ENVIRONMENTS.get(random.nextInt(ENVIRONMENTS.size())),
            "team",        TEAMS.get(random.nextInt(TEAMS.size())),
            "project",     "project-" + (char)('a' + random.nextInt(5))
        );
    }

    record ServiceConfig(String name, String region, double minCost, double maxCost) {}
}
