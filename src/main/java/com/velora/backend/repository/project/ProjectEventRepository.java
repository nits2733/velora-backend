package com.velora.backend.repository.project;

import com.velora.backend.entity.project.ProjectEvent;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectEventRepository extends JpaRepository<ProjectEvent, Long> {

    @EntityGraph(attributePaths = {"actor"})
    List<ProjectEvent> findByProjectIdOrderByCreatedAtAscIdAsc(Long projectId);
}
