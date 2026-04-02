package com.costoptimizer.analysis.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.UUID;

@Entity
@Table(name = "recommendations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Recommendation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "org_id", nullable = false)
    private UUID orgId;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    private String category;       // RIGHT_SIZING, RESERVED, SPOT, UNUSED, STORAGE

    @Column(name = "service_name")
    private String serviceName;

    private String provider;

    @Column(name = "estimated_savings", precision = 14, scale = 6)
    private BigDecimal estimatedSavings;

    @Column(name = "savings_period")
    private String savingsPeriod = "MONTHLY";

    @Enumerated(EnumType.STRING)
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    @Column(name = "ai_generated")
    private boolean aiGenerated = true;

    @CreationTimestamp
    @Column(name = "created_at")
    private ZonedDateTime createdAt;

    @Column(name = "applied_at")
    private ZonedDateTime appliedAt;

    public enum Priority { LOW, MEDIUM, HIGH }
    public enum Status   { PENDING, APPLIED, DISMISSED }
}
