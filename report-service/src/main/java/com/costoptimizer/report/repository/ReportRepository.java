package com.costoptimizer.report.repository;

import com.costoptimizer.report.entity.Report;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID> {
    List<Report> findByOrgIdOrderByCreatedAtDesc(UUID orgId);
    List<Report> findByOrgIdAndReportTypeOrderByCreatedAtDesc(UUID orgId, String type);
}
