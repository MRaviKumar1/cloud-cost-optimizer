package com.costoptimizer.analysis.repository;

import com.costoptimizer.analysis.entity.Recommendation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Repository
public interface RecommendationRepository extends JpaRepository<Recommendation, UUID> {

    List<Recommendation> findByOrgIdOrderByEstimatedSavingsDesc(UUID orgId);

    List<Recommendation> findByOrgIdAndStatusOrderByEstimatedSavingsDesc(
            UUID orgId, Recommendation.Status status);

    @Query("""
        SELECT COALESCE(SUM(r.estimatedSavings), 0)
        FROM Recommendation r
        WHERE r.orgId = :orgId AND r.status = 'PENDING'
    """)
    BigDecimal totalPotentialSavings(@Param("orgId") UUID orgId);
}
