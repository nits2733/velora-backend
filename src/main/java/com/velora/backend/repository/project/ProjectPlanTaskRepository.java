package com.velora.backend.repository.project;

import com.velora.backend.entity.project.ProjectPlanTask;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectPlanTaskRepository extends JpaRepository<ProjectPlanTask, Long> {

    @EntityGraph(attributePaths = {"responsible", "completedBy"})
    List<ProjectPlanTask> findByProjectIdOrderByDeadlineAscIdAsc(Long projectId);

    @EntityGraph(attributePaths = {"project", "responsible"})
    Optional<ProjectPlanTask> findWithProjectById(Long id);


    List<ProjectPlanTask> findByProjectIdAndResponsibleIdAndCompletedAtIsNull(Long projectId, Long responsibleId);

    @EntityGraph(attributePaths = {"responsible"})
    List<ProjectPlanTask> findByProjectIdInAndCompletedAtIsNullAndDeadlineBefore(java.util.Collection<Long> projectIds, java.time.LocalDate today);
}
