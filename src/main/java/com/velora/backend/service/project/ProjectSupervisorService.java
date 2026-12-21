package com.velora.backend.service.project;

import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.dto.project.SupervisorOptionResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectEventType;
import com.velora.backend.entity.project.ProjectPlanTask;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.ProjectSupervisor;
import com.velora.backend.entity.project.SupervisorRole;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.repository.project.ProjectPlanTaskRepository;
import com.velora.backend.repository.project.ProjectSupervisorRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Supervisor assignment. Every project has exactly one primary supervisor (accountable for its performance) and any
 * number of additional ones with the same operational powers. Only a staff account that was explicitly given the
 * supervisor duty can be assigned: a STAFF account is not a supervisor by default. Assignments are never deleted;
 * ending one keeps the row as history.
 */
@Service
@RequiredArgsConstructor
public class ProjectSupervisorService {

    private static final Set<ProjectStatus> LIVE = EnumSet.of(ProjectStatus.SETUP, ProjectStatus.IN_PROGRESS, ProjectStatus.ON_HOLD);

    private final ProjectSupervisorRepository supervisorRepository;
    private final ProjectPlanTaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ProjectSupport support;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    /** Active staff holding the supervisor duty, each with their live-project counts. */
    @Transactional(readOnly = true)
    public List<SupervisorOptionResponse> eligible(UserPrincipal actor) {
        if (!ProjectAccess.seesAll(actor)) {
            throw new UnauthorizedActionException("You do not have permission to see supervisors");
        }
        return userRepository.findByRoleIn(List.of(Role.STAFF), Pageable.unpaged()).stream().filter(this::isEligible)
                .map(u -> new SupervisorOptionResponse(u.getId(), u.getFullName(), u.getEmail(),
                        supervisorRepository.countByUserIdAndRoleAndEndedAtIsNullAndProject_StatusIn(u.getId(), SupervisorRole.PRIMARY, LIVE),
                        supervisorRepository.countByUserIdAndRoleAndEndedAtIsNullAndProject_StatusIn(u.getId(), SupervisorRole.ADDITIONAL, LIVE)))
                .toList();
    }

