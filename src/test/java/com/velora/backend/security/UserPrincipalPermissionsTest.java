package com.velora.backend.security;

import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Arrays;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class UserPrincipalPermissionsTest {

    private static UserPrincipal principal(Role role, Permission... granted) {
        return new UserPrincipal(1L, "a@b.test", "hash", role, false, null, Set.of(granted));
    }

    private static Set<String> names(UserPrincipal p) {
        return Set.copyOf(p.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
    }

    @Test
    void staffHoldsExactlyTheGrantedPermissions() {
        UserPrincipal staff = principal(Role.STAFF, Permission.RECORD_PAYMENTS, Permission.MANAGE_CUSTOMERS);

        assertThat(staff.getPermissions()).containsExactlyInAnyOrder(Permission.RECORD_PAYMENTS, Permission.MANAGE_CUSTOMERS);
        assertThat(names(staff)).contains("ROLE_STAFF", "PERM_RECORD_PAYMENTS", "PERM_MANAGE_CUSTOMERS")
                .doesNotContain("PERM_VERIFY_PAYMENTS");
        assertThat(staff.isInternal()).isTrue();
    }

    @Test
    void oneStaffMemberCanHoldSeveralDuties() {
        UserPrincipal both = principal(Role.STAFF, Permission.PREPARE_QUOTATIONS, Permission.SUPERVISE_PROJECTS);

        assertThat(both.hasPermission(Permission.PREPARE_QUOTATIONS)).isTrue();
        assertThat(both.hasPermission(Permission.SUPERVISE_PROJECTS)).isTrue();
    }

    @Test
    void legacyAdminHoldsEveryNonDirectorPermissionButNoDirectorPower() {
        UserPrincipal admin = principal(Role.ADMIN);

        for (Permission p : Permission.values()) {
            if (p.isDirectorLevel()) {
                continue;
            }
            assertThat(admin.hasPermission(p)).as(p.name()).isTrue();
        }
        // The Admin cannot approve exceptions, verify payments, change terms or limits, or receive escalations...
        assertThat(admin.hasPermission(Permission.APPROVE_COMMERCIAL_EXCEPTIONS)).isFalse();
        assertThat(admin.hasPermission(Permission.VERIFY_PAYMENTS)).isFalse();
        assertThat(admin.hasPermission(Permission.MANAGE_PAYMENT_TERMS)).isFalse();
        assertThat(admin.hasPermission(Permission.MANAGE_COMMERCIAL_LIMITS)).isFalse();
        // ...but may set up a Director by granting those permissions to another account.
        assertThat(admin.hasPermission(Permission.GRANT_DIRECTOR_PERMISSIONS)).isTrue();
    }

    @Test
    void customersAndProfessionalsNeverGetPermissionsEvenIfSomeAreStoredAgainstThem() {
        for (Role role : new Role[]{Role.CUSTOMER, Role.PROFESSIONAL}) {
            UserPrincipal p = principal(role, Arrays.stream(Permission.values()).toArray(Permission[]::new));
            assertThat(p.getPermissions()).as(role.name()).isEmpty();
            assertThat(p.isInternal()).isFalse();
            assertThat(names(p)).containsExactly("ROLE_" + role.name());
        }
    }

    @Test
    void everyDirectorLevelPermissionIsAlsoListedAsDirectorLevelOnlyOnPurpose() {
        assertThat(Permission.values()).filteredOn(Permission::isDirectorLevel).containsExactlyInAnyOrder(
                Permission.GRANT_DIRECTOR_PERMISSIONS, Permission.APPROVE_COMMERCIAL_EXCEPTIONS,
                Permission.MANAGE_COMMERCIAL_LIMITS, Permission.VERIFY_PAYMENTS, Permission.MANAGE_PAYMENT_TERMS,
                Permission.RECEIVE_ESCALATIONS);
    }
}
