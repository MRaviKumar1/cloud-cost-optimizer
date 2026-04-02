package com.costoptimizer.analysis.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "cost_records")
@Data @NoArgsConstructor @AllArgsConstructor @Builder
public class CostRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(nullable = false)
    private String provider;

    @Column(name = "service_name", nullable = false)
    private String serviceName;

    private String region;

    @Column(nullable = false, precision = 14, scale = 6)
    private BigDecimal amount;

    @Column(length = 3)
    private String currency = "USD";

    @Column(name = "usage_quantity", precision = 14, scale = 6)
    private BigDecimal usageQuantity;

    @Column(name = "usage_unit")
    private String usageUnit;

    @Column(name = "recorded_at", nullable = false)
    private ZonedDateTime recordedAt;
}