    /** @throws IllegalArgumentException when the person cannot be a supervisor */
    User requireEligible(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!isEligible(user)) {
            throw new IllegalArgumentException("A supervisor must be an active staff member who has been given the supervisor duty");
        }
        return user;
    }

    private boolean isEligible(User user) {
        if (user.getRole() != Role.STAFF || user.getAccountStatus() == AccountStatus.SUSPENDED) {
            return false;
        }
        Hibernate.initialize(user.getPermissions());
        return UserPrincipal.fromEntity(user).hasPermission(Permission.SUPERVISE_PROJECTS);
    }

    /**
     * Makes {@code userId} the primary supervisor. A previous primary's assignment is ended (kept as history) and
     * their open planning tasks move to the new primary. Repeating the same assignment changes nothing.
     */
    @Transactional
    public ProjectResponse assignPrimary(UserPrincipal actor, Long projectId, Long userId, String reason) {
        requireManage(actor);
        Project project = support.lockLive(projectId);
        User user = requireEligible(userId);
        User acting = userRepository.getReferenceById(actor.getId());
        ProjectSupervisor current = supervisorRepository.findByProjectIdAndRoleAndEndedAtIsNull(projectId, SupervisorRole.PRIMARY).orElse(null);
        if (current != null && current.getUser().getId().equals(userId)) {
            return support.view(actor, project);
        }
        String note = ProjectSupport.blankToNull(reason);
        if (current != null) {
            end(current, acting, note == null ? "Replaced as primary supervisor" : note);
        }
        ProjectSupervisor promoted = supervisorRepository.findByProjectIdAndUserIdAndEndedAtIsNull(projectId, userId).orElse(null);
        if (promoted != null) {
            end(promoted, acting, "Promoted to primary supervisor");
        }
        supervisorRepository.flush();   // the unique "one active primary" index is checked per statement
        supervisorRepository.save(ProjectSupervisor.builder().project(project).user(user).role(SupervisorRole.PRIMARY).assignedBy(acting).build());
        int moved = current == null ? 0 : moveOpenTasks(projectId, current.getUser().getId(), user);
        support.record(project, current == null ? ProjectEventType.PRIMARY_ASSIGNED : ProjectEventType.PRIMARY_REPLACED, acting,
                (current == null ? "Primary supervisor: " + user.getFullName()
                        : "Primary supervisor changed from " + current.getUser().getFullName() + " to " + user.getFullName())
                        + (moved > 0 ? "; " + moved + " open task(s) moved to the new primary" : "") + (note == null ? "" : ". " + note));
        auditLogService.record(AuditAction.PROJECT_SUPERVISOR_CHANGED, "PROJECT", projectId,
                "Set " + user.getFullName() + " as primary supervisor of " + project.getProjectCode());
        notify(user, NotificationType.PROJECT_ASSIGNED, "You are the primary supervisor",
                "You were made the primary supervisor of project " + project.getProjectCode() + ".", project);
        if (current != null) {
            notify(current.getUser(), NotificationType.PROJECT_UNASSIGNED, "Project reassigned",
                    "You are no longer the primary supervisor of project " + project.getProjectCode() + ".", project);
        }
        return support.view(actor, project);
    }

    @Transactional
    public ProjectResponse addAdditional(UserPrincipal actor, Long projectId, Long userId) {
        requireManage(actor);
        Project project = support.lockLive(projectId);
        User user = requireEligible(userId);
        if (supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(projectId, userId)) {
            throw new DuplicateResourceException("That person is already a supervisor on this project");
        }
        User acting = userRepository.getReferenceById(actor.getId());
        supervisorRepository.save(ProjectSupervisor.builder().project(project).user(user).role(SupervisorRole.ADDITIONAL).assignedBy(acting).build());
        support.record(project, ProjectEventType.SUPERVISOR_ADDED, acting, "Additional supervisor: " + user.getFullName());
        auditLogService.record(AuditAction.PROJECT_SUPERVISOR_CHANGED, "PROJECT", projectId,
                "Added " + user.getFullName() + " as additional supervisor of " + project.getProjectCode());
        notify(user, NotificationType.PROJECT_ASSIGNED, "You were added to a project",
                "You were added as a supervisor of project " + project.getProjectCode() + ".", project);
        return support.view(actor, project);
    }

    /** Removes an additional supervisor. The primary is never removed, only replaced (so a project is never left without one). */
    @Transactional
    public ProjectResponse removeAdditional(UserPrincipal actor, Long projectId, Long userId, String reason) {
        requireManage(actor);
        Project project = support.lockLive(projectId);
        ProjectSupervisor row = supervisorRepository.findByProjectIdAndUserIdAndEndedAtIsNull(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("That person is not a supervisor on this project"));
        if (row.getRole() == SupervisorRole.PRIMARY) {
            throw new InvalidStateTransitionException("The primary supervisor cannot be removed. Assign a new primary instead");
        }
        User acting = userRepository.getReferenceById(actor.getId());
        ProjectSupervisor primary = supervisorRepository.findByProjectIdAndRoleAndEndedAtIsNull(projectId, SupervisorRole.PRIMARY).orElse(null);
        end(row, acting, ProjectSupport.blankToNull(reason));
        int moved = primary == null ? 0 : moveOpenTasks(projectId, userId, primary.getUser());
        support.record(project, ProjectEventType.SUPERVISOR_REMOVED, acting, "Removed additional supervisor " + row.getUser().getFullName()
                + (moved > 0 ? "; " + moved + " open task(s) moved to the primary" : ""));
        auditLogService.record(AuditAction.PROJECT_SUPERVISOR_CHANGED, "PROJECT", projectId,
                "Removed " + row.getUser().getFullName() + " from " + project.getProjectCode());
        notify(row.getUser(), NotificationType.PROJECT_UNASSIGNED, "Removed from a project",
                "You are no longer a supervisor of project " + project.getProjectCode() + ".", project);
        return support.view(actor, project);
    }

    private void end(ProjectSupervisor row, User by, String reason) {
        row.setEndedAt(Instant.now());
        row.setEndedBy(by);
        row.setEndReason(reason == null ? null : reason.length() > 300 ? reason.substring(0, 300) : reason);
        supervisorRepository.save(row);
    }

    private int moveOpenTasks(Long projectId, Long fromUserId, User to) {
        List<ProjectPlanTask> open = taskRepository.findByProjectIdAndResponsibleIdAndCompletedAtIsNull(projectId, fromUserId);
        open.forEach(t -> t.setResponsible(to));
        return open.size();
    }

    private void notify(User recipient, NotificationType type, String title, String body, Project project) {
        notificationService.create(recipient, type, title, body, project.getBooking().getId());
    }

    private static void requireManage(UserPrincipal actor) {
        if (!ProjectAccess.manages(actor)) {
            throw new UnauthorizedActionException("You do not have permission to manage projects");
        }
    }
}
