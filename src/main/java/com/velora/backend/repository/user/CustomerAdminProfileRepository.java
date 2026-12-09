package com.velora.backend.repository.user;

import com.velora.backend.entity.user.CustomerAdminProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CustomerAdminProfileRepository extends JpaRepository<CustomerAdminProfile, Long> {

    Optional<CustomerAdminProfile> findByUserId(Long userId);

    List<CustomerAdminProfile> findByUserIdIn(Collection<Long> userIds);
}
