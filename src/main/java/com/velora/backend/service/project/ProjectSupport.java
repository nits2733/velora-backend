package com.velora.backend.service.project;

import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectEvent;
import com.velora.backend.entity.project.ProjectEventType;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.project.ProjectMapper;
import com.velora.backend.repository.project.ProjectEventRepository;
import com.velora.backend.repository.project.ProjectPlanTaskRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.project.ProjectSupervisorRepository;
import com.velora.backend.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

/** Loading, locking, access checks, event recording and response building shared by the project services. */
@Component
@RequiredArgsConstructor
class ProjectSupport {

    static final ZoneId OPS_ZONE = ZoneId.of("Asia/Kolkata");

    private final ProjectRepository projectRepository;
    private final ProjectSupervisorRepository supervisorRepository;
    private final ProjectPlanTaskRepository taskRepository;
    private final ProjectEventRepository eventRepository;
    private final AdvancePaymentGate paymentGate;
    private final ProjectMapper mapper;

    static LocalDate today() {
        return LocalDate.now(OPS_ZONE);
    }

    Project authorizedRead(UserPrincipal actor, Long id) {
        Project p = projectRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (ProjectAccess.seesAll(actor)) {
            return p;
        }
        if (ProjectAccess.isSupervisor(actor) && supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(id, actor.getId())) {
            return p;
        }
        throw new UnauthorizedActionException("You are not assigned to this project");
    }

    /** Takes the project row lock (serialising changes to it) and refuses a cancelled project. */
    Project lockLive(Long id) {
        projectRepository.findWithLockById(id).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        Project p = projectRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (!p.getStatus().isLive()) {
            throw new InvalidStateTransitionException("This project is cancelled");
        }
        return p;
    }

    boolean advanceMet(Project p) {
        return p.getAdvanceExceptionAt() != null || paymentGate.isSatisfied(p);
    }

    ProjectResponse view(UserPrincipal actor, Project p) {
        return mapper.toResponse(p, new ProjectMapper.Context(supervisorRepository.findByProjectIdAndEndedAtIsNull(p.getId()),
                taskRepository.findByProjectIdOrderByDeadlineAscIdAsc(p.getId()), advanceMet(p), ProjectAccess.commercial(actor),
                actor.getId(), today()));
    }

    void record(Project p, ProjectEventType type, User actor, String note) {
        eventRepository.save(ProjectEvent.builder().project(p).eventType(type).actor(actor)
                .note(note == null ? null : note.length() > 1000 ? note.substring(0, 1000) : note).build());
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
