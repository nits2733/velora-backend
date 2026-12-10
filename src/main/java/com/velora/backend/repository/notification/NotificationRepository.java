package com.velora.backend.repository.notification;

import com.velora.backend.entity.notification.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {
    Page<Notification> findByRecipientIdOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    long countByRecipientIdAndReadFalse(Long recipientId);

    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    long deleteByRecipientId(Long recipientId);

    /** Bulk update with no derived-method equivalent - same exception to the no-@Query rule as the token repositories. */
    @Modifying(clearAutomatically = true)
    @Query("update Notification n set n.read = true where n.recipient.id = :userId and n.read = false")
    int markAllReadForRecipient(@Param("userId") Long userId);
}
