package com.costoptimizer.analysis.repository;

import com.costoptimizer.analysis.entity.CostRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface CostRecordRepository extends JpaRepository<CostRecord, UUID> {

    List<CostRecord> findByOrgIdAndRecordedAtBetweenOrderByRecordedAtDesc(
            UUID orgId, ZonedDateTime from, ZonedDateTime to);

    @Query("""
        SELECT c.serviceName, SUM(c.amount) as total
        FROM CostRecord c
        WHERE c.orgId = :orgId
          AND c.recordedAt BETWEEN :from AND :to
        GROUP BY c.serviceName
        ORDER BY total DESC
    """)
    List<Object[]> sumByServiceNameForOrg(
            @Param("orgId") UUID orgId,
            @Param("from") ZonedDateTime from,
            @Param("to") ZonedDateTime to);

    @Query("""
        SELECT c.provider, SUM(c.amount) as total
        FROM CostRecord c
        WHERE c.orgId = :orgId
          AND c.recordedAt BETWEEN :from AND :to
        GROUP BY c.provider
    """)
    List<Object[]> sumByProviderForOrg(
            @Param("orgId") UUID orgId,
            @Param("from") ZonedDateTime from,
            @Param("to") ZonedDateTime to);

    @Query("""
        SELECT SUM(c.amount)
        FROM CostRecord c
        WHERE c.orgId = :orgId
          AND c.recordedAt BETWEEN :from AND :to
    """)
    BigDecimal totalSpendForOrg(
            @Param("orgId") UUID orgId,
            @Param("from") ZonedDateTime from,
            @Param("to") ZonedDateTime to);

    @Query("""
        SELECT c FROM CostRecord c
        WHERE c.orgId = :orgId
          AND c.serviceName = :service
          AND c.recordedAt >= :since
        ORDER BY c.recordedAt DESC
    """)
    List<CostRecord> findRecentByService(
            @Param("orgId") UUID orgId,
            @Param("service") String service,
            @Param("since") ZonedDateTime since);
}
