package com.velora.backend.service.notification;

import com.velora.backend.entity.notification.DeviceToken;
import com.velora.backend.repository.notification.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Runs a push off the request thread so a slow or failing provider never delays or breaks the caller. */
@Component
@RequiredArgsConstructor
@Slf4j
public class PushDispatcher {

    private final DeviceTokenRepository deviceTokenRepository;
    private final PushSender pushSender;

    @Async("pushExecutor")
    @Transactional
    public void dispatch(Long userId, String title, String body, Long relatedBookingId) {
        try {
            List<String> tokens = deviceTokenRepository.findByUserId(userId).stream()
                    .map(DeviceToken::getToken)
                    .toList();
            if (tokens.isEmpty()) {
                return;
            }
            Map<String, Object> data = relatedBookingId == null
                    ? Map.of()
                    : Map.of("bookingId", relatedBookingId);
            List<String> dead = pushSender.send(tokens, title, body, data);
            if (!dead.isEmpty()) {
                deviceTokenRepository.deleteByTokenIn(dead);
                log.info("Removed {} dead device token(s) for user {}", dead.size(), userId);
            }
        } catch (Exception e) {
            log.warn("Push dispatch for user {} failed: {}", userId, e.getMessage());
        }
    }
}
