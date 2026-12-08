package com.velora.backend.repository.user;

import com.velora.backend.entity.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import com.velora.backend.entity.user.Role;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByGoogleId(String googleId);

    List<User> findByRole(Role role);
}
