package com.velora.backend.security;

import com.velora.backend.entity.user.AccountStatus;
import com.velora.backend.entity.user.Role;
import com.velora.backend.entity.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

/**
 * Spring Security UserDetails adapter around our User entity - keeps the entity
 * free of framework-specific interfaces.
 */
public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean suspended;
    private final java.time.Instant passwordChangedAt;

    public UserPrincipal(Long id, String email, String passwordHash, Role role) {
        this(id, email, passwordHash, role, false);
    }

    public UserPrincipal(Long id, String email, String passwordHash, Role role, boolean suspended) {
        this(id, email, passwordHash, role, suspended, null);
    }

    public UserPrincipal(Long id, String email, String passwordHash, Role role, boolean suspended,
                         java.time.Instant passwordChangedAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.suspended = suspended;
        this.passwordChangedAt = passwordChangedAt;
    }

    public static UserPrincipal fromEntity(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPasswordHash(), user.getRole(),
                user.getAccountStatus() == AccountStatus.SUSPENDED, user.getPasswordChangedAt());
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

    @Override
    public List<GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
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
