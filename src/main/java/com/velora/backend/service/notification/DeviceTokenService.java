package com.velora.backend.service.notification;

import com.velora.backend.dto.notification.RegisterDeviceRequest;
import com.velora.backend.entity.notification.DeviceToken;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.notification.DeviceTokenRepository;
import com.velora.backend.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final UserRepository userRepository;

    /** Idempotent. A token already on file is re-pointed at this user (the phone changed hands) and refreshed. */
    @Transactional
    public void register(Long userId, RegisterDeviceRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        Instant now = Instant.now();
        DeviceToken device = deviceTokenRepository.findByToken(request.token())
                .orElseGet(() -> DeviceToken.builder().token(request.token()).createdAt(now).build());
        device.setUser(user);
        device.setPlatform(request.platform());
        device.setLastSeenAt(now);
        deviceTokenRepository.save(device);
    }

    /** Only removes the caller's own token; an unknown or someone else's token is a quiet no-op. */
    @Transactional
    public void unregister(Long userId, String token) {
        deviceTokenRepository.deleteByTokenAndUserId(token, userId);
    }
}
