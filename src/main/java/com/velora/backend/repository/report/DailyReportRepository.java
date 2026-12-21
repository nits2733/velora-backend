package com.velora.backend.repository.report;

import com.velora.backend.entity.report.DailyReport;
import com.velora.backend.entity.report.ReportStatus;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailyReportRepository extends JpaRepository<DailyReport, Long> {
    @Override
    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "submittedBy"})
    Optional<DailyReport> findById(Long id);

    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "submittedBy"})
    Page<DailyReport> findByProjectId(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "submittedBy"})
    Page<DailyReport> findByStatus(ReportStatus status, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"project", "project.booking", "project.booking.customer", "submittedBy"})
    Page<DailyReport> findAll(Pageable pageable);

    boolean existsByProjectIdAndReportDate(Long projectId, LocalDate reportDate);
}
