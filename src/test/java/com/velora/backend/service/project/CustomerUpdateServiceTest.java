package com.velora.backend.service.project;

import com.velora.backend.dto.project.CustomerProgressUpdateResponse;
import com.velora.backend.dto.project.CustomerUpdateResponse;
import com.velora.backend.dto.project.SaveCustomerUpdateRequest;
import com.velora.backend.entity.booking.Booking;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.project.CustomerUpdate;
import com.velora.backend.entity.project.MediaPhase;
import com.velora.backend.entity.project.Project;
import com.velora.backend.entity.project.UpdateStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.InvalidStateTransitionException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.project.CustomerUpdateMapper;
import com.velora.backend.repository.project.CustomerUpdateRepository;
import com.velora.backend.repository.project.ProjectRepository;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.audit.AuditLogService;
import com.velora.backend.service.media.ImageUrlPolicy;
import com.velora.backend.service.notification.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerUpdateServiceTest {

    @Mock CustomerUpdateRepository updateRepository;
    @Mock ProjectRepository projectRepository;
    @Mock UserRepository userRepository;
    @Mock NotificationService notificationService;
    @Mock AuditLogService auditLogService;
    @Mock ImageUrlPolicy imageUrlPolicy;

    private CustomerUpdateService service;
    private Project project;
    private User customer;

    private static UserPrincipal staff(long id, Permission... p) {
        return new UserPrincipal(id, "s" + id + "@t.test", "h", Role.STAFF, false, null, Set.of(p));
    }

    private final UserPrincipal author = staff(6, Permission.CREATE_PROJECTS);
    private final UserPrincipal supervisor = staff(3, Permission.SUPERVISE_PROJECTS);

    @BeforeEach
    void setUp() {
        service = new CustomerUpdateService(updateRepository, projectRepository, userRepository, new CustomerUpdateMapper(), notificationService,
                auditLogService, imageUrlPolicy);
        customer = User.builder().id(100L).fullName("Cust").role(Role.CUSTOMER).build();
        Booking booking = Booking.builder().id(5L).customer(customer).build();
        project = Project.builder().id(9L).projectCode("GV-2026-001").booking(booking).build();
        lenient().when(projectRepository.findWithLockById(9L)).thenReturn(Optional.of(project));
        lenient().when(projectRepository.findByBookingId(5L)).thenReturn(Optional.of(project));
        lenient().when(userRepository.getReferenceById(6L)).thenReturn(User.builder().id(6L).fullName("Admin A").build());
        lenient().when(updateRepository.saveAndFlush(any(CustomerUpdate.class))).thenAnswer(i -> {
            CustomerUpdate u = i.getArgument(0);
            u.setId(70L);
            return u;
        });
    }

    private CustomerUpdate draft() {
        return CustomerUpdate.builder().id(70L).project(project).updateDate(LocalDate.of(2027, 3, 1)).summary("Painting started")
                .createdBy(User.builder().id(6L).fullName("Admin A").build()).build();
    }

    @Test
    void create_savesDraftWithValidatedPhotos() {
        CustomerUpdateResponse r = service.create(author, 9L, new SaveCustomerUpdateRequest(LocalDate.now(), "  Painting started  ", " 40% done ",
                List.of(new SaveCustomerUpdateRequest.Photo("https://c/1.jpg", MediaPhase.PROGRESS))));

        assertThat(r.status()).isEqualTo(UpdateStatus.DRAFT);
        assertThat(r.summary()).isEqualTo("Painting started");
        assertThat(r.progressLabel()).isEqualTo("40% done");
        assertThat(r.photos()).hasSize(1);
        verify(imageUrlPolicy).requireOwnImage(eq("https://c/1.jpg"), any());
        verify(notificationService, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void create_defaultsDateToToday_andRejectsFarFutureDate() {
        assertThat(service.create(author, 9L, new SaveCustomerUpdateRequest(null, "x", null, null)).updateDate()).isEqualTo(LocalDate.now());
        assertThatThrownBy(() -> service.create(author, 9L, new SaveCustomerUpdateRequest(LocalDate.now().plusDays(5), "x", null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void create_rejectsForeignImageUrl() {
        org.mockito.Mockito.doThrow(new IllegalArgumentException("photo url must be an image uploaded through the app"))
                .when(imageUrlPolicy).requireOwnImage(eq("https://evil/x.jpg"), any());
        assertThatThrownBy(() -> service.create(author, 9L, new SaveCustomerUpdateRequest(null, "x", null,
                List.of(new SaveCustomerUpdateRequest.Photo("https://evil/x.jpg", MediaPhase.AFTER)))))
                .isInstanceOf(IllegalArgumentException.class);
        verify(updateRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_requiresProjectManagementPermission_notSupervisor() {
        assertThatThrownBy(() -> service.create(supervisor, 9L, new SaveCustomerUpdateRequest(null, "x", null, null)))
                .isInstanceOf(UnauthorizedActionException.class);
        verify(updateRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_unknownProject_is404() {
        when(projectRepository.findWithLockById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(author, 404L, new SaveCustomerUpdateRequest(null, "x", null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void publish_notifiesCustomer_andCannotBePublishedTwice() {
        CustomerUpdate u = draft();
        when(updateRepository.findById(70L)).thenReturn(Optional.of(u));

        CustomerUpdateResponse r = service.publish(author, 70L);

        assertThat(r.status()).isEqualTo(UpdateStatus.PUBLISHED);
        assertThat(r.publishedAt()).isNotNull();
        verify(notificationService).create(eq(customer), eq(NotificationType.PROJECT_UPDATE_PUBLISHED), any(), any(), eq(5L));
        assertThatThrownBy(() -> service.publish(author, 70L)).isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void update_ofPublishedMustBeWithdrawnFirst() {
        CustomerUpdate u = draft();
        u.setStatus(UpdateStatus.PUBLISHED);
        when(updateRepository.findById(70L)).thenReturn(Optional.of(u));
        assertThatThrownBy(() -> service.update(author, 70L, new SaveCustomerUpdateRequest(null, "changed", null, null)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    void withdraw_onlyPublished() {
        CustomerUpdate u = draft();
        when(updateRepository.findById(70L)).thenReturn(Optional.of(u));
        assertThatThrownBy(() -> service.withdraw(author, 70L)).isInstanceOf(InvalidStateTransitionException.class);
        u.setStatus(UpdateStatus.PUBLISHED);
        assertThat(service.withdraw(author, 70L).status()).isEqualTo(UpdateStatus.WITHDRAWN);
    }

    @Test
    void forCustomer_ownRequestOnly_andShapeHasNoInternalFields() {
        CustomerUpdate u = draft();
        u.setStatus(UpdateStatus.PUBLISHED);
        when(updateRepository.findByProjectIdAndStatus(eq(9L), eq(UpdateStatus.PUBLISHED), any())).thenReturn(new PageImpl<>(List.of(u)));

        var page = service.forCustomer(100L, 5L, PageRequest.of(0, 10));
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).summary()).isEqualTo("Painting started");
        assertThatThrownBy(() -> service.forCustomer(999L, 5L, PageRequest.of(0, 10))).isInstanceOf(ResourceNotFoundException.class);

        assertThat(Arrays.stream(CustomerProgressUpdateResponse.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly("id", "date", "summary", "progressLabel", "publishedAt", "photos");
    }

    @Test
    void listForProject_needsProjectViewPermission() {
        assertThatThrownBy(() -> service.listForProject(supervisor, 9L, PageRequest.of(0, 10))).isInstanceOf(UnauthorizedActionException.class);
    }
}
