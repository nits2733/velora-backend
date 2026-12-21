package com.velora.backend.service.project;

import com.velora.backend.dto.project.CreateProjectRequest;
import com.velora.backend.dto.project.SaveTaskRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.booking.BookingStatus;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.ProjectPlanTask;
import com.velora.backend.entity.project.ProjectStatus;
import com.velora.backend.entity.project.ProjectSupervisor;
import com.velora.backend.entity.project.SupervisorRole;
import com.velora.backend.entity.quotation.Quotation;
import com.velora.backend.entity.quotation.QuotationStatus;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.UnauthorizedActionException;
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
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServicesTest {

    @Mock ProjectRepository projectRepository;
    @Mock ProjectSupervisorRepository supervisorRepository;
    @Mock ProjectPlanTaskRepository taskRepository;
    @Mock ProjectEventRepository eventRepository;
    @Mock ProjectCodeCounterRepository counterRepository;
    @Mock QuotationRepository quotationRepository;
    @Mock BookingRepository bookingRepository;
    @Mock UserRepository userRepository;
    @Mock AdvancePaymentGate paymentGate;
    @Mock NotificationService notificationService;
    @Mock AuditLogService auditLogService;

    private ProjectService projects;
    private ProjectSupervisorService supervisors;
    private ProjectTaskService tasks;

    private Booking booking;
    private Quotation quotation;
    private Project project;
    private final List<ProjectSupervisor> active = new ArrayList<>();

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal manager = staff(1, Permission.CREATE_PROJECTS);
    private final UserPrincipal director = staff(2, Permission.MANAGE_PAYMENT_TERMS);
    private final UserPrincipal supervisorP = staff(3, Permission.SUPERVISE_PROJECTS);

    private User user(long id, Role role, AccountStatus status, Permission... perms) {
        User u = User.builder().id(id).fullName("U" + id).email("u" + id + "@t.test").role(role).accountStatus(status).build();
        u.getPermissions().addAll(Set.of(perms));
        lenient().when(userRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    @BeforeEach
    void setUp() {
        ProjectSupport support = new ProjectSupport(projectRepository, supervisorRepository, taskRepository, eventRepository, paymentGate, new ProjectMapper());
        supervisors = new ProjectSupervisorService(supervisorRepository, taskRepository, userRepository, support, notificationService, auditLogService);
        projects = new ProjectService(projectRepository, supervisorRepository, taskRepository, eventRepository, counterRepository,
                quotationRepository, bookingRepository, userRepository, supervisors, support, new ProjectMapper(), auditLogService);
        tasks = new ProjectTaskService(taskRepository, supervisorRepository, userRepository, support, auditLogService);

        User customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
        booking = Booking.builder().id(5L).customer(customer).status(BookingStatus.PENDING_ASSIGNMENT).build();
        quotation = Quotation.builder().id(7L).booking(booking).status(QuotationStatus.ACCEPTED).totalAmount(new java.math.BigDecimal("1000")).build();
        project = Project.builder().id(9L).projectCode("GV-2026-001").booking(booking).quotation(quotation).quotationRevision(1)
                .status(ProjectStatus.SETUP).createdBy(user(1, Role.STAFF, AccountStatus.ACTIVE)).build();

        lenient().when(quotationRepository.findById(7L)).thenReturn(Optional.of(quotation));
        lenient().when(projectRepository.findById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findWithLockById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.save(any(Project.class))).thenAnswer(i -> { Project p = i.getArgument(0); p.setId(9L); return p; });
        lenient().when(userRepository.getReferenceById(any())).thenAnswer(i -> User.builder().id(i.getArgument(0)).fullName("actor").build());
        lenient().when(supervisorRepository.findByProjectIdAndEndedAtIsNull(9L)).thenAnswer(i -> new ArrayList<>(active.stream().filter(ProjectSupervisor::isActive).toList()));
        lenient().when(supervisorRepository.existsByProjectIdAndRoleAndEndedAtIsNull(9L, SupervisorRole.PRIMARY))
                .thenAnswer(i -> active.stream().anyMatch(s -> s.isActive() && s.getRole() == SupervisorRole.PRIMARY));
        lenient().when(supervisorRepository.save(any(ProjectSupervisor.class))).thenAnswer(i -> {
            ProjectSupervisor s = i.getArgument(0);
            if (!active.contains(s)) active.add(s);
            return s;
        });
        lenient().when(taskRepository.findByProjectIdOrderByDeadlineAscIdAsc(9L)).thenReturn(List.of());
    }

    private void assign(User u, SupervisorRole role) {
        active.add(ProjectSupervisor.builder().project(project).user(u).role(role).assignedBy(u).build());
    }

    // ------------------------------------------------------------------ creation

    @Test
    void onlyAProjectManagerMayCreate() {
        assertThatThrownBy(() -> projects.create(supervisorP, new CreateProjectRequest(7L, null, null, null, null))).isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> projects.create(director, new CreateProjectRequest(7L, null, null, null, null))).isInstanceOf(UnauthorizedActionException.class);
        verify(projectRepository, never()).save(any());
    }

    @Test
    void aQuotationThatIsNotAcceptedCannotBecomeAProject() {
        quotation.setStatus(QuotationStatus.SENT);
        when(projectRepository.findByQuotationId(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> projects.create(manager, new CreateProjectRequest(7L, null, null, null, null)))
                .isInstanceOf(InvalidStateTransitionException.class);
        verify(projectRepository, never()).save(any());
    }

    @Test
    void repeatingConversionReturnsTheExistingProjectWithoutCreatingAnother() {
        when(projectRepository.findByQuotationId(7L)).thenReturn(Optional.of(project));
        var result = projects.create(manager, new CreateProjectRequest(7L, null, null, null, null));
        assertThat(result.created()).isFalse();
        assertThat(result.project().projectCode()).isEqualTo("GV-2026-001");
        verify(projectRepository, never()).save(any());
        verify(counterRepository, never()).findWithLockById(any());
    }

    @Test
    void conversionLocksTheBookingBeforeLookingForAnExistingProject() {
        when(projectRepository.findByQuotationId(7L)).thenReturn(Optional.of(project));
        projects.create(manager, new CreateProjectRequest(7L, null, null, null, null));
        var order = org.mockito.Mockito.inOrder(bookingRepository, projectRepository);
        order.verify(bookingRepository).findWithLockById(5L);
        order.verify(projectRepository).findByQuotationId(7L);
    }

    @Test
    void aCancelledRequestCannotBecomeAProject() {
        booking.setStatus(BookingStatus.CANCELLED);
        when(projectRepository.findByQuotationId(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> projects.create(manager, new CreateProjectRequest(7L, null, null, null, null))).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void endDateBeforeStartDateIsRefused() {
        when(projectRepository.findByQuotationId(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> projects.create(manager, new CreateProjectRequest(7L, null, LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 1), null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ execution gate

    @Test
    void startNeedsAPrimarySupervisorEvenWithTheAdvanceException() {
        project.setAdvanceExceptionAt(java.time.Instant.now());
        assertThatThrownBy(() -> projects.start(manager, 9L)).isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("primary supervisor");
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.SETUP);
    }

    @Test
    void startNeedsThePaymentConditionEvenWithAPrimarySupervisor() {
        assign(user(20, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS), SupervisorRole.PRIMARY);
        when(paymentGate.isSatisfied(project)).thenReturn(false);
        assertThatThrownBy(() -> projects.start(manager, 9L)).isInstanceOf(InvalidStateTransitionException.class).hasMessageContaining("payment");
        assertThat(project.getStatus()).isEqualTo(ProjectStatus.SETUP);
    }

    @Test
    void startsWithAPrimaryAndAVerifiedPayment() {
        assign(user(20, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS), SupervisorRole.PRIMARY);
        when(paymentGate.isSatisfied(project)).thenReturn(true);
        assertThat(projects.start(manager, 9L).status()).isEqualTo(ProjectStatus.IN_PROGRESS);
    }

    @Test
    void startsWithAPrimaryAndARecordedDirectorException() {
        assign(user(20, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS), SupervisorRole.PRIMARY);
        project.setAdvanceExceptionAt(java.time.Instant.now());
        assertThat(projects.start(manager, 9L).status()).isEqualTo(ProjectStatus.IN_PROGRESS);
    }

    @Test
    void onlyADirectorMayGrantTheAdvanceExceptionAndItIsRecorded() {
        assertThatThrownBy(() -> projects.grantAdvanceException(manager, 9L, "reason")).isInstanceOf(UnauthorizedActionException.class);
        assertThat(projects.grantAdvanceException(director, 9L, " Agreed in writing ").payment().advanceCondition()).isEqualTo("EXCEPTION");
        assertThat(project.getAdvanceExceptionReason()).isEqualTo("Agreed in writing");
        assertThat(project.getAdvanceExceptionBy().getId()).isEqualTo(2L);
        assertThatThrownBy(() -> projects.grantAdvanceException(director, 9L, "again")).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void aCancelledProjectCannotBeStarted() {
        project.setStatus(ProjectStatus.CANCELLED);
        assertThatThrownBy(() -> projects.start(manager, 9L)).isInstanceOf(InvalidStateTransitionException.class);
    }

    // ------------------------------------------------------------------ access

    @Test
    void anUnassignedSupervisorCannotReadAProjectButAnAssignedOneCan() {
        assertThatThrownBy(() -> projects.get(supervisorP, 9L)).isInstanceOf(UnauthorizedActionException.class);
        when(supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(9L, 3L)).thenReturn(true);
        assertThat(projects.get(supervisorP, 9L).projectCode()).isEqualTo("GV-2026-001");
    }

    @Test
    void staffWithoutProjectDutiesSeeNothing() {
        assertThatThrownBy(() -> projects.get(staff(4, Permission.MANAGE_CUSTOMERS), 9L)).isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void aSupervisorNeverReceivesPrices() {
        when(supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(9L, 3L)).thenReturn(true);
        assertThat(projects.get(supervisorP, 9L).quotation().totalAmount()).isNull();
        assertThat(projects.get(manager, 9L).quotation().totalAmount()).isEqualByComparingTo("1000");
    }

    // ------------------------------------------------------------------ supervisors

    @Test
    void onlyActiveStaffWithTheSupervisorDutyAreEligible() {
        user(30, Role.STAFF, AccountStatus.ACTIVE, Permission.MANAGE_CUSTOMERS);
        user(31, Role.STAFF, AccountStatus.SUSPENDED, Permission.SUPERVISE_PROJECTS);
        user(32, Role.CUSTOMER, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        user(33, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        for (long id : new long[]{30, 31, 32}) {
            assertThatThrownBy(() -> supervisors.assignPrimary(manager, 9L, id, null)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(supervisors.assignPrimary(manager, 9L, 33L, null).primarySupervisor().id()).isEqualTo(33L);
    }

    @Test
    void aDuplicateAdditionalSupervisorIsRefused() {
        user(33, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        when(supervisorRepository.existsByProjectIdAndUserIdAndEndedAtIsNull(9L, 33L)).thenReturn(true);
        assertThatThrownBy(() -> supervisors.addAdditional(manager, 9L, 33L)).isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void thePrimaryCanOnlyBeReplacedNotRemoved() {
        User u = user(33, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        ProjectSupervisor primary = ProjectSupervisor.builder().project(project).user(u).role(SupervisorRole.PRIMARY).assignedBy(u).build();
        when(supervisorRepository.findByProjectIdAndUserIdAndEndedAtIsNull(9L, 33L)).thenReturn(Optional.of(primary));
        assertThatThrownBy(() -> supervisors.removeAdditional(manager, 9L, 33L, null)).isInstanceOf(InvalidStateTransitionException.class);
        assertThat(primary.isActive()).isTrue();
    }

    @Test
    void replacingThePrimaryEndsTheOldAssignmentKeepsHistoryAndMovesOpenTasks() {
        User old = user(33, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        User next = user(34, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        ProjectSupervisor oldRow = ProjectSupervisor.builder().project(project).user(old).role(SupervisorRole.PRIMARY).assignedBy(old).build();
        active.add(oldRow);
        when(supervisorRepository.findByProjectIdAndRoleAndEndedAtIsNull(9L, SupervisorRole.PRIMARY)).thenReturn(Optional.of(oldRow));
        ProjectPlanTask open = ProjectPlanTask.builder().id(1L).project(project).title("Paint").deadline(LocalDate.now().plusDays(3)).responsible(old).build();
        when(taskRepository.findByProjectIdAndResponsibleIdAndCompletedAtIsNull(9L, 33L)).thenReturn(List.of(open));

        supervisors.assignPrimary(manager, 9L, 34L, "Workload");

        assertThat(oldRow.isActive()).isFalse();
        assertThat(oldRow.getEndReason()).isEqualTo("Workload");
        assertThat(oldRow.getEndedBy().getId()).isEqualTo(1L);
        assertThat(active.stream().filter(s -> s.isActive() && s.getRole() == SupervisorRole.PRIMARY)).singleElement()
                .satisfies(s -> assertThat(s.getUser().getId()).isEqualTo(next.getId()));
        assertThat(open.getResponsible().getId()).isEqualTo(34L);
    }

    // ------------------------------------------------------------------ tasks

    @Test
    void taskDeadlinesAreValidatedAgainstThePlanAndTheResponsibleMustBeASupervisor() {
        project.setPlannedStartDate(LocalDate.of(2027, 1, 1));
        project.setPlannedEndDate(LocalDate.of(2027, 1, 31));
        User u = user(33, Role.STAFF, AccountStatus.ACTIVE, Permission.SUPERVISE_PROJECTS);
        when(supervisorRepository.findByProjectIdAndUserIdAndEndedAtIsNull(9L, 33L))
                .thenReturn(Optional.of(ProjectSupervisor.builder().project(project).user(u).role(SupervisorRole.PRIMARY).assignedBy(u).build()));
        assertThatThrownBy(() -> tasks.add(manager, 9L, new SaveTaskRequest("x", LocalDate.of(2027, 2, 2), 33L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tasks.add(manager, 9L, new SaveTaskRequest("x", LocalDate.of(2026, 12, 30), 33L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tasks.add(manager, 9L, new SaveTaskRequest("x", LocalDate.of(2027, 1, 10), 99L))).isInstanceOf(IllegalArgumentException.class);
        assertThat(tasks.add(manager, 9L, new SaveTaskRequest("x", LocalDate.of(2027, 1, 10), 33L))).isNotNull();
    }

    @Test
    void anUnassignedSupervisorCannotPlanTasks() {
        assertThatThrownBy(() -> tasks.add(supervisorP, 9L, new SaveTaskRequest("x", LocalDate.of(2027, 1, 10), 3L))).isInstanceOf(UnauthorizedActionException.class);
    }
}
