package com.velora.backend.repository.project;

import com.velora.backend.entity.project.CustomerUpdate;
import com.velora.backend.entity.project.UpdateStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerUpdateRepository extends JpaRepository<CustomerUpdate, Long> {
    @EntityGraph(attributePaths = {"project", "createdBy", "publishedBy"})
    Page<CustomerUpdate> findByProjectId(Long projectId, Pageable pageable);

    @EntityGraph(attributePaths = {"project"})
    Page<CustomerUpdate> findByProjectIdAndStatus(Long projectId, UpdateStatus status, Pageable pageable);
}
