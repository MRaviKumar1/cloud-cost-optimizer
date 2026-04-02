package com.costoptimizer.analysis.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.UUID;

@Entity
@Table(name = "anomalies")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Anomaly {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(name = "service_name")
    private String serviceName;

    private String provider;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private Severity severity = Severity.MEDIUM;

    @Column(name = "root_cause", columnDefinition = "TEXT")
    private String rootCause;

    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;

    @Column(name = "amount_spike", precision = 14, scale = 6)
    private BigDecimal amountSpike;

    @Column(name = "baseline_amount", precision = 14, scale = 6)
    private BigDecimal baselineAmount;

    @Column(name = "spike_pct", precision = 8, scale = 2)
    private BigDecimal spikePct;

    @CreationTimestamp
    @Column(name = "detected_at")
    private ZonedDateTime detectedAt;

    private boolean resolved = false;

    @Column(name = "resolved_at")
    private ZonedDateTime resolvedAt;

    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }
}
