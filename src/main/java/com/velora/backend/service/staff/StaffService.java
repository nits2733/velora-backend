package com.velora.backend.service.staff;

import com.velora.backend.aspect.Audited;
import com.velora.backend.dto.staff.CreateStaffRequest;
import com.velora.backend.dto.staff.MyAccessResponse;
import com.velora.backend.dto.staff.StaffResponse;
import com.velora.backend.entity.audit.AuditAction;
import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.AuthProvider;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.DuplicateResourceException;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.exception.UnauthorizedActionException;
import com.velora.backend.mapper.staff.StaffMapper;
import com.velora.backend.repository.user.UserRepository;
import com.velora.backend.security.UserPrincipal;
import com.velora.backend.service.auth.RefreshTokenService;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Creates staff accounts and decides who holds which permissions.
 * <p>
 * Rules enforced here, on the backend, regardless of what any screen shows:
 * <ul>
 *   <li>Only accounts with {@link Permission#MANAGE_STAFF} reach this service (the controller checks it).</li>
 *   <li>Granting or removing a director-level permission needs {@link Permission#GRANT_DIRECTOR_PERMISSIONS}.</li>
 *   <li>Nobody changes their own permissions or status, so nobody can escalate or reinstate themselves.</li>
 *   <li>The legacy ADMIN account is not editable here.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class StaffService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StaffMapper staffMapper;
    private final RefreshTokenService refreshTokenService;

    @Transactional(readOnly = true)
    public PageResponse<StaffResponse> list(Pageable pageable) {
        return PageResponse.from(userRepository.findByRoleIn(List.of(Role.STAFF, Role.ADMIN), pageable)
                .map(staffMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public MyAccessResponse myAccess(Long userId) {
        User user = userRepository.findWithPermissionsById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        UserPrincipal principal = UserPrincipal.fromEntity(user);
        return new MyAccessResponse(user.getId(), user.getRole(), principal.getPermissions().stream().sorted().toList());
    }

    @Transactional
    @Audited(action = AuditAction.STAFF_CREATED, targetType = "STAFF", summary = "Created a staff account")
    public StaffResponse create(Long actorId, CreateStaffRequest request) {
        Set<Permission> requested = normalise(request.permissions());
        requireMayGrant(actorId, requested);

        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = User.builder()
                .email(email)
                .fullName(request.fullName().trim())
                .phone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim())
                .role(Role.STAFF)
                .authProvider(AuthProvider.LOCAL)
                // An unguessable password nobody knows: the person sets their own with "forgot password".
                .passwordHash(passwordEncoder.encode(UUID.randomUUID() + UUID.randomUUID().toString()))
                // The administrator who creates the account vouches for the address.
                .emailVerified(true)
                .build();
        user.getPermissions().addAll(requested);
        return staffMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    @Audited(action = AuditAction.STAFF_PERMISSIONS_CHANGED, targetType = "STAFF", targetIdArg = 1,
            summary = "Changed the permissions of staff member #{1}")
    public StaffResponse updatePermissions(Long actorId, Long staffId, Set<Permission> permissions) {
        User target = editableStaff(actorId, staffId);
        Set<Permission> wanted = normalise(permissions);

        // Anything added or removed that is director-level needs the power to grant those.
        Set<Permission> changed = EnumSet.noneOf(Permission.class);
        wanted.stream().filter(p -> !target.getPermissions().contains(p)).forEach(changed::add);
        target.getPermissions().stream().filter(p -> !wanted.contains(p)).forEach(changed::add);
        requireMayGrant(actorId, changed);

        target.getPermissions().retainAll(wanted);
        target.getPermissions().addAll(wanted);
        return staffMapper.toResponse(userRepository.save(target));
    }

    @Transactional
    @Audited(action = AuditAction.STAFF_STATUS, targetType = "STAFF", targetIdArg = 1,
            summary = "Changed the account status of staff member #{1}")
    public StaffResponse updateStatus(Long actorId, Long staffId, AccountStatus status) {
        User target = editableStaff(actorId, staffId);
        target.setAccountStatus(status);
        if (status == AccountStatus.SUSPENDED) {
            // A suspended account stops working at once; its refresh sessions are cut too.
            refreshTokenService.revokeAllForUser(target.getId());
        }
        return staffMapper.toResponse(userRepository.save(target));
    }

    private User editableStaff(Long actorId, Long staffId) {
        if (actorId.equals(staffId)) {
            throw new UnauthorizedActionException("You cannot change your own permissions or status");
        }
        User target = userRepository.findWithPermissionsById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found"));
        if (target.getRole() != Role.STAFF) {
            throw new UnauthorizedActionException("Only staff accounts can be edited here");
        }
        return target;
    }

    private void requireMayGrant(Long actorId, Set<Permission> touched) {
        boolean touchesDirectorLevel = touched.stream().anyMatch(Permission::isDirectorLevel);
        if (!touchesDirectorLevel) {
            return;
        }
        User actor = userRepository.findWithPermissionsById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!UserPrincipal.fromEntity(actor).hasPermission(Permission.GRANT_DIRECTOR_PERMISSIONS)) {
            throw new UnauthorizedActionException("You are not allowed to grant or remove director-level permissions");
        }
    }

    private static Set<Permission> normalise(Set<Permission> permissions) {
        return permissions == null || permissions.isEmpty()
                ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(permissions);
    }
}
