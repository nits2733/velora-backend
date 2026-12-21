package com.velora.backend.service.staff;

import com.velora.backend.dto.staff.CreateStaffRequest;
import com.velora.backend.dto.staff.StaffResponse;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.staff.StaffMapper;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.service.auth.RefreshTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long DIRECTOR_ID = 2L;
    private static final long STAFF_ID = 10L;

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenService refreshTokenService;

    private StaffService service;

    @BeforeEach
    void setUp() {
        service = new StaffService(userRepository, passwordEncoder, new StaffMapper(), refreshTokenService);
    }

    private User user(long id, Role role, Permission... permissions) {
        User u = User.builder().id(id).email("u" + id + "@velora.test").fullName("User " + id).role(role)
                .passwordHash("hash").build();
        u.getPermissions().addAll(Set.of(permissions));
        return u;
    }

    private void actor(User actor) {
        when(userRepository.findWithPermissionsById(actor.getId())).thenReturn(Optional.of(actor));
    }

    @Test
    void createsAStaffAccountWithAnUnknownPasswordAndTheRequestedDuties() {
        when(userRepository.existsByEmail("new@velora.test")).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        StaffResponse created = service.create(ADMIN_ID, new CreateStaffRequest("  New@Velora.test ", " Sita Rao ", null,
                EnumSet.of(Permission.MANAGE_CUSTOMERS, Permission.SCHEDULE_SITE_VISITS)));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.STAFF);
        assertThat(saved.getValue().getEmail()).isEqualTo("new@velora.test");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("encoded");
        assertThat(saved.getValue().isEmailVerified()).isTrue();
        assertThat(created.permissions()).containsExactlyInAnyOrder(Permission.MANAGE_CUSTOMERS, Permission.SCHEDULE_SITE_VISITS);
        assertThat(created.legacyAdmin()).isFalse();
    }

    @Test
    void refusesADuplicateEmail() {
        when(userRepository.existsByEmail("dup@velora.test")).thenReturn(true);

        assertThatThrownBy(() -> service.create(ADMIN_ID, new CreateStaffRequest("dup@velora.test", "Dup", null, null)))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void anAccountWithoutTheGrantRightCannotCreateAStaffMemberWithDirectorPermissions() {
        actor(user(5L, Role.STAFF, Permission.MANAGE_STAFF));

        assertThatThrownBy(() -> service.create(5L, new CreateStaffRequest("d@velora.test", "Dir", null,
                EnumSet.of(Permission.VERIFY_PAYMENTS))))
                .isInstanceOf(UnauthorizedActionException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void theAdminCanSetUpADirector() {
        actor(user(ADMIN_ID, Role.ADMIN));
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        StaffResponse director = service.create(ADMIN_ID, new CreateStaffRequest("director@velora.test", "Director", null,
                EnumSet.of(Permission.VERIFY_PAYMENTS, Permission.APPROVE_COMMERCIAL_EXCEPTIONS)));

        assertThat(director.permissions()).contains(Permission.VERIFY_PAYMENTS, Permission.APPROVE_COMMERCIAL_EXCEPTIONS);
    }

    @Test
    void replacesTheWholePermissionSet() {
        User target = user(STAFF_ID, Role.STAFF, Permission.MANAGE_CUSTOMERS, Permission.RECORD_PAYMENTS);
        when(userRepository.findWithPermissionsById(STAFF_ID)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        StaffResponse updated = service.updatePermissions(ADMIN_ID, STAFF_ID,
                EnumSet.of(Permission.RECORD_PAYMENTS, Permission.MANAGE_WORKFORCE));

        assertThat(updated.permissions()).containsExactlyInAnyOrder(Permission.RECORD_PAYMENTS, Permission.MANAGE_WORKFORCE);
        assertThat(new HashSet<>(target.getPermissions())).doesNotContain(Permission.MANAGE_CUSTOMERS);
    }

    @Test
    void removingADirectorPermissionAlsoNeedsTheGrantRight() {
        User target = user(STAFF_ID, Role.STAFF, Permission.VERIFY_PAYMENTS);
        when(userRepository.findWithPermissionsById(STAFF_ID)).thenReturn(Optional.of(target));
        actor(user(5L, Role.STAFF, Permission.MANAGE_STAFF));

        assertThatThrownBy(() -> service.updatePermissions(5L, STAFF_ID, EnumSet.noneOf(Permission.class)))
                .isInstanceOf(UnauthorizedActionException.class);
        assertThat(target.getPermissions()).contains(Permission.VERIFY_PAYMENTS);
        verify(userRepository, never()).save(any());
    }

    @Test
    void addingAnOrdinaryPermissionNeedsNoGrantRight() {
        User target = user(STAFF_ID, Role.STAFF);
        when(userRepository.findWithPermissionsById(STAFF_ID)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        StaffResponse updated = service.updatePermissions(5L, STAFF_ID, EnumSet.of(Permission.MANAGE_MATERIALS));

        assertThat(updated.permissions()).containsExactly(Permission.MANAGE_MATERIALS);
    }

    @Test
    void nobodyEditsTheirOwnPermissionsOrStatus() {
        assertThatThrownBy(() -> service.updatePermissions(STAFF_ID, STAFF_ID, EnumSet.allOf(Permission.class)))
                .isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.updateStatus(STAFF_ID, STAFF_ID, AccountStatus.ACTIVE))
                .isInstanceOf(UnauthorizedActionException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void theLegacyAdminAndCustomersAreNotEditableHere() {
        when(userRepository.findWithPermissionsById(ADMIN_ID)).thenReturn(Optional.of(user(ADMIN_ID, Role.ADMIN)));
        when(userRepository.findWithPermissionsById(77L)).thenReturn(Optional.of(user(77L, Role.CUSTOMER)));

        assertThatThrownBy(() -> service.updatePermissions(DIRECTOR_ID, ADMIN_ID, EnumSet.of(Permission.MANAGE_STAFF)))
                .isInstanceOf(UnauthorizedActionException.class);
        assertThatThrownBy(() -> service.updateStatus(DIRECTOR_ID, 77L, AccountStatus.SUSPENDED))
                .isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void anUnknownStaffMemberIsNotFound() {
        when(userRepository.findWithPermissionsById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(ADMIN_ID, 404L, AccountStatus.SUSPENDED))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void suspendingCutsTheirRefreshSessions() {
        User target = user(STAFF_ID, Role.STAFF, Permission.MANAGE_CUSTOMERS);
        when(userRepository.findWithPermissionsById(STAFF_ID)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        StaffResponse result = service.updateStatus(ADMIN_ID, STAFF_ID, AccountStatus.SUSPENDED);

        assertThat(result.status()).isEqualTo(AccountStatus.SUSPENDED);
        verify(refreshTokenService).revokeAllForUser(STAFF_ID);
    }

    @Test
    void reinstatingDoesNotTouchSessions() {
        User target = user(STAFF_ID, Role.STAFF);
        target.setAccountStatus(AccountStatus.SUSPENDED);
        when(userRepository.findWithPermissionsById(STAFF_ID)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        service.updateStatus(ADMIN_ID, STAFF_ID, AccountStatus.ACTIVE);

        verify(refreshTokenService, never()).revokeAllForUser(any());
    }

    @Test
    void myAccessShowsTheEffectivePermissions() {
        when(userRepository.findWithPermissionsById(ADMIN_ID)).thenReturn(Optional.of(user(ADMIN_ID, Role.ADMIN)));

        assertThat(service.myAccess(ADMIN_ID).permissions())
                .contains(Permission.PREPARE_QUOTATIONS, Permission.GRANT_DIRECTOR_PERMISSIONS)
                .doesNotContain(Permission.VERIFY_PAYMENTS);
    }
}
