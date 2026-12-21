package com.velora.backend.service.project;

import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.dto.project.SaveTaskRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectEventType;
import com.velora.backend.entity.project.ProjectPlanTask;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.repository.project.ProjectPlanTaskRepository;
import com.velora.backend.repository.project.ProjectSupervisorRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Planning tasks: a title, a deadline and a responsible supervisor. Admin and the project's own supervisors may plan
 * and complete them (additional supervisors have the same powers as the primary); anyone else is refused. A task past
 * its deadline and not complete is what makes a project delayed (see {@link ProjectRules}).
 */
@Service
@RequiredArgsConstructor
public class ProjectTaskService {

    private final ProjectPlanTaskRepository taskRepository;
    private final ProjectSupervisorRepository supervisorRepository;
    private final UserRepository userRepository;
    private final ProjectSupport support;
    private final AuditLogService auditLogService;

    @Transactional
    public ProjectResponse add(UserPrincipal actor, Long projectId, SaveTaskRequest request) {
        Project project = support.lockLive(projectId);
        requireMayPlan(actor, projectId);
        User responsible = requireResponsible(projectId, request.responsibleId());
        requireWithinPlan(project, request.deadline());
        User acting = userRepository.getReferenceById(actor.getId());
        taskRepository.save(ProjectPlanTask.builder().project(project).title(request.title().trim()).deadline(request.deadline())
                .responsible(responsible).createdBy(acting).build());
        support.record(project, ProjectEventType.TASK_ADDED, acting, "\"" + request.title().trim() + "\" due " + request.deadline()
                + ", responsible " + responsible.getFullName());
        audit(project, "Added a task to project ");
        return support.view(actor, project);
    }

    @Transactional
    public ProjectResponse update(UserPrincipal actor, Long projectId, Long taskId, SaveTaskRequest request) {
        Project project = support.lockLive(projectId);
        requireMayPlan(actor, projectId);
        ProjectPlanTask task = load(projectId, taskId);
        if (task.isCompleted()) {
            throw new InvalidStateTransitionException("A completed task cannot be changed");
        }
        User responsible = requireResponsible(projectId, request.responsibleId());
        requireWithinPlan(project, request.deadline());
        User acting = userRepository.getReferenceById(actor.getId());
        support.record(project, ProjectEventType.TASK_CHANGED, acting, "\"" + task.getTitle() + "\": due " + task.getDeadline() + " became "
                + request.deadline() + ", responsible " + responsible.getFullName());
        task.setTitle(request.title().trim());
        task.setDeadline(request.deadline());
        task.setResponsible(responsible);
        audit(project, "Changed a task of project ");
        return support.view(actor, project);
    }

    @Transactional
    public ProjectResponse complete(UserPrincipal actor, Long projectId, Long taskId) {
        Project project = support.lockLive(projectId);
        requireMayPlan(actor, projectId);
        ProjectPlanTask task = load(projectId, taskId);
        if (task.isCompleted()) {
            return support.view(actor, project);   // repeating the request changes nothing
        }
        User acting = userRepository.getReferenceById(actor.getId());
        task.setCompletedAt(Instant.now());
        task.setCompletedBy(acting);
        support.record(project, ProjectEventType.TASK_COMPLETED, acting, "\"" + task.getTitle() + "\" completed");
        audit(project, "Completed a task of project ");
        return support.view(actor, project);
    }

    @Transactional
    public ProjectResponse remove(UserPrincipal actor, Long projectId, Long taskId) {
        Project project = support.lockLive(projectId);
        if (!ProjectAccess.manages(actor)) {
            throw new UnauthorizedActionException("Only Admin can remove a planning task");
        }
        ProjectPlanTask task = load(projectId, taskId);
        User acting = userRepository.getReferenceById(actor.getId());
        taskRepository.delete(task);
        support.record(project, ProjectEventType.TASK_REMOVED, acting, "\"" + task.getTitle() + "\" removed");
        audit(project, "Removed a task from project ");
        return support.view(actor, project);
    }

    // ------------------------------------------------------------------

    private void requireMayPlan(UserPrincipal actor, Long projectId) {
        boolean assigned = ProjectAccess.isSupervisor(actor) && supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(projectId, actor.getId());
        if (!ProjectAccess.manages(actor) && !assigned) {
            throw new UnauthorizedActionException("You are not allowed to plan tasks on this project");
        }
    }

    private User requireResponsible(Long projectId, Long userId) {
        return supervisorRepository.findByProjectIdAndUserIdAndEndedAtIsNull(projectId, userId)
                .orElseThrow(() -> new IllegalArgumentException("The responsible person must be a supervisor of this project")).getUser();
    }

    /** A deadline must fall inside the planned window when one is set; a task after the end date would hide a delay. */
    private static void requireWithinPlan(Project project, LocalDate deadline) {
        if (project.getPlannedStartDate() != null && deadline.isBefore(project.getPlannedStartDate())) {
            throw new IllegalArgumentException("The deadline is before the project's planned start date");
        }
        if (project.getPlannedEndDate() != null && deadline.isAfter(project.getPlannedEndDate())) {
            throw new IllegalArgumentException("The deadline is after the project's planned end date");
        }
    }

    private ProjectPlanTask load(Long projectId, Long taskId) {
        ProjectPlanTask task = taskRepository.findWithProjectById(taskId).orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        if (!task.getProject().getId().equals(projectId)) {
            throw new ResourceNotFoundException("Task not found");
        }
        return task;
    }

    private void audit(Project project, String text) {
        auditLogService.record(AuditAction.PROJECT_TASK_CHANGED, "PROJECT", project.getId(), text + project.getProjectCode());
    }
}
