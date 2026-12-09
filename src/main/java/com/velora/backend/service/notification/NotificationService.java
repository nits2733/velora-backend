package com.velora.backend.service.notification;

import com.velora.backend.dto.notification.NotificationResponse;
import com.velora.backend.entity.notification.Notification;
import com.velora.backend.entity.notification.NotificationType;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.notification.NotificationRepository;
import com.velora.backend.util.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final PushDispatcher pushDispatcher;

    @Transactional
    public void create(User recipient, NotificationType type, String title, String body, Long relatedBookingId) {
        Notification notification = Notification.builder()
                .recipient(recipient)
                .type(type)
                .title(title)
                .body(body)
                .relatedBookingId(relatedBookingId)
                .read(false)
                .build();
        notificationRepository.save(notification);
        pushAfterCommit(recipient.getId(), title, body, relatedBookingId);
    }

    /** The phone must not buzz for a change that then rolls back, so push only once the transaction commits. */
    private void pushAfterCommit(Long userId, String title, String body, Long relatedBookingId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            pushDispatcher.dispatch(userId, title, body, relatedBookingId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                pushDispatcher.dispatch(userId, title, body, relatedBookingId);
            }
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(Long userId, Pageable pageable) {
        Page<Notification> notifications = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.from(notifications.map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByRecipientIdAndReadFalse(userId);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllReadForRecipient(userId);
    }

    @Transactional
    public void markRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getBody(),
                notification.getRelatedBookingId(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
