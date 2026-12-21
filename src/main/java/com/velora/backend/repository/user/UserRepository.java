package com.velora.backend.repository.user;

import com.velora.backend.entity.user.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.velora.backend.entity.user.Role;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    /** Same as {@link #findByEmail} but with the staff permissions loaded - what authorisation needs. */
    @EntityGraph(attributePaths = "permissions")
    Optional<User> findWithPermissionsByEmail(String email);

    @EntityGraph(attributePaths = "permissions")
    Optional<User> findWithPermissionsById(Long id);

    /** Internal accounts for the staff screen. Permissions are batch-loaded lazily (see {@code User#permissions}). */
    org.springframework.data.domain.Page<User> findByRoleIn(Collection<Role> roles,
                                                            org.springframework.data.domain.Pageable pageable);

    boolean existsByEmail(String email);

    Optional<User> findByGoogleId(String googleId);

    /**
     * The inverse one-to-one to the professional profile is always loaded eagerly, so loading N users costs
     * N extra queries unless the profile is fetched in the same one - which is what the graph does. It matters
     * for the admin customer screens, which read every customer at once.
     */
    @EntityGraph(attributePaths = "professionalProfile")
    List<User> findByRole(Role role);

    @EntityGraph(attributePaths = "professionalProfile")
    List<User> findByIdIn(Collection<Long> ids);
}
