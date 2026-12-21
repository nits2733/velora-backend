package com.velora.backend.repository.report;

import com.velora.backend.entity.report.CustomerUpdate;
import com.velora.backend.entity.report.UpdateStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerUpdateRepository extends JpaRepository<CustomerUpdate, Long> {
    @EntityGraph(attributePaths = {"project", "report", "createdBy", "publishedBy"})
    Page<CustomerUpdate> findByProjectId(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"project", "report"})
    Page<CustomerUpdate> findByProjectIdAndStatus(Long projectId, UpdateStatus status, Pageable pageable);

    Optional<CustomerUpdate> findByReportId(Long reportId);
}
