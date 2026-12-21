package com.velora.backend.security;

import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Permission;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import org.hibernate.Hibernate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Spring Security UserDetails adapter around our User entity - keeps the entity
 * free of framework-specific interfaces.
 * <p>
 * Authorities are the role ({@code ROLE_STAFF}) plus one {@code PERM_*} authority per effective permission.
 * A STAFF account has exactly the permissions granted to it. The legacy ADMIN account holds every permission
 * except the director-level ones, plus the right to grant director-level permissions so a Director can be
 * set up; it can never itself approve an exception, verify a payment or change a commercial limit.
 */
public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean suspended;
    private final java.time.Instant passwordChangedAt;
    private final Set<Permission> permissions;

    public UserPrincipal(Long id, String email, String passwordHash, Role role) {
        this(id, email, passwordHash, role, false);
    }

    public UserPrincipal(Long id, String email, String passwordHash, Role role, boolean suspended) {
        this(id, email, passwordHash, role, suspended, null);
    }

    public UserPrincipal(Long id, String email, String passwordHash, Role role, boolean suspended,
                         java.time.Instant passwordChangedAt) {
        this(id, email, passwordHash, role, suspended, passwordChangedAt, Set.of());
    }

    public UserPrincipal(Long id, String email, String passwordHash, Role role, boolean suspended,
                         java.time.Instant passwordChangedAt, Set<Permission> granted) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.suspended = suspended;
        this.passwordChangedAt = passwordChangedAt;
        this.permissions = effectivePermissions(role, granted);
    }

    /**
     * Builds the principal from an entity. The permissions are read only if they are already loaded; callers
     * that authorise requests (see {@code CustomUserDetailsService}) must load them first. A lazy, unloaded set
     * is treated as empty rather than triggering a query outside a session.
     */
    public static UserPrincipal fromEntity(User user) {
        Set<Permission> granted = user.getPermissions() != null && Hibernate.isInitialized(user.getPermissions())
                ? Set.copyOf(user.getPermissions())
                : Set.of();
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPasswordHash(), user.getRole(),
                user.getAccountStatus() == AccountStatus.SUSPENDED, user.getPasswordChangedAt(), granted);
    }

    static Set<Permission> effectivePermissions(Role role, Set<Permission> granted) {
        Set<Permission> result = EnumSet.noneOf(Permission.class);
        if (role == Role.ADMIN) {
            Arrays.stream(Permission.values()).filter(p -> !p.isDirectorLevel()).forEach(result::add);
            result.add(Permission.GRANT_DIRECTOR_PERMISSIONS);
        } else if (role == Role.STAFF && granted != null) {
            result.addAll(granted);
        }
        return result;
    }

    public Long getId() {
        return id;
    }

    /**
     * Deliberately NOT folded into {@link #isEnabled()}: Spring checks that before the password, so a login
     * attempt would reveal that an email belongs to a suspended account. {@code AuthService} checks it after
     * the password is proven, and {@code JwtAuthFilter} checks it on every token.
     */
    public boolean isSuspended() {
        return suspended;
    }

    /** When the password last changed, or null if never. Access tokens issued before it are refused. */
    public java.time.Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Role getRole() {
        return role;
    }

    /** True for the legacy ADMIN account and for STAFF accounts - anyone who may use the operations dashboard. */
    public boolean isInternal() {
        return role == Role.ADMIN || role == Role.STAFF;
    }

    public Set<Permission> getPermissions() {
        return Set.copyOf(permissions);
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }

    @Override
    public List<GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
        permissions.stream().sorted().forEach(p -> authorities.add(new SimpleGrantedAuthority(p.authority())));
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
