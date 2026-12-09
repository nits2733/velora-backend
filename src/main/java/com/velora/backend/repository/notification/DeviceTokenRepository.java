package com.velora.backend.repository.notification;

import com.velora.backend.entity.notification.DeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {
    Optional<DeviceToken> findByToken(String token);

    long deleteByTokenAndUserId(String token, Long userId);

    List<DeviceToken> findByUserId(Long userId);

    long deleteByUserId(Long userId);

    long deleteByTokenIn(Collection<String> tokens);
}
