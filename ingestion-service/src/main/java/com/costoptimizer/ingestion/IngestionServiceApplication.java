package com.costoptimizer.ingestion;

import com.costoptimizer.ingestion.service.BillingIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@SpringBootApplication
@EnableDiscoveryClient
@EnableScheduling
public class IngestionServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(IngestionServiceApplication.class, args);
    }
}

@RestController
@RequestMapping("/api/v1/ingestion")
@RequiredArgsConstructor
@Tag(name = "Ingestion", description = "Billing data ingestion triggers")
class IngestionController {

    private final BillingIngestionService ingestionService;

    @PostMapping("/trigger/{orgId}")
    @Operation(summary = "Manually trigger billing ingestion for an org")
    public ResponseEntity<BillingIngestionService.IngestionResult> trigger(
            @PathVariable UUID orgId) {
        BillingIngestionService.IngestionResult result = ingestionService.ingestForOrg(orgId);
        return ResponseEntity.ok(result);
    }
}
