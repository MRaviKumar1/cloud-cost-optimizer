package com.costoptimizer.analysis.kafka;

import com.costoptimizer.analysis.entity.CostRecord;
import com.costoptimizer.analysis.repository.CostRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class BillingEventConsumer {

    private final CostRecordRepository costRepo;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "billing-events", groupId = "analysis-service")
    public void consume(String message) {
        try {
            Map<String, Object> event = objectMapper.readValue(message, Map.class);
            CostRecord record = CostRecord.builder()
                .orgId(UUID.fromString((String) event.get("orgId")))
                .provider((String) event.getOrDefault("provider", "AWS"))
                .serviceName((String) event.getOrDefault("serviceName", "Unknown"))
                .region((String) event.get("region"))
                .amount(new BigDecimal(event.get("amount").toString()))
                .currency((String) event.getOrDefault("currency", "USD"))
                .recordedAt(ZonedDateTime.now())
                .build();
            costRepo.save(record);
        } catch (Exception e) {
            log.error("Failed to process billing event: {}", e.getMessage());
        }
    }
}