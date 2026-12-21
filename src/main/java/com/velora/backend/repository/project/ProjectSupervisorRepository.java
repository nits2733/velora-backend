package com.velora.backend.repository.project;

import com.velora.backend.entity.project.ProjectSupervisor;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.SupervisorRole;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProjectSupervisorRepository extends JpaRepository<ProjectSupervisor, Long> {

    @EntityGraph(attributePaths = {"user", "assignedBy", "endedBy"})
    List<ProjectSupervisor> findByProjectIdOrderByAssignedAtAscIdAsc(Long projectId);

    @EntityGraph(attributePaths = {"user"})
    List<ProjectSupervisor> findByProjectIdAndEndedAtIsNull(Long projectId);

    @EntityGraph(attributePaths = {"user"})
    List<ProjectSupervisor> findByProjectIdInAndEndedAtIsNull(Collection<Long> projectIds);

    Optional<ProjectSupervisor> findByProjectIdAndUserIdAndEndedAtIsNull(Long projectId, Long userId);

    Optional<ProjectSupervisor> findByProjectIdAndRoleAndEndedAtIsNull(Long projectId, SupervisorRole role);

    boolean existsByProjectIdAndUserIdAndEndedAtIsNull(Long projectId, Long userId);

    boolean existsByProjectIdAndRoleAndEndedAtIsNull(Long projectId, SupervisorRole role);

    /** Live (not cancelled) projects a person is currently on in a given role - the workload figure. */
    long countByUserIdAndRoleAndEndedAtIsNullAndProject_StatusIn(Long userId, SupervisorRole role, Collection<ProjectStatus> statuses);
}
