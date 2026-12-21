package com.velora.backend.service.project;

import com.velora.backend.dto.project.AwaitingQuotationResponse;
import com.velora.backend.dto.project.CreateProjectRequest;
import com.velora.backend.dto.project.CustomerProjectResponse;
import com.velora.backend.dto.project.ProjectHistoryResponse;
import com.velora.backend.dto.project.ProjectListItem;
import com.velora.backend.dto.project.ProjectResponse;
import com.velora.backend.dto.project.UpdateProjectRequest;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectCodeCounter;
import com.velora.backend.entity.project.ProjectEvent;
import com.velora.backend.entity.project.ProjectEventType;
import com.velora.backend.entity.project.ProjectPlanTask;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.ProjectSupervisor;
import com.velora.backend.entity.project.SupervisorRole;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.commercial.CommercialQuotationMapper;
import com.velora.backend.mapper.project.ProjectMapper;
import com.velora.backend.repository.booking.BookingRepository;
import com.velora.backend.repository.project.ProjectCodeCounterRepository;
import com.velora.backend.repository.project.ProjectEventRepository;
import com.velora.backend.repository.project.ProjectPlanTaskRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.project.ProjectSupervisorRepository;
import com.velora.backend.repository.quotation.QuotationRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.util.PageResponse;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Projects, created by Admin from an accepted quotation. Creation and execution are separate operations: a project
 * is created in SETUP and may only start when it has a primary supervisor and the initial-payment condition is met
 * (a verified payment - not built yet - or a Director's recorded exception). Nothing here treats acceptance of a
 * quotation as a payment, and nothing bypasses those conditions.
 */
@Service
@RequiredArgsConstructor
public class ProjectService {

    private static final ZoneId OPS_ZONE = ProjectSupport.OPS_ZONE;
    private static final Set<ProjectStatus> LIVE = EnumSet.of(ProjectStatus.SETUP, ProjectStatus.IN_PROGRESS, ProjectStatus.ON_HOLD);

    private final ProjectRepository projectRepository;
    private final ProjectSupervisorRepository supervisorRepository;
    private final ProjectPlanTaskRepository taskRepository;
    private final ProjectEventRepository eventRepository;
    private final ProjectCodeCounterRepository counterRepository;
    private final QuotationRepository quotationRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ProjectSupervisorService supervisorService;
    private final ProjectSupport support;
    private final ProjectMapper mapper;
    private final AuditLogService auditLogService;

    @Value("${grihvasu.project.code-prefix:GV}")
    private String codePrefix = "GV";

    /** {@code created} is false when the quotation already had a project (a repeated or concurrent request). */
    public record Created(ProjectResponse project, boolean created) {
    }

    // ------------------------------------------------------------------ creating

    @Transactional
    public Created create(UserPrincipal actor, CreateProjectRequest request) {
        requireManage(actor);
        Quotation quotation = quotationRepository.findById(request.quotationId())
                .orElseThrow(() -> new ResourceNotFoundException("Quotation not found"));
        Booking booking = quotation.getBooking();
        // The booking row serialises every conversion of this request, so a concurrent duplicate waits here and then
        // finds the project; the unique constraints on the table are the backstop.
        bookingRepository.findWithLockById(booking.getId());
        var existing = projectRepository.findByQuotationId(quotation.getId());
        if (existing.isPresent()) {
            return new Created(support.view(actor, existing.get()), false);
        }
        if (quotation.getStatus() != QuotationStatus.ACCEPTED) {
            throw new InvalidStateTransitionException("A project can only be created from an accepted quotation");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new InvalidStateTransitionException("This request was cancelled");
        }
        requireDates(request.plannedStartDate(), request.plannedEndDate());
        User primary = request.primarySupervisorId() == null ? null : supervisorService.requireEligible(request.primarySupervisorId());

        User creator = userRepository.getReferenceById(actor.getId());
        Project project = projectRepository.save(Project.builder()
                .projectCode(nextCode()).booking(booking).quotation(quotation).quotationRevision(quotation.getRevision())
                .description(ProjectSupport.blankToNull(request.description()))
                .plannedStartDate(request.plannedStartDate()).plannedEndDate(request.plannedEndDate())
                .createdBy(creator).build());
        support.record(project, ProjectEventType.CREATED, creator, "Created from quotation " + CommercialQuotationMapper.number(quotation.getId())
                + " revision " + quotation.getRevision() + " as " + project.getProjectCode());
        auditLogService.record(AuditAction.PROJECT_CREATED, "PROJECT", project.getId(),
                "Created project " + project.getProjectCode() + " from request #" + booking.getId());
        if (primary != null) {
            supervisorService.assignPrimary(actor, project.getId(), primary.getId(), null);
        }
        return new Created(support.view(actor, project), true);
    }

    /** Issues GV-YYYY-NNN under a write lock on the single counter row; the number restarts each calendar year. */
    private String nextCode() {
        ProjectCodeCounter counter = counterRepository.findWithLockById(ProjectCodeCounter.ROW_ID)
                .orElseThrow(() -> new IllegalStateException("The project code counter is missing"));
        int year = LocalDate.now(OPS_ZONE).getYear();
        if (counter.getYear() != year) {
            counter.setYear(year);
            counter.setLastNumber(0);
        }
        counter.setLastNumber(counter.getLastNumber() + 1);
        counterRepository.saveAndFlush(counter);
        return String.format("%s-%d-%03d", codePrefix, year, counter.getLastNumber());
    }

    // ------------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public PageResponse<AwaitingQuotationResponse> awaitingCreation(UserPrincipal actor, Pageable pageable) {
        requireManage(actor);
        Specification<Quotation> spec = (root, query, cb) -> {
            var sub = query.subquery(Long.class);
            var p = sub.from(Project.class);
            sub.select(p.get("id")).where(cb.equal(p.get("quotation"), root));
            return cb.and(cb.equal(root.get("status"), QuotationStatus.ACCEPTED), cb.not(cb.exists(sub)),
                    cb.notEqual(root.get("booking").get("status"), BookingStatus.CANCELLED));
        };
        Page<Quotation> page = quotationRepository.findAll(spec, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "updatedAt")));
        return PageResponse.from(page.map(q -> new AwaitingQuotationResponse(q.getId(), CommercialQuotationMapper.number(q.getId()), q.getRevision(),
                q.getBooking().getId(), q.getBooking().getCustomer().getFullName(),
                q.getBooking().getCategory() == null ? null : q.getBooking().getCategory().getName(), q.getBooking().getLocation(),
                q.getTotalAmount(), q.getUpdatedAt())));
    }

    public record Filter(ProjectStatus status, String search, Long supervisorId, Boolean delayed, boolean mineOnly) {
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectListItem> list(UserPrincipal actor, Filter filter, Pageable pageable) {
        boolean all = ProjectAccess.seesAll(actor);
        if (!all && !ProjectAccess.isSupervisor(actor)) {
            throw new UnauthorizedActionException("You are not allowed to see projects");
        }
        boolean mine = filter.mineOnly() || !all;
        LocalDate today = LocalDate.now(OPS_ZONE);
        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (filter.status() != null) {
                ps.add(cb.equal(root.get("status"), filter.status()));
            }
            Long supervisorId = mine ? actor.getId() : filter.supervisorId();
            if (supervisorId != null) {
                var sub = query.subquery(Long.class);
                var s = sub.from(ProjectSupervisor.class);
                sub.select(s.get("id")).where(cb.equal(s.get("project"), root), cb.equal(s.get("user").get("id"), supervisorId), cb.isNull(s.get("endedAt")));
                ps.add(cb.exists(sub));
            }
            if (filter.search() != null && !filter.search().isBlank()) {
                String like = "%" + filter.search().trim().toLowerCase() + "%";
                var booking = root.join("booking");
                ps.add(cb.or(cb.like(cb.lower(root.get("projectCode")), like),
                        cb.like(cb.lower(booking.join("customer").get("fullName")), like),
                        cb.like(cb.lower(cb.coalesce(booking.<String>get("location"), "")), like)));
            }
            if (filter.delayed() != null) {
                var sub = query.subquery(Long.class);
                var t = sub.from(ProjectPlanTask.class);
                sub.select(t.get("id")).where(cb.equal(t.get("project"), root), cb.isNull(t.get("completedAt")), cb.lessThan(t.<LocalDate>get("deadline"), today));
                Predicate delayed = cb.and(cb.notEqual(root.get("status"), ProjectStatus.CANCELLED),
                        cb.or(cb.lessThan(root.<LocalDate>get("plannedEndDate"), today), cb.exists(sub)));
                ps.add(filter.delayed() ? delayed : cb.not(delayed));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        Page<Project> page = projectRepository.findAll(spec, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        List<Long> ids = page.getContent().stream().map(Project::getId).toList();
        Map<Long, List<ProjectSupervisor>> sup = ids.isEmpty() ? Map.of()
                : supervisorRepository.findByProjectIdInAndEndedAtIsNull(ids).stream().collect(Collectors.groupingBy(s -> s.getProject().getId()));
        Set<Long> late = ids.isEmpty() ? Set.of() : taskRepository.findByProjectIdInAndCompletedAtIsNullAndDeadlineBefore(ids, today).stream()
                .map(t -> t.getProject().getId()).collect(Collectors.toSet());
        return PageResponse.from(page.map(p -> {
            List<ProjectSupervisor> s = sup.getOrDefault(p.getId(), List.of());
            ProjectSupervisor primary = s.stream().filter(x -> x.getRole() == SupervisorRole.PRIMARY).findFirst().orElse(null);
            boolean delayed = p.getStatus() != ProjectStatus.CANCELLED
                    && ((p.getPlannedEndDate() != null && today.isAfter(p.getPlannedEndDate())) || late.contains(p.getId()));
            SupervisorRole myRole = s.stream().filter(x -> x.getUser().getId().equals(actor.getId())).map(ProjectSupervisor::getRole).findFirst().orElse(null);
            boolean ready = p.getStatus() == ProjectStatus.SETUP
                    && ProjectRules.startBlockers(primary != null, support.advanceMet(p)).isEmpty();
            var b = p.getBooking();
            return new ProjectListItem(p.getId(), p.getProjectCode(), p.getStatus(), b.getId(), b.getCustomer().getFullName(),
                    b.getCategory() == null ? null : b.getCategory().getName(), b.getLocation(),
                    primary == null ? null : primary.getUser().getFullName(), s.size(), p.getPlannedStartDate(), p.getPlannedEndDate(),
                    delayed, ready, myRole);
        }));
    }

    @Transactional(readOnly = true)
    public ProjectResponse get(UserPrincipal actor, Long id) {
        return support.view(actor, support.authorizedRead(actor, id));
    }

    @Transactional(readOnly = true)
    public ProjectHistoryResponse history(UserPrincipal actor, Long id) {
        Project p = support.authorizedRead(actor, id);
        return mapper.toHistory(eventRepository.findByProjectIdOrderByCreatedAtAscIdAsc(p.getId()),
                supervisorRepository.findByProjectIdOrderByAssignedAtAscIdAsc(p.getId()));
    }

    /** What the customer who owns the request may see: the reference, planned dates and supervisor. */
    @Transactional(readOnly = true)
    public CustomerProjectResponse customerView(Long customerId, Long bookingId) {
        Project p = projectRepository.findByBookingId(bookingId)
                .filter(x -> x.getBooking().getCustomer().getId().equals(customerId))
                .orElseThrow(() -> new ResourceNotFoundException("No project found for request: " + bookingId));
        String supervisor = supervisorRepository.findByProjectIdAndEndedAtIsNull(p.getId()).stream()
                .filter(s -> s.getRole() == SupervisorRole.PRIMARY).map(s -> s.getUser().getFullName()).findFirst().orElse(null);
        return new CustomerProjectResponse(p.getProjectCode(), p.getPlannedStartDate(), p.getPlannedEndDate(), supervisor);
    }

    // ------------------------------------------------------------------ changing

    @Transactional
    public ProjectResponse update(UserPrincipal actor, Long id, UpdateProjectRequest request) {
        requireManage(actor);
        Project p = support.lockLive(id);
        requireDates(request.plannedStartDate(), request.plannedEndDate());
        User user = userRepository.getReferenceById(actor.getId());
        boolean datesChanged = !java.util.Objects.equals(p.getPlannedStartDate(), request.plannedStartDate())
                || !java.util.Objects.equals(p.getPlannedEndDate(), request.plannedEndDate());
        boolean textChanged = !java.util.Objects.equals(p.getDescription(), ProjectSupport.blankToNull(request.description()));
        if (datesChanged) {
            support.record(p, ProjectEventType.DATES_CHANGED, user, "Planned " + p.getPlannedStartDate() + " to " + p.getPlannedEndDate()
                    + " became " + request.plannedStartDate() + " to " + request.plannedEndDate());
        }
        if (textChanged) {
            support.record(p, ProjectEventType.DETAILS_CHANGED, user, "Project description changed");
        }
        p.setPlannedStartDate(request.plannedStartDate());
        p.setPlannedEndDate(request.plannedEndDate());
        p.setDescription(ProjectSupport.blankToNull(request.description()));
        if (datesChanged || textChanged) {
            auditLogService.record(AuditAction.PROJECT_DETAILS_CHANGED, "PROJECT", p.getId(),
                    "Changed " + (datesChanged ? "planned dates" : "details") + " of project " + p.getProjectCode());
        }
        return support.view(actor, p);
    }

    /** SETUP to IN_PROGRESS: only with a primary supervisor and the initial-payment condition met. */
    @Transactional
    public ProjectResponse start(UserPrincipal actor, Long id) {
        requireManage(actor);
        Project p = support.lockLive(id);
        if (p.getStatus() != ProjectStatus.SETUP) {
            throw new InvalidStateTransitionException("Only a project in setup can be started");
        }
        boolean hasPrimary = supervisorRepository.existsByProjectIdAndRoleAndEndedAtIsNull(p.getId(), SupervisorRole.PRIMARY);
        List<String> blockers = ProjectRules.startBlockers(hasPrimary, support.advanceMet(p));
        if (!blockers.isEmpty()) {
            throw new InvalidStateTransitionException("This project cannot start yet: " + String.join("; ", blockers));
        }
        return transition(actor, p, ProjectStatus.IN_PROGRESS, ProjectEventType.STARTED, null);
    }

    @Transactional
    public ProjectResponse hold(UserPrincipal actor, Long id, String reason) {
        requireManage(actor);
        Project p = support.lockLive(id);
        requireStatus(p, ProjectStatus.IN_PROGRESS, "Only a project in progress can be put on hold");
        return transition(actor, p, ProjectStatus.ON_HOLD, ProjectEventType.PUT_ON_HOLD, reason);
    }

    @Transactional
    public ProjectResponse resume(UserPrincipal actor, Long id) {
        requireManage(actor);
        Project p = support.lockLive(id);
        requireStatus(p, ProjectStatus.ON_HOLD, "Only a project on hold can be resumed");
        return transition(actor, p, ProjectStatus.IN_PROGRESS, ProjectEventType.RESUMED, null);
    }

    @Transactional
    public ProjectResponse cancel(UserPrincipal actor, Long id, String reason) {
        requireManage(actor);
        Project p = support.lockLive(id);
        return transition(actor, p, ProjectStatus.CANCELLED, ProjectEventType.CANCELLED, reason);
    }

    /**
     * A Director (who may change payment terms and grant credit) allows a project to start without the initial
     * payment. Recorded with who, when and why; there is no other way past the payment condition.
     */
    @Transactional
    public ProjectResponse grantAdvanceException(UserPrincipal actor, Long id, String reason) {
        if (!actor.isInternal() || !actor.hasPermission(Permission.MANAGE_PAYMENT_TERMS)) {
            throw new UnauthorizedActionException("Only a Director can authorise starting a project without the initial payment");
        }
        Project p = support.lockLive(id);
        requireStatus(p, ProjectStatus.SETUP, "The exception only applies before the project starts");
        if (p.getAdvanceExceptionAt() != null) {
            throw new InvalidStateTransitionException("An exception has already been recorded for this project");
        }
        User user = userRepository.getReferenceById(actor.getId());
        p.setAdvanceExceptionReason(reason.trim());
        p.setAdvanceExceptionBy(user);
        p.setAdvanceExceptionAt(Instant.now());
        support.record(p, ProjectEventType.ADVANCE_EXCEPTION_GRANTED, user, reason.trim());
        auditLogService.record(AuditAction.PROJECT_ADVANCE_EXCEPTION, "PROJECT", p.getId(),
                "Authorised starting project " + p.getProjectCode() + " without the initial payment");
        return support.view(actor, p);
    }

    // ------------------------------------------------------------------ shared with the sibling services

    private ProjectResponse transition(UserPrincipal actor, Project p, ProjectStatus to, ProjectEventType type, String reason) {
        User user = userRepository.getReferenceById(actor.getId());
        ProjectStatus from = p.getStatus();
        p.setStatus(to);
        support.record(p, type, user, ProjectSupport.blankToNull(reason));
        auditLogService.record(AuditAction.PROJECT_STATUS_CHANGED, "PROJECT", p.getId(),
                "Project " + p.getProjectCode() + ": " + from + " to " + to);
        return support.view(actor, p);
    }

    private static void requireStatus(Project p, ProjectStatus expected, String message) {
        if (p.getStatus() != expected) {
            throw new InvalidStateTransitionException(message);
        }
    }

    static void requireDates(LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new IllegalArgumentException("The planned end date cannot be before the planned start date");
        }
    }

    private static void requireManage(UserPrincipal actor) {
        if (!ProjectAccess.manages(actor)) {
            throw new UnauthorizedActionException("You do not have permission to manage projects");
        }
    }

}